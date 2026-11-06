# syntax=docker/dockerfile:1
# Image bản web Omega Book: build Angular (production) rồi phục vụ bằng nginx, /api chuyển về dịch vụ
# `server` (máy chủ Spring Boot) trong cùng compose. Ngữ cảnh build là thư mục omega-book-web
# (docker-compose.yml ở gốc). Triển khai: docs/trien-khai-coolify.md.

FROM node:22-alpine AS build
WORKDIR /web
# Tầng thư viện chỉ build lại khi package.json / package-lock.json đổi
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM nginx:1.30-alpine
# Bỏ trang mặc định và mẫu envsubst của image; cấu hình của Omega Book không cần biến môi trường
RUN rm -f /etc/nginx/conf.d/default.conf /usr/share/nginx/html/*
COPY nginx/snippets/ /etc/nginx/snippets/
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /web/dist/omega-book-web/browser/ /usr/share/nginx/html/
# Tiến trình chính của nginx chạy bằng root để mở cổng 80; các worker phục vụ yêu cầu chạy bằng user nginx.
EXPOSE 80
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1/index.html || exit 1
