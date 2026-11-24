# syntax=docker/dockerfile:1
# Image máy chủ Omega Book (Spring Boot). Ngữ cảnh build là GỐC kho (Maven nhiều module; xem .dockerignore
# ở gốc): docker build -f omega-book-server/Dockerfile .
# Không chạy test ở đây: GitHub Actions (.github/workflows/ci.yml) chạy mvn verify cho mỗi lần đẩy.
# Triển khai: docs/trien-khai-coolify.md.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
# Tầng thư viện: chỉ tải lại khi một pom.xml đổi. Maven cần pom của mọi module trong reactor.
COPY pom.xml ./
COPY omega-book-common/pom.xml omega-book-common/
COPY omega-book-documents/pom.xml omega-book-documents/
COPY omega-book-server/pom.xml omega-book-server/
COPY omega-book-client-core/pom.xml omega-book-client-core/
COPY omega-book-client/pom.xml omega-book-client/
COPY omega-book-client-fx/pom.xml omega-book-client-fx/
COPY omega-book-launcher/pom.xml omega-book-launcher/
RUN mvn -B -q -pl omega-book-server -am dependency:go-offline -DexcludeReactor=true
COPY omega-book-common/src omega-book-common/src
COPY omega-book-documents/src omega-book-documents/src
COPY omega-book-server/src omega-book-server/src
RUN mvn -B -q -pl omega-book-server -am package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
# Image Ubuntu của Temurin có sẵn curl (kiểm tra sức khoẻ), tzdata, fontconfig và font DejaVu (AWT vẽ chữ
# dưới mã vạch, Apache POI đo cột Excel); chứng từ PDF nhúng font riêng (omega-book-documents).
RUN groupadd --system --gid 10001 omega \
 && useradd --system --uid 10001 --gid omega --home-dir /app --no-create-home --shell /usr/sbin/nologin omega \
 && mkdir -p /app /data \
 && chown omega:omega /data
WORKDIR /app
COPY --from=build /src/omega-book-server/target/omega-book-server.jar /app/omega-book-server.jar

# /data: ảnh sản phẩm, file nhập Excel, gói phát hành máy quầy (OMEGA_STORAGE_DIR). Phải là volume và
# phải sao lưu cùng CSDL. Với OMEGA_STORAGE_TYPE=s3, ảnh và gói phát hành nằm trên S3 / MinIO, /data chỉ còn
# file tạm. Bộ nhớ heap theo giới hạn bộ nhớ của container.
ENV OMEGA_STORAGE_DIR=/data \
    OMEGA_FORWARD_HEADERS=native \
    TZ=Asia/Ho_Chi_Minh \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Djava.awt.headless=true -Dfile.encoding=UTF-8"
VOLUME ["/data"]
USER omega
EXPOSE 8080
# Lần chạy đầu Flyway tạo mọi bảng (V1..), nên cho thời gian khởi động dài.
HEALTHCHECK --interval=30s --timeout=5s --start-period=600s --retries=3 \
  CMD curl -fsS -o /dev/null http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/omega-book-server.jar"]
