# 后端镜像：构建上下文为项目根目录
#   docker build -f docker/backend.Dockerfile -t huoling-erp-backend .

# ---------- 构建 ----------
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /src
# Maven 本地仓库挂在 BuildKit 缓存中，重复构建不会重新下载
COPY . .
# 镜像构建阶段没有启动 postgres:16 测试容器所需的 Docker 环境，集成测试在 CI 的「后端」job 中运行
RUN --mount=type=cache,target=/root/.m2 \
    chmod +x mvnw && ./mvnw -B --no-transfer-progress -DskipTests clean package

# ---------- 运行 ----------
FROM eclipse-temurin:21-jre
# 中文字体：单据打印（JasperReports）排版时用来测量文字宽度；curl 用于健康检查
RUN apt-get update \
    && apt-get install -y --no-install-recommends fontconfig fonts-noto-cjk curl \
    && rm -rf /var/lib/apt/lists/*
ENV TZ=Asia/Shanghai \
    SPRING_PROFILES_ACTIVE=prod \
    UPLOAD_PATH=/data/uploads \
    HUOLING_UPLOAD_ATTACHMENTPATH=/data/attachments \
    JAVA_OPTS="-Xms512m -Xmx1g"
WORKDIR /app
COPY --from=build /src/huoling-admin/target/huoling-erp.jar /app/huoling-erp.jar
VOLUME ["/data"]
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=120s --retries=5 \
    CMD curl -fs http://localhost:8080/api/auth/config > /dev/null || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/huoling-erp.jar"]
