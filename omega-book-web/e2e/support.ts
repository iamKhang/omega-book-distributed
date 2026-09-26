import { Locator, Page, expect } from '@playwright/test';

export const PASSWORD = 'OmegaTest2026';
export const MANAGER = 'NV120032023002';
export const STAFF = 'NV020032023001';
/** Kế toán: xem hoá đơn, đơn đổi trả, hoàn tiền; không lập hay xác nhận đơn đổi trả. */
export const ACCOUNTANT = 'NV220032023003';
/** Quản trị hệ thống: mọi quyền ở mọi cửa hàng (cả xem toàn bộ mã voucher, xuất, in phiếu). */
export const ADMIN = 'NV119902020001';

/** Lỗi CSP, lỗi script ghi ra console: test nào cũng kiểm là không có. */
export function collectConsoleErrors(page: Page): string[] {
  const errors: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error') {
      errors.push(message.text());
    }
  });
  page.on('pageerror', (error) => errors.push(error.message));
  return errors;
}

/** Đăng nhập qua trang đăng nhập; tài khoản đang mở ở nơi khác thì xác nhận "Đăng nhập tại đây". */
export async function login(page: Page, employeeId: string, password = PASSWORD): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Mã nhân viên').fill(employeeId);
  await page.getByLabel('Mật khẩu').fill(password);
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
  const here = page.getByRole('button', { name: 'Đăng nhập tại đây' });
  const greeting = page.getByTestId('greeting');
  await expect(here.or(greeting)).toBeVisible();
  if (await here.isVisible()) {
    await here.click();
  }
  await expect(greeting).toBeVisible();
}

export async function logout(page: Page): Promise<void> {
  await page.getByTestId('user-menu-button').click();
  await page.getByRole('menuitem', { name: 'Đăng xuất' }).click();
  await expect(page.getByRole('heading', { name: 'Đăng nhập' })).toBeVisible();
}

/** Bỏ khoảng trắng không ngắt (định dạng tiền của Intl). */
export const nb = (text: string | null) => (text ?? '').replace(/\u00a0/g, ' ');

/** Quản lý đăng kí trình duyệt này làm quầy rồi đăng xuất. */
export async function registerDevice(page: Page, register: string, name: string): Promise<void> {
  await login(page, MANAGER);
  await page.goto('/admin/devices');
  // chờ danh sách quầy tải xong (ô chọn sẵn quầy đầu tiên) rồi mới mở
  const select = page.getByRole('combobox', { name: /^Quầy \d/ });
  await expect(select).toBeVisible();
  await select.click();
  await page.getByRole('option', { name: register }).click();
  await page.getByLabel('Tên máy').fill(name);
  await page.getByTestId('register-device').click();
  await expect(page.getByTestId('device-indicator')).toContainText(register);
  await logout(page);
}

/** Thông báo nổi có chữ này. */
export async function toast(page: Page, text: string | RegExp): Promise<void> {
  await expect(page.locator('.p-toast').getByText(text).first()).toBeVisible();
}

/**
 * PDF do máy chủ tạo thật (kiểm mã trả về, kiểu PDF), nhưng trình duyệt nhận bản chữ để Chromium
 * không bật trình in PDF (chạy không màn hình dễ treo). Trả danh sách đường dẫn PDF đã in.
 */
export async function capturePdfs(
  page: Page,
  pattern = /\/api\/(bills|cash-sessions|returns)\/[^/]+\/pdf$/,
): Promise<string[]> {
  const printed: string[] = [];
  await page.addInitScript(() => {
    window.print = () => undefined;
  });
  await page.route(pattern, async (route) => {
    const response = await route.fetch();
    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toContain('application/pdf');
    expect((await response.body()).subarray(0, 4).toString()).toBe('%PDF');
    printed.push(new URL(route.request().url()).pathname);
    await route.fulfill({ status: 200, contentType: 'text/plain', body: 'PDF' });
  });
  return printed;
}

/** Tìm trong danh sách đang mở: Ctrl+F rồi gõ và Enter (sau khi danh sách tải xong). */
export async function searchList(page: Page, text: string): Promise<void> {
  await expect(page.locator('tr.ob-list-row, .ob-state').first()).toBeVisible();
  await page.keyboard.press('Control+KeyF');
  await expect(page.locator('#list-search')).toBeFocused();
  await page.locator('#list-search').fill(text);
  await page.locator('#list-search').press('Enter');
}

/** Chọn một mục của ô chọn PrimeNG theo nhãn. */
export async function choose(
  page: Page,
  label: string | RegExp,
  option: string,
  scope: Page | Locator = page,
): Promise<void> {
  await scope.getByRole('combobox', { name: label }).click();
  await page.getByRole('option', { name: option, exact: true }).click();
}

/** Số trong chữ ("1.250.000 ₫" → 1250000; "−2" → -2). */
export function numberOf(text: string | null): number {
  const clean = nb(text).trim();
  const value = Number(clean.replace(/[^\d]/g, '') || '0');
  return /^[−-]/.test(clean) ? -value : value;
}

/** Tồn bán được của sản phẩm ở cửa hàng mặc định (màn hình Tồn kho). */
export async function stockOf(page: Page, productId: string): Promise<number> {
  await page.goto('/inventory/stock');
  await expect(page.getByRole('heading', { name: 'Tồn kho' })).toBeVisible();
  await searchList(page, productId);
  const row = page.getByTestId('stock-row-' + productId);
  await expect(page.locator('tr.ob-list-row')).toHaveCount(1);
  await expect(row).toBeVisible();
  return numberOf(await row.getByTestId('stock-on-hand').textContent());
}

/** Nút xác nhận của hộp thoại hỏi lại (p-confirmdialog). */
export function confirmButton(page: Page, name: string) {
  return page.locator('.p-confirmdialog').getByRole('button', { name, exact: true });
}
