#!/usr/bin/env bash
# 把 uni-app 编译产物与 DCloud 安卓离线 SDK 同步进安卓壳工程，之后用 ./gradlew 出 APK。
# 用法：DCLOUD_SDK=/path/to/离线SDK ./scripts/sync-android.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="$ROOT/src"
ANDROID="$ROOT/android"

if [[ -z "${DCLOUD_SDK:-}" ]]; then
  echo "错误：请先设置环境变量 DCLOUD_SDK，指向 DCloud 安卓离线 SDK 目录（含 SDK/libs 与 SDK/assets/data）" >&2
  exit 1
fi

[[ -d "$DCLOUD_SDK/SDK/libs" ]] || { echo "错误：$DCLOUD_SDK/SDK/libs 不存在" >&2; exit 1; }
[[ -d "$DCLOUD_SDK/SDK/assets/data" ]] || { echo "错误：$DCLOUD_SDK/SDK/assets/data 不存在" >&2; exit 1; }
[[ -d "$ROOT/dist/build/app" ]] || { echo "错误：先运行 npm run build:app 生成 dist/build/app" >&2; exit 1; }

APPID="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1]))["appid"])' "$SRC/manifest.json")"
VER="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1]))["versionName"])' "$SRC/manifest.json")"
[[ -n "$APPID" ]] || { echo "错误：manifest.json 缺少 appid" >&2; exit 1; }

echo "同步 aar ..."
mkdir -p "$ANDROID/app/libs"
# 只拷 uni-app 离线打包必需的基础库；SDK/libs 里的其余模块按需再加，全拷会触发重复类。
for AAR in \
  lib.5plus.base-release.aar \
  uniapp-v8-release.aar \
  android-gif-drawable-1.2.29.aar \
  oaid_sdk_1.0.25.aar \
  breakpad-build-release.aar \
  install-apk-release.aar; do
  [[ -f "$DCLOUD_SDK/SDK/libs/$AAR" ]] && cp "$DCLOUD_SDK/SDK/libs/$AAR" "$ANDROID/app/libs/"
done

echo "同步 assets/data ..."
rm -rf "$ANDROID/app/src/main/assets/data"
cp -R "$DCLOUD_SDK/SDK/assets/data" "$ANDROID/app/src/main/assets/data"

echo "同步 www 资源（appid=${APPID}，版本=${VER}）..."
rm -rf "$ANDROID/app/src/main/assets/apps"
mkdir -p "$ANDROID/app/src/main/assets/apps/$APPID/www"
cp -R "$ROOT/dist/build/app/." "$ANDROID/app/src/main/assets/apps/$APPID/www/"

# 运行时实际读取的是 assets/data/dcloud_control.xml，根目录那份一并写，两处保持同一个 appid
write_control() {
  cat > "$1" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<hbuilder>
    <apps>
        <app appid="${APPID}" appver="${VER}" />
    </apps>
</hbuilder>
EOF
}

write_control "$ANDROID/app/src/main/assets/dcloud_control.xml"
write_control "$ANDROID/app/src/main/assets/data/dcloud_control.xml"

echo "完成。下一步：cd ${ANDROID} && gradle assembleRelease"
