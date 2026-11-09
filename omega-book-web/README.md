# Omega Book – bản web

Ứng dụng Angular 21 + PrimeNG 21.1.10 (MIT; không nâng lên PrimeNG ≥ 22, bản đó cần license key thương mại) thay dần giao diện JavaFX. Kế hoạch và những gì đã làm:
[../docs/ke-hoach-chuyen-angular.md](../docs/ke-hoach-chuyen-angular.md).

```bash
npm ci
npm start              # http://localhost:4200, /api chuyển về server ở localhost:8080
npm run lint && npm test && npm run build
npm run e2e            # Playwright với server thật (Java 21, Maven, Docker, nginx)
npm run api:generate   # sinh lại src/app/core/api từ openapi/openapi.json
```

Chi tiết build, test, sinh client API: [../docs/phat-trien.md](../docs/phat-trien.md#ứng-dụng-web-omega-book-web).
Triển khai với nginx: [../README.md](../README.md#7-cài-bản-web).
