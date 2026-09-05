import { defineConfig } from 'orval';

/**
 * Sinh client TypeScript từ mô tả OpenAPI của máy chủ (openapi/openapi.json, do test
 * OpenApiIntegrationTest của omega-book-server ghi ra). Không sửa tay src/app/core/api/.
 *
 * Chọn orval vì có client Angular thật: mỗi nhóm API là một service @Injectable dùng HttpClient,
 * nên interceptor (Bearer, header client, xử lý lỗi) áp dụng nguyên vẹn, kiểu Observable như phần
 * còn lại của Angular. @hey-api/openapi-ts mặc định dùng fetch riêng, client Angular còn là plugin.
 */
export default defineConfig({
  omega: {
    input: {
      target: process.env['OMEGA_OPENAPI'] ?? './openapi.json',
    },
    output: {
      mode: 'tags-split',
      target: '../src/app/core/api/endpoints',
      schemas: '../src/app/core/api/model',
      client: 'angular',
      httpClient: 'angular',
      clean: true,
      prettier: true,
      indexFiles: true,
      override: {
        // Ngày giờ của máy chủ là LocalDateTime (không múi giờ): giữ chuỗi ISO, đổi khi hiển thị.
        useDates: false,
        angular: {
          provideIn: 'root',
        },
      },
    },
  },
});
