import { existsSync } from 'node:fs';
import { defineConfig, devices } from '@playwright/test';

/**
 * Kiểm thử đầu cuối với máy chủ thật: E2eServer (PostgreSQL Testcontainers + dữ liệu mẫu) và bản
 * build phục vụ bằng nginx với cấu hình triển khai (CSP, SPA). Không chụp màn hình: chỉ kiểm chữ,
 * vai trò (role) trên DOM.
 *
 * Biến môi trường:
 * - E2E_WEB=serve: dùng `ng serve` (proxy.conf.json) thay cho nginx (máy không có nginx);
 * - E2E_CHROMIUM: đường dẫn Chromium (mặc định /opt/pw-browsers/chromium nếu có; đặt trống hoặc
 *   không có thư mục đó thì dùng trình duyệt của `npx playwright install chromium`, như trên CI);
 * - CI: có thì thêm báo cáo HTML (playwright-report/, không ảnh / video / trace) và cấm `test.only`;
 * - OMEGA_E2E_PORT, E2E_WEB_PORT: cổng máy chủ (8080), trang web (4300).
 */
const apiPort = process.env['OMEGA_E2E_PORT'] ?? '8080';
const webPort = process.env['E2E_WEB_PORT'] ?? '4300';
const useServe = process.env['E2E_WEB'] === 'serve';
const localChromium = '/opt/pw-browsers/chromium';
const chromium =
  process.env['E2E_CHROMIUM'] ?? (existsSync(localChromium) ? localChromium : undefined);
const ci = !!process.env['CI'];

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  forbidOnly: ci,
  timeout: 60_000,
  reporter: ci ? [['list'], ['html', { open: 'never' }]] : [['list']],
  use: {
    baseURL: `http://localhost:${webPort}`,
    trace: 'off',
    screenshot: 'off',
    video: 'off',
    locale: 'vi-VN',
    timezoneId: 'Asia/Ho_Chi_Minh',
  },
  projects: [
    {
      name: 'chromium',
      use: {
        ...devices['Desktop Chrome'],
        launchOptions: chromium ? { executablePath: chromium } : {},
      },
    },
  ],
  webServer: [
    {
      command: 'node scripts/e2e-server.mjs',
      url: `http://localhost:${apiPort}/api/auth/me`,
      timeout: 600_000,
      reuseExistingServer: true,
      stdout: 'ignore',
      stderr: 'pipe',
    },
    {
      command: useServe ? `npx ng serve --port ${webPort}` : 'node scripts/e2e-nginx.mjs',
      url: `http://localhost:${webPort}/`,
      timeout: 180_000,
      reuseExistingServer: true,
    },
  ],
});
