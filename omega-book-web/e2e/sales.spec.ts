import { Page, expect, test } from '@playwright/test';

import { MANAGER, PASSWORD, STAFF, collectConsoleErrors, login, logout } from './support';

/**
 * Bán hàng trên web (W1) với máy chủ thật: đăng kí máy, mở ca, quét/tìm, giỏ, tiền mặt theo tờ, in
 * hoá đơn PDF, kết ca; voucher; đơn tạm; PayOS / MoMo qua cổng giả của E2eServer. Không chụp màn
 * hình: chỉ kiểm chữ và vai trò trên DOM.
 */
const CONTROL = `http://127.0.0.1:${process.env['OMEGA_E2E_CONTROL_PORT'] ?? '8091'}`;
const nb = (text: string | null) => (text ?? '').replace(/\u00a0/g, ' ');

/** Quản lý đăng kí trình duyệt này làm quầy rồi đăng xuất. */
async function registerDevice(page: Page, register: string, name: string): Promise<void> {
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

async function openSales(page: Page): Promise<void> {
  await page.goto('/sales/pos');
  await expect(page.locator('#sales-search')).toBeFocused();
}

/** Khách lẻ (Alt+L) rồi gõ mã sản phẩm, Enter. */
async function walkInWith(page: Page, ...codes: string[]): Promise<void> {
  await page.keyboard.press('Alt+KeyL');
  await expect(page.getByTestId('customer-name')).toContainText('Khách lẻ');
  for (const code of codes) {
    await page.locator('#sales-search').fill(code);
    await page.locator('#sales-search').press('Enter');
  }
}

async function toast(page: Page, text: string | RegExp): Promise<void> {
  await expect(page.locator('.p-toast').getByText(text).first()).toBeVisible();
}

test.describe.configure({ mode: 'serial' });

/**
 * PDF do máy chủ tạo thật (kiểm mã trả về, kiểu PDF), nhưng trình duyệt nhận bản chữ để Chromium
 * không bật trình in PDF (chạy không màn hình dễ treo). Trả danh sách đường dẫn PDF đã in.
 */
async function capturePdfs(page: Page): Promise<string[]> {
  const printed: string[] = [];
  await page.addInitScript(() => {
    window.print = () => undefined;
  });
  await page.route(/\/api\/(bills|cash-sessions)\/[^/]+\/pdf$/, async (route) => {
    const response = await route.fetch();
    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toContain('application/pdf');
    expect((await response.body()).subarray(0, 4).toString()).toBe('%PDF');
    printed.push(new URL(route.request().url()).pathname);
    await route.fulfill({ status: 200, contentType: 'text/plain', body: 'PDF' });
  });
  return printed;
}

test('mở ca, bán bằng tiền mặt theo tờ, in hoá đơn, kết ca', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page);
  await registerDevice(page, 'Quầy 2', 'Máy bán e2e');
  await login(page, STAFF);
  await openSales(page);
  await expect(page.getByTestId('cash-chip')).toContainText('Chưa mở ca');
  await expect(page.getByTestId('session-required')).toContainText('Quầy 2 chưa mở ca');

  // Mở ca: đếm tiền đầu ca theo mệnh giá
  await page.keyboard.press('Alt+KeyC');
  const open = page.getByRole('dialog', { name: /^Mở ca/ });
  await expect(open).toBeVisible();
  await open.getByLabel(/Số tờ 100\.000/).fill('5');
  await expect(open.getByTestId('cash-count-total')).toContainText('500.000');
  await open.getByTestId('cash-open-submit').click();
  await toast(page, /Đã mở ca .* tại Quầy 2/);
  await expect(page.getByTestId('cash-chip')).toContainText(/Ca /);

  // Giỏ hàng: khách lẻ, quét mã hai lần (tăng số lượng), tìm theo tên rồi bấm ô sản phẩm
  await walkInWith(page, 'SP21010001', 'sp21010001');
  await expect(page.getByTestId('cart-line-SP21010001')).toBeVisible();
  await expect(page.getByTestId('cart-count')).toHaveText('2');
  await page.locator('#sales-search').fill('SP11020001');
  await page.getByTestId('product-SP11020001').click();
  await expect(page.getByTestId('cart-count')).toHaveText('3');
  // Xoá dòng đang chọn bằng phím Delete
  await page.locator('#sales-search').blur();
  await page.keyboard.press('Delete');
  await expect(page.getByTestId('cart-line-SP11020001')).toHaveCount(0);
  await expect(page.getByTestId('total-due')).toContainText('40.000');

  // Thanh toán: F9, khách đưa 50.000 (Alt+4) → thối 10.000; Enter xác nhận
  await page.keyboard.press('F9');
  const panel = page.getByTestId('checkout-panel');
  await expect(panel.getByTestId('checkout-due')).toContainText('40.000');
  await page.keyboard.press('Alt+Digit4');
  await expect(panel.getByTestId('given-total')).toContainText('50.000');
  await expect(panel.getByTestId('change')).toContainText('10.000');
  await expect(panel.getByTestId('change-notes')).toHaveText('Thối: 1 × 10.000');
  await page.keyboard.press('Enter');
  await toast(page, /Đã tạo thành công đơn hàng .*Tiền trả lại: 10\.000/);
  await expect.poll(() => printed.length).toBe(1);
  await expect(page.getByTestId('last-sale-text')).toContainText('Tiền thối 10.000');
  await expect(page.getByTestId('cart-count')).toHaveText('0');
  await page.getByTestId('last-sale-print').click();
  await expect.poll(() => printed.length).toBe(2);
  expect(printed[1]).toBe(printed[0]);

  // Kết ca: đếm mù 5 × 100.000 + 2 × 20.000, đồng kiểm là quản lý
  await page.getByTestId('cash-chip').click();
  const settings = page.waitForResponse((r) => r.url().includes('/api/cash-settings/'));
  await page.getByRole('menuitem', { name: 'Kết ca' }).click();
  const close = page.getByRole('dialog', { name: 'Kết ca' });
  await expect(close).toBeVisible();
  await settings;
  await expect(close.getByLabel('Tiền để lại cho ca sau')).not.toHaveValue('');
  await close.getByLabel(/Số tờ 100\.000/).fill('5');
  await close.getByLabel(/Số tờ 20\.000/).fill('2');
  await close.getByLabel('Tiền để lại cho ca sau').fill('500000');
  await close.getByLabel('Mã người đồng kiểm').fill(MANAGER);
  await close.getByLabel('Mật khẩu', { exact: true }).fill(PASSWORD);
  await close.getByTestId('cash-close-submit').click();
  await expect(close.getByTestId('cash-close-confirm')).toContainText('540.000');
  await close.getByTestId('cash-close-submit').click();
  const result = page.getByRole('dialog', { name: /^Đã kết ca/ });
  await expect(result).toContainText('Tiền đếm được: 540.000');
  await expect(result).toContainText('Chênh lệch: Khớp');
  await result.getByTestId('cash-print').click();
  await expect.poll(() => printed.at(-1)).toMatch(/^\/api\/cash-sessions\/.+\/pdf$/);
  await result.getByRole('button', { name: 'Đóng' }).click();
  await expect(page.getByTestId('cash-chip')).toContainText('Chưa mở ca');
  await logout(page);
  expect(errors).toEqual([]);
});

test('voucher: chặn mã dạng mã sản phẩm, báo lí do máy chủ từ chối', async ({ page }) => {
  await login(page, STAFF);
  await openSales(page);
  await walkInWith(page, 'SP21010001');
  await expect(page.getByTestId('cart-count')).toHaveText('1');
  await page.keyboard.press('Alt+KeyV');
  await expect(page.locator('#sales-voucher')).toBeFocused();
  await page.locator('#sales-voucher').fill('SP11020001');
  await page.locator('#sales-voucher').press('Enter');
  await toast(page, 'Chuỗi bắt đầu bằng SP và chữ số là mã sản phẩm, không phải mã voucher');

  await page.locator('#sales-voucher').fill('KHONGCO2026');
  await page.getByTestId('voucher-apply').click();
  await toast(page, /Không áp dụng được mã voucher/);
  // Mã còn trong ô mà chưa áp dụng: không cho thanh toán
  await page.keyboard.press('F9');
  await toast(page, /Mã voucher trong ô chưa được áp dụng/);
  await expect(page.getByTestId('checkout-panel')).toHaveCount(0);
  await logout(page);
});

test('đơn tạm: lưu tạm, mở lại; tải lại trang không mất giỏ', async ({ page }) => {
  await login(page, STAFF);
  await openSales(page);
  await walkInWith(page, 'SP21010001', 'SP21010001');
  await expect(page.getByTestId('cart-count')).toHaveText('2');

  // Tải lại trang: giỏ còn nguyên (bản lưu trong thẻ trình duyệt, báo giá lại)
  await page.reload();
  await expect(page.getByTestId('cart-count')).toHaveText('2');
  await expect(page.getByTestId('customer-name')).toContainText('Khách lẻ');

  await page.keyboard.press('F2');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Lưu tạm' }).click();
  const saved = page.locator('.p-toast').getByText(/Đã lưu tạm thành công đơn hàng HD\d+/);
  await expect(saved).toBeVisible();
  const draftId = /HD\d+/.exec((await saved.textContent()) ?? '')![0];
  await expect(page.getByTestId('cart-count')).toHaveText('0');
  const tab = page.getByTestId(`draft-tab-${draftId}`);
  await expect(tab).toContainText('1 sp');
  await tab.click();
  await expect(page.getByTestId('cart-count')).toHaveText('2');
  await expect(page.getByTestId('order-info')).toHaveText(`Đơn tạm ${draftId}`);

  // Xoá đơn tạm đang mở bằng nút x trên tab
  await tab.getByRole('button', { name: /Xoá đơn tạm/ }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Xoá' }).click();
  await toast(page, `Đã xóa thành công đơn lưu tạm ${draftId}`);
  await expect(tab).toHaveCount(0);
  await logout(page);
});

test('PayOS và MoMo: mã QR vẽ tại máy, khách trả qua cổng giả, đơn tự hoàn tất', async ({
  page,
  request,
}) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page);
  await registerDevice(page, 'Quầy 1', 'Máy QR e2e');
  await login(page, STAFF);
  await openSales(page);
  await expect(page.getByTestId('cash-chip')).toContainText('Ca CATEST0001');

  for (const [key, path, title] of [
    ['Alt+KeyP', 'payos', 'Khách quét mã VietQR bằng ứng dụng ngân hàng bất kì'],
    ['Alt+KeyM', 'momo', 'Khách quét mã bằng ứng dụng MoMo'],
  ] as const) {
    await walkInWith(page, 'SP21010001');
    await expect(page.getByTestId('cart-count')).toHaveText('1');
    await page.keyboard.press('F9');
    const panel = page.getByTestId('checkout-panel');
    await page.keyboard.press(key);
    await expect(panel.getByRole('button', { name: 'Tạo mã QR' })).toBeFocused();
    await page.keyboard.press('Enter');
    const gateway = panel.getByTestId('gateway-pane');
    await expect(gateway).toContainText(title);
    await expect(gateway.getByRole('img', { name: /Mã QR/ })).toBeVisible();
    await expect(gateway.getByTestId('gateway-countdown')).toContainText(
      /Mã hết hạn sau \d\d:\d\d/,
    );
    await expect(gateway.getByTestId('gateway-status')).toHaveText('Đang chờ khách thanh toán…');

    const before = printed.length;
    const paid = await request.post(`${CONTROL}/pay/${path}`);
    expect(paid.ok()).toBe(true);
    await toast(page, /Đã tạo thành công đơn hàng/);
    await expect.poll(() => printed.length).toBe(before + 1);
    await expect(page.getByTestId('checkout-panel')).toHaveCount(0);
    expect(nb(await page.getByTestId('last-sale-text').textContent())).toContain(
      path === 'payos' ? 'Chuyển khoản (PayOS)' : 'Ví MoMo',
    );
  }

  // Huỷ mã khi khách đổi ý
  await walkInWith(page, 'SP21010001');
  await expect(page.getByTestId('cart-count')).toHaveText('1');
  await page.keyboard.press('F9');
  await page.keyboard.press('Alt+KeyP');
  await expect(page.getByRole('button', { name: 'Tạo mã QR' })).toBeFocused();
  await page.keyboard.press('Enter');
  const gateway = page.getByTestId('gateway-pane');
  await expect(gateway.getByTestId('gateway-status')).toHaveText('Đang chờ khách thanh toán…');
  await page.keyboard.press('Alt+KeyX');
  await expect(gateway.getByTestId('gateway-status')).toContainText('Đã huỷ mã');
  await page.getByTestId('checkout-back').click();
  await expect(page.getByTestId('cart-count')).toHaveText('1');
  await logout(page);
  expect(errors).toEqual([]);
});
