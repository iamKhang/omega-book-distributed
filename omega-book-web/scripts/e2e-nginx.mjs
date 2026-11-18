// Phục vụ bản build (dist/) bằng nginx với đúng cấu hình triển khai (nginx/snippets: CSP có
// nonce, cache, SPA, /api chuyển về máy chủ) ở cổng E2E_WEB_PORT (mặc định 4300), để e2e kiểm cả
// CSP với PrimeNG. Cần `npm run build` trước và nginx trong PATH.
import { spawn } from 'node:child_process';
import {
  chmodSync,
  cpSync,
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const web = resolve(fileURLToPath(new URL('..', import.meta.url)));
const dist = join(web, 'dist', 'omega-book-web', 'browser');
if (!existsSync(join(dist, 'index.html'))) {
  console.error('[e2e-nginx] Chưa có dist/, chạy npm run build trước');
  process.exit(1);
}
const port = process.env.E2E_WEB_PORT ?? '4300';
const api = process.env.OMEGA_E2E_PORT ?? '8080';
const prefix = mkdtempSync(join(tmpdir(), 'omega-nginx-'));
// mkdtemp tạo thư mục 0700: chạy bằng root thì tiến trình con của nginx (user nobody) không vào được
// thư mục tạm của thân request (file tải lên lớn hơn bộ đệm, như file nhập sản phẩm) và trả 500.
chmodSync(prefix, 0o755);
mkdirSync(join(prefix, 'logs'));
cpSync(join(web, 'nginx', 'snippets'), join(prefix, 'snippets'), { recursive: true });
// Chạy e2e với máy chủ lưu ảnh trên S3 / MinIO (E2eServer nhận --omega.storage.type=s3 ...): cho phép
// tải ảnh từ nguồn đó, như nginx/docker-entrypoint.d/15-omega-img-origin.sh làm trong image Docker.
const imgOrigin = process.env.OMEGA_IMG_ORIGIN ?? '';
if (imgOrigin) {
  if (!/^https?:\/\/[A-Za-z0-9.-]+(:\d{1,5})?$/.test(imgOrigin)) {
    console.error(
      `[e2e-nginx] OMEGA_IMG_ORIGIN không đúng dạng http(s)://tên-máy[:cổng]: ${imgOrigin}`,
    );
    process.exit(1);
  }
  const headers = join(prefix, 'snippets', 'omega-security-headers.conf');
  const marker = "img-src 'self' data: blob:;";
  const text = readFileSync(headers, 'utf8');
  if (!text.includes(marker)) {
    console.error(`[e2e-nginx] Không thấy "${marker}" trong omega-security-headers.conf`);
    process.exit(1);
  }
  writeFileSync(headers, text.replaceAll(marker, `img-src 'self' data: blob: ${imgOrigin};`));
}
const mimeTypes = [
  '/etc/nginx/mime.types',
  '/usr/local/etc/nginx/mime.types',
  '/opt/homebrew/etc/nginx/mime.types',
].find(existsSync);
writeFileSync(
  join(prefix, 'nginx.conf'),
  `daemon off;
worker_processes 1;
error_log ${join(prefix, 'logs', 'error.log')} warn;
pid ${join(prefix, 'nginx.pid')};
events { worker_connections 256; }
http {
  ${mimeTypes ? `include ${mimeTypes};` : 'types { text/html html; application/javascript js; text/css css; }'}
  default_type application/octet-stream;
  access_log off;
  client_body_temp_path ${join(prefix, 'tmp-body')};
  proxy_temp_path ${join(prefix, 'tmp-proxy')};
  # Bản nginx của Debian / Ubuntu đặt sẵn các thư mục tạm này ở /var/lib/nginx: không chạy bằng root
  # (như máy chạy CI) thì nginx không tạo được và không khởi động.
  fastcgi_temp_path ${join(prefix, 'tmp-fastcgi')};
  uwsgi_temp_path ${join(prefix, 'tmp-uwsgi')};
  scgi_temp_path ${join(prefix, 'tmp-scgi')};
  upstream omega_api { server 127.0.0.1:${api}; keepalive 4; }
  server {
    listen 127.0.0.1:${port};
    root ${dist};
    set $omega_forwarded_proto $scheme;
    set $omega_forwarded_port $server_port;
    include snippets/omega-web-locations.conf;
  }
}
`,
);
console.log(`[e2e-nginx] http://localhost:${port} -> ${dist}, /api -> 127.0.0.1:${api}`);
// -e: ghi lỗi lúc khởi động vào thư mục tạm, không vào /var/log/nginx (không ghi được khi không phải root).
const nginx = spawn(
  'nginx',
  ['-p', prefix, '-e', join(prefix, 'logs', 'error.log'), '-c', join(prefix, 'nginx.conf')],
  {
    stdio: 'inherit',
  },
);
const stop = () => nginx.kill('SIGTERM');
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
nginx.on('exit', (code) => process.exit(code ?? 0));
