#!/usr/bin/env python3
"""
模块依赖检查：python3 scripts/check_module_dependencies.py [--write-baseline]

检查各业务模块对其它模块表的 SQL 访问是否与其 Maven 依赖一致：

- 数据来源：根 pom.xml 的 <modules>、各模块 pom.xml 的直接依赖（huoling-*），
  以及传递依赖闭包（与 Maven compile/runtime 传递规则一致，测试范围不计入）。
- 扫描位置：huoling-modules/huoling-*/src/main/resources/mapper/**/*.xml 中的 SQL
  （FROM / JOIN / UPDATE / INTO 后的真实表名，表名清单取自 sql/init.sql 的 CREATE TABLE），
  Java 中的 @DataPermission(table = "...")，以及跨模块 <include refid="com.huoling.erp.modules.<模块>...">。
- 表归属按表名前缀映射：sys→system、ecom→ecom、wms→wms、scm→scm、fin→fin、ai→ai、wf→workflow。
- 若模块引用了另一个模块的表，但该模块不在其 pom.xml 直接或传递依赖闭包内，记为违规。
- 历史遗留违规登记在 scripts/module-dependency-baseline.txt；出现新的违规时退出码为 1，基线清空（只剩注释头）后仍可正常通过。
- --write-baseline 重写基线文件（仅在评审确认后使用）。
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

POM_NS = {"m": "http://maven.apache.org/POM/4.0.0"}
TABLE_OWNER_BY_PREFIX = {
    "sys": "system",
    "ecom": "ecom",
    "wms": "wms",
    "scm": "scm",
    "fin": "fin",
    "ai": "ai",
    "wf": "workflow",
}


def norm(path):
    return path.replace("\\", "/")


def load_module_dependencies(root):
    """读取各后端模块 pom.xml 的直接 huoling-* 依赖。返回 {模块短名: set(模块短名)}。"""
    deps = {}
    module_dirs = sorted(glob.glob(os.path.join(root, "huoling-modules", "huoling-*")))
    for mod_dir in module_dirs:
        name = os.path.basename(mod_dir).replace("huoling-", "")
        pom = os.path.join(mod_dir, "pom.xml")
        if not os.path.exists(pom):
            print(f"[warn] missing pom.xml for module {name}: {norm(pom)}")
            continue
        project = ET.parse(pom).getroot()
        direct = set()
        for dep in project.findall("./m:dependencies/m:dependency", POM_NS):
            artifact = dep.find("m:artifactId", POM_NS)
            if artifact is None:
                continue
            aid = artifact.text.strip()
            if aid.startswith("huoling-"):
                direct.add(aid.replace("huoling-", ""))
        deps[name] = direct
    # 核心层（common/framework/admin）也声明依赖，便于传递闭包计算
    for extra in ("huoling-common", "huoling-framework", "huoling-admin"):
        pom = os.path.join(root, extra, "pom.xml")
        if not os.path.exists(pom):
            continue
        name = extra.replace("huoling-", "")
        project = ET.parse(pom).getroot()
        direct = set()
        for dep in project.findall("./m:dependencies/m:dependency", POM_NS):
            artifact = dep.find("m:artifactId", POM_NS)
            if artifact is None:
                continue
            aid = artifact.text.strip()
            if aid.startswith("huoling-"):
                direct.add(aid.replace("huoling-", ""))
        deps[name] = direct
    return deps


def reachability(deps):
    """传递依赖闭包（不含自身）。"""
    reach = {}
    for mod in deps:
        seen = set()
        stack = list(deps[mod])
        while stack:
            cur = stack.pop()
            if cur in seen:
                continue
            seen.add(cur)
            stack.extend(deps.get(cur, ()))
        reach[mod] = seen
    return reach


def load_tables(root):
    init = os.path.join(root, "sql", "init.sql")
    text = open(init, encoding="utf-8").read()
    tables = {}
    for m in re.finditer(r"CREATE TABLE\s+([a-z_][a-z0-9_]*)", text, re.I):
        name = m.group(1).lower()
        owner = TABLE_OWNER_BY_PREFIX.get(name.split("_")[0])
        if owner:
            tables[name] = owner
    return tables


EXTRACT_RE = re.compile(r"\b(?:EXTRACT|TRIM|SUBSTRING|OVERLAY|POSITION)\s*\([^()]*\)", re.I)
STRING_RE = re.compile(r"'(?:[^']|'')*'")
SQL_REF_RE = re.compile(
    r"\b(?:FROM|JOIN|UPDATE|INTO)\s+([a-zA-Z_][\w.]*)",
    re.I,
)


def extract_sql_tables(text, tables):
    text = re.sub(r"--[^\n]*", " ", text)
    text = re.sub(r"/\*.*?\*/", " ", text, flags=re.S)
    text = EXTRACT_RE.sub(" ", text)
    text = STRING_RE.sub(" ", text)
    names = set()
    for m in SQL_REF_RE.finditer(text):
        raw = m.group(1).lower()
        if "." in raw:
            raw = raw.split(".")[-1]
        if raw in tables:
            names.add(raw)
    return names


def scan_mapper_xml(root, tables, reach):
    """返回 (跨模块引用列表 [(mod, owner, table, file)], XML 解析错误列表)。"""
    refs = []
    errors = []
    pattern = os.path.join(root, "huoling-modules", "huoling-*", "src", "main", "resources", "mapper", "**", "*.xml")
    for path in glob.glob(pattern, recursive=True):
        rel = norm(os.path.relpath(path, root))
        parts = rel.split("/")
        mod = parts[1].replace("huoling-", "")
        try:
            tree = ET.parse(path)
        except Exception as exc:  # noqa: BLE001 - 报告并继续
            errors.append(f"{rel}: {exc}")
            continue
        text = " ".join(" ".join(tree.getroot().itertext()).split())
        for table in sorted(extract_sql_tables(text, tables)):
            owner = tables[table]
            if owner != mod:
                refs.append((mod, owner, table, rel))
    return refs, errors


def scan_java_annotations(root, tables):
    refs = []
    pattern = os.path.join(root, "huoling-modules", "huoling-*", "src", "main", "java", "**", "*.java")
    for path in glob.glob(pattern, recursive=True):
        rel = norm(os.path.relpath(path, root))
        mod = rel.split("/")[1].replace("huoling-", "")
        with open(path, encoding="utf-8", errors="replace") as fh:
            source = fh.read()
        for m in re.finditer(r"@DataPermission\s*\(([^)]*)\)", source):
            tm = re.search(r'table\s*=\s*"([a-z_]+)"', m.group(1))
            if not tm:
                continue
            table = tm.group(1).lower()
            owner = tables.get(table)
            if owner and owner != mod:
                line = source[: m.start()].count("\n") + 1
                refs.append((mod, owner, table, f"{rel}:{line}"))
    return refs


def scan_include_refs(root):
    refs = []
    pattern = os.path.join(root, "huoling-modules", "huoling-*", "src", "main", "resources", "mapper", "**", "*.xml")
    for path in glob.glob(pattern, recursive=True):
        rel = norm(os.path.relpath(path, root))
        mod = rel.split("/")[1].replace("huoling-", "")
        with open(path, encoding="utf-8", errors="replace") as fh:
            source = fh.read()
        for m in re.finditer(r'refid="com\.huoling\.erp\.modules\.([a-z]+)\.', source):
            owner = m.group(1)
            if owner != mod:
                line = source[: m.start()].count("\n") + 1
                refs.append((mod, owner, "<include>", f"{rel}:{line}"))
    return refs


def key_of(ref):
    mod, owner, table, location = ref
    return f"{mod} -> {owner} | {table} | {location}"


def main():
    root = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
    write_baseline = "--write-baseline" in sys.argv
    baseline_path = os.path.join(root, "scripts", "module-dependency-baseline.txt")

    deps = load_module_dependencies(root)
    reach = reachability(deps)
    tables = load_tables(root)
    sql_refs, xml_errors = scan_mapper_xml(root, tables, reach)
    java_refs = scan_java_annotations(root, tables)
    include_refs = scan_include_refs(root)

    violations = set()
    for mod, owner, table, location in sql_refs + java_refs + include_refs:
        if owner not in reach.get(mod, set()):
            violations.add(f"{mod} -> {owner} | {table} | {location}")

    for err in xml_errors:
        print(f"[xml-error] {err}", file=sys.stderr)

    baseline = set()
    baseline_exists = os.path.exists(baseline_path)
    if baseline_exists:
        with open(baseline_path, encoding="utf-8") as fh:
            for line in fh:
                line = line.strip()
                if line and not line.startswith("#"):
                    baseline.add(line)

    new_violations = sorted(violations - baseline)
    fixed = sorted(baseline - violations)

    print(f"modules={len(deps)} mapperXml={len(glob.glob(os.path.join(root, 'huoling-modules', 'huoling-*', 'src', 'main', 'resources', 'mapper', '**', '*.xml'), recursive=True))} "
          f"sqlCrossModuleRefs={len(sql_refs)} dataPermissionCrossModule={len(java_refs)} crossModuleIncludes={len(include_refs)}")
    print(f"violations={len(violations)} baseline={len(baseline)} new={len(new_violations)} resolvedBaseline={len(fixed)}")

    if write_baseline:
        os.makedirs(os.path.dirname(baseline_path), exist_ok=True)
        with open(baseline_path, "w", encoding="utf-8", newline="\n") as fh:
            fh.write("# 历史遗留：跨模块 SQL 引用但模块 pom.xml 无直接/传递依赖（新违规不得加入，应改为 Provider/Contract 或补依赖）\n")
            for item in sorted(violations):
                fh.write(item + "\n")
        print(f"baseline written: {norm(os.path.relpath(baseline_path, root))} ({len(violations)} entries)")
        return 0

    if fixed:
        print("resolved baseline entries (can be removed with --write-baseline after review):")
        for item in fixed:
            print(f"  - {item}")
    if new_violations:
        print("NEW module dependency violations:")
        for item in new_violations:
            print(f"  - {item}")
        return 1
    if not baseline_exists:
        print("baseline file missing; run with --write-baseline to record the current set")
        return 1
    print("OK: no new module dependency violations" if baseline else "OK: module dependency baseline is empty and there are no violations")
    return 0


if __name__ == "__main__":
    sys.exit(main())
