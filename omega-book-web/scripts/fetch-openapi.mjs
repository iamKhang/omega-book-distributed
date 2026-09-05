// Tải mô tả OpenAPI từ máy chủ đang chạy (cần OMEGA_API_DOCS=true) vào openapi/openapi.json.
// Dùng: npm run api:fetch [-- http://localhost:8080]; sau đó npm run api:generate.
import { writeFile } from 'node:fs/promises';

const base = process.argv[2] ?? process.env.OMEGA_SERVER ?? 'http://localhost:8080';
const url = new URL('/v3/api-docs', base);
const response = await fetch(url);
if (!response.ok) {
  console.error(
    `Không tải được ${url} (HTTP ${response.status}). Máy chủ đã bật OMEGA_API_DOCS=true chưa?`,
  );
  process.exit(1);
}
const spec = await response.json();
await writeFile(
  new URL('../openapi/openapi.json', import.meta.url),
  JSON.stringify(spec, null, 2) + '\n',
);
console.log(`Đã lưu openapi/openapi.json từ ${url}`);
