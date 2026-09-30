import { Page, expect, test } from '@playwright/test';

import {
  ACCOUNTANT,
  MANAGER,
  PASSWORD,
  STAFF,
  capturePdfs,
  choose,
  collectConsoleErrors,
  confirmButton,
  login,
  logout,
  nb,
  registerDevice,
  toast,
} from './support';

/**
 * Quỹ tiền mặt trên web (W6) với máy chủ thật: ca thu ngân (kết ca hộ, chênh lệch, giải trình, quản
 * lý xác nhận, in phiếu), kết toán ngày (PDF của máy chủ), quầy và cài đặt quỹ, đối soát PayOS /
 * MoMo (cổng giả của E2eServer, xác nhận tay cần quyền). Chạy sau sales.spec (cùng cơ sở dữ liệu):
 * không đụng ca CATEST0001 mà bán hàng dùng; ca mở trong test đều được kết. Chỉ kiểm chữ, vai trò.
 */
const CONTROL = `http://127.0.0.1:${process.env['OMEGA_E2E_CONTROL_PORT'] ?? '8091'}`;

/** Ngày hôm qua theo giờ Việt Nam (yyyy-MM-dd) như ngày làm việc của máy chủ. */
function yesterday(): { iso: string; text: string } {
  const now = new Date(Date.now() - 24 * 3600 * 1000);
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(now);
  const [y, m, d] = parts.split('-');
  return { iso: parts, text: `${d}/${m}/${y}` };
}

/** Chờ thông báo nổi tự tắt (trước khi đăng xuất, để không che menu). */
async function toastsGone(page: Page): Promise<void> {
  // Chuột đứng trên thông báo thì PrimeNG giữ thông báo lại: đưa chuột ra chỗ khác
  await page.mouse.move(5, 400);
  await expect(page.locator('.p-toast-message')).toHaveCount(0, { timeout: 15_000 });
}

test.describe.configure({ mode: 'serial' });

let sessionId = '';

test('ca thu ngân: kết ca hộ có chênh lệch, giải trình, quản lý xác nhận, in phiếu', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page);
  await registerDevice(page, 'Quầy 2', 'Máy ca e2e');

  // Thu ngân mở ca ở Quầy 2 rồi về (quên kết ca); thu ngân không có màn hình Ca thu ngân
  await login(page, STAFF);
  await page.goto('/sales/pos');
  await expect(page.locator('#sales-search')).toBeFocused();
  await page.keyboard.press('Alt+KeyC');
  const open = page.getByRole('dialog', { name: /^Mở ca/ });
  await open.getByLabel(/Số tờ 100\.000/).fill('5');
  await open.getByTestId('cash-open-submit').click();
  await toast(page, /Đã mở ca .* tại Quầy 2/);
  await expect(page.getByTestId('cash-chip')).toContainText(/Ca \S+/);
  const chip = nb(await page.getByTestId('cash-chip').textContent());
  sessionId = /Ca (\S+)/.exec(chip)![1];
  const nav = page.getByRole('navigation');
  await expect(nav.getByRole('link', { name: /Ca thu ngân/ })).toHaveCount(0);
  await toastsGone(page);
  await logout(page);

  // Quản lý xem danh sách ca: ca đang mở không lộ số tiền phải có (đếm mù)
  await login(page, MANAGER);
  await page
    .getByRole('navigation')
    .getByRole('link', { name: /Ca thu ngân/ })
    .click();
  await expect(page.getByRole('heading', { name: 'Ca thu ngân' })).toBeVisible();
  const row = page.getByTestId('cash-row-' + sessionId);
  await expect(row).toContainText('Đang mở');
  await row.click();
  const detail = page.getByTestId('cash-detail');
  await expect(detail.getByTestId('cash-status')).toContainText('Đang mở');

  // Kết ca hộ: đếm 4 × 100.000 (thiếu 100.000), thu ngân đồng kiểm
  await page.getByTestId('cash-close').click();
  const close = page.getByRole('dialog', { name: 'Kết ca hộ' });
  await expect(close).toContainText('Bạn đang kết ca hộ người mở ca.');
  await expect(close).toContainText(sessionId);
  await close.getByLabel(/Số tờ 100\.000/).fill('4');
  await close.getByLabel('Tiền để lại cho ca sau').fill('400000');
  await close.getByLabel('Mã người đồng kiểm').fill(STAFF);
  await close.getByLabel('Mật khẩu', { exact: true }).fill(PASSWORD);
  await close.getByTestId('cash-close-submit').click();
  await expect(close.getByTestId('cash-close-confirm')).toContainText('400.000');
  await close.getByTestId('cash-close-submit').click();
  const result = page.getByRole('dialog', { name: 'Đã kết ca ' + sessionId });
  await expect(result).toContainText('Chênh lệch');
  await result.getByRole('button', { name: 'Đóng' }).click();

  // Danh sách: chênh lệch −100.000, chưa giải trình
  await expect(row).toContainText('Đã kết ca');
  expect(nb(await page.getByTestId('cash-variance-' + sessionId).textContent())).toContain(
    '100.000',
  );
  await expect(page.getByTestId('cash-handling-' + sessionId)).toHaveText('Chưa giải trình');

  // Chi tiết: xác nhận chưa được khi chưa ghi lí do
  await row.click();
  await expect(detail.getByTestId('cash-status')).toContainText('Đã kết ca');
  await expect(detail.getByTestId('cash-closed-by')).toContainText('(kết hộ)');
  await expect(page.getByTestId('cash-review-button').locator('button')).toBeDisabled();

  // Ghi lí do chênh lệch rồi quản lý xác nhận
  await page.getByTestId('cash-explain').click();
  const note = page.getByTestId('note-dialog');
  await note.getByTestId('note-text').fill('Thối nhầm cho khách 100.000');
  await page.getByTestId('note-ok').click();
  await toast(page, 'Đã ghi lí do chênh lệch');
  await expect(detail.getByTestId('cash-explanation')).toHaveText('Thối nhầm cho khách 100.000');
  await expect(page.getByTestId('cash-review-button').locator('button')).toBeEnabled();
  await page.getByTestId('cash-review-button').click();
  await page.getByTestId('note-text').fill('Đã kiểm camera');
  await page.getByTestId('note-ok').click();
  await toast(page, `Đã xác nhận chênh lệch của ca ${sessionId}`);
  await expect(detail.getByTestId('cash-review')).toContainText('Lê Hoàng Khang');
  await expect(page.getByTestId('cash-handling-' + sessionId)).toHaveText('Quản lý đã xác nhận');

  // In phiếu kết ca: PDF thật của máy chủ
  await page.getByTestId('cash-print').click();
  await expect.poll(() => printed.at(-1)).toBe(`/api/cash-sessions/${sessionId}/pdf`);

  await page.keyboard.press('Escape');
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('kết toán ngày: chặn khi còn ca mở, chốt ngày hôm qua, in phiếu PDF', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page, /\/api\/day-closes\/[^/]+\/pdf$/);
  const day = yesterday();
  await login(page, MANAGER);
  await page.goto('/cash/day-close');
  await expect(page.getByRole('heading', { name: 'Kết toán ngày' })).toBeVisible();

  // Hôm nay: Quầy 1 của cửa hàng còn ca mở sẵn → chưa chốt được
  await page.getByTestId('day-preview').click();
  const preview = page.getByTestId('day-preview-dialog');
  await expect(preview.getByTestId('day-close-message')).toContainText('Chưa chốt được');
  await expect(preview.getByTestId('day-close-message')).toContainText(
    'Quầy 1 (ca CATEST0001) chưa kết ca',
  );
  await expect(preview.getByTestId('day-sessions')).toContainText(sessionId);
  await page
    .getByRole('dialog', { name: 'Số liệu ngày' })
    .getByRole('button', { name: 'Đóng', exact: true })
    .last()
    .click();

  // Hôm qua: không có ca nào → chốt được; nhập tổng tiền máy POS
  await page.getByTestId('day-close-create').click();
  const dialog = page.getByTestId('day-close-dialog');
  await expect(dialog).toBeVisible();
  await expect(dialog.getByTestId('day-close-message')).toContainText('Chưa chốt được');
  await dialog.locator('#day-close-date').fill(day.iso);
  await expect(dialog.getByTestId('day-close-message')).toHaveText(
    'Ngày này đã đủ điều kiện kết toán',
  );
  await dialog.locator('#day-close-atm').fill('0');
  await page.getByTestId('day-close-ok').click();
  await confirmButton(page, 'Chốt sổ').click();
  await toast(page, new RegExp(`Đã kết toán ngày ${day.text} \\(`));
  await confirmButton(page, 'In phiếu').click();
  await expect.poll(() => printed.length).toBe(1);
  expect(printed[0]).toMatch(/^\/api\/day-closes\/.+\/pdf$/);

  // Chi tiết phiếu vừa lập mở sẵn; in lại từ ngăn chi tiết
  const detail = page.getByTestId('day-detail');
  await expect(detail).toContainText(day.text);
  await expect(detail.getByTestId('day-atm-settlement')).toContainText('0');
  await page.getByTestId('day-print').click();
  await expect.poll(() => printed.length).toBe(2);
  expect(printed[1]).toBe(printed[0]);
  await page.keyboard.press('Escape');

  // Chốt lại cùng ngày: đã kết toán
  await page.getByTestId('day-close-create').click();
  await page.getByTestId('day-close-dialog').locator('#day-close-date').fill(day.iso);
  await expect(page.getByTestId('day-close-message')).toContainText('Ngày này đã kết toán: phiếu');
  await page
    .getByRole('dialog', { name: 'Kết toán ngày' })
    .getByRole('button', { name: 'Quay lại', exact: true })
    .click();
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('quầy thu ngân và phiếu hệ thống cũ: xem được, kế toán chỉ xem', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  await page.goto('/cash/registers');
  await expect(page.getByRole('heading', { name: 'Quầy thu ngân', level: 1 })).toBeVisible();
  await expect(page.getByTestId('register-row-ST001-Q1')).toContainText('Quầy 1');
  await expect(page.getByTestId('register-row-ST001-Q2')).toContainText('Quầy 2');
  await expect(page.getByTestId('register-add').locator('button')).toBeEnabled();
  await expect(page.locator('#settings-tolerance')).toBeEditable();
  await page.goto('/cash/legacy');
  await expect(page.getByRole('heading', { name: 'Phiếu hệ thống cũ' })).toBeVisible();
  await expect(page.getByTestId('legacy-note')).toBeVisible();
  await logout(page);

  // Kế toán (xem quỹ toàn chuỗi): không thêm quầy, không sửa cài đặt
  await login(page, ACCOUNTANT);
  await page.goto('/cash/registers');
  await expect(page.getByTestId('register-row-ST001-Q1')).toBeVisible();
  await expect(page.getByTestId('register-add')).toHaveCount(0);
  await expect(page.getByTestId('settings-save')).toHaveCount(0);
  await logout(page);
  expect(errors).toEqual([]);
});

test('đối soát thanh toán: MoMo trả qua cổng giả, PayOS xác nhận tay cần quản lý, đánh dấu đã xử lí', async ({
  page,
  request,
}) => {
  const errors = collectConsoleErrors(page);
  // Hoá đơn tự in khi đơn hoàn tất: nhận bản chữ (Chromium không màn hình không mở trình in PDF)
  await capturePdfs(page);
  await registerDevice(page, 'Quầy 1', 'Máy đối soát e2e');
  await login(page, STAFF);
  await page.goto('/sales/pos');
  await expect(page.getByTestId('cash-chip')).toContainText('Ca CATEST0001');
  // Thu ngân không có quyền đối soát
  await expect(
    page.getByRole('navigation').getByRole('link', { name: /Đối soát thanh toán/ }),
  ).toHaveCount(0);

  const sell = async () => {
    await page.keyboard.press('Alt+KeyL');
    await expect(page.getByTestId('customer-name')).toContainText('Khách lẻ');
    await page.locator('#sales-search').fill('SP21010001');
    await page.locator('#sales-search').press('Enter');
    await expect(page.getByTestId('cart-count')).toHaveText('1');
    await page.keyboard.press('F9');
  };

  // MoMo: khách quét mã, cổng giả báo đã trả → đơn hoàn tất
  await sell();
  await page.keyboard.press('Alt+KeyM');
  await page.getByRole('button', { name: 'Tạo mã QR' }).click();
  await expect(page.getByTestId('gateway-status')).toHaveText('Đang chờ khách thanh toán…');
  expect((await request.post(`${CONTROL}/pay/momo`)).ok()).toBe(true);
  await toast(page, /Đã tạo thành công đơn hàng/);
  await expect(page.getByTestId('checkout-panel')).toHaveCount(0);

  // PayOS: cổng chưa báo; thu ngân không có quyền xác nhận tay → cần mã, mật khẩu quản lý
  await sell();
  await page.keyboard.press('Alt+KeyP');
  await page.getByRole('button', { name: 'Tạo mã QR' }).click();
  await expect(page.getByTestId('gateway-status')).toHaveText('Đang chờ khách thanh toán…');
  await page.getByTestId('gateway-manual').click();
  const manual = page.getByTestId('manual-confirm-dialog');
  await expect(manual.getByLabel('Mã quản lí xác nhận')).toBeVisible();
  await manual.getByLabel('Bằng chứng đã nhận tiền').fill('Đã thấy tiền vào tài khoản cửa hàng');
  await manual.getByLabel('Mã quản lí xác nhận').fill(MANAGER);
  await manual.getByLabel('Mật khẩu quản lí').fill(PASSWORD);
  await manual.getByTestId('manual-confirm-submit').click();
  await toast(page, /Đã tạo thành công đơn hàng/);
  await expect(page.getByTestId('checkout-panel')).toHaveCount(0);
  await toastsGone(page);
  await logout(page);

  // Quản lý: danh sách giao dịch, lọc MoMo, lọc "Cần xử lí" thấy giao dịch xác nhận tay
  await login(page, MANAGER);
  await page
    .getByRole('navigation')
    .getByRole('link', { name: /Đối soát thanh toán/ })
    .click();
  await expect(page.getByRole('heading', { name: 'Đối soát thanh toán' })).toBeVisible();
  await expect(page.locator('tr.ob-list-row').first()).toBeVisible();
  await choose(page, 'Cổng', 'MoMo');
  await expect(page.locator('tr.ob-list-row').first()).toContainText('MoMo');
  await expect(page.locator('tr.ob-list-row', { hasText: 'PayOS' })).toHaveCount(0);
  await choose(page, 'Cổng', 'Cổng: Tất cả');
  await choose(page, 'Vấn đề', 'Cần xử lí');
  const row = page.locator('tr.ob-list-row', { hasText: 'Xác nhận tay' }).first();
  await expect(row).toContainText('PayOS');
  await row.click();
  const detail = page.getByTestId('payment-detail');
  await expect(detail.getByTestId('payment-manual')).toContainText('Lê Hoàng Khang');
  await expect(detail.getByTestId('payment-order')).toHaveText(/\S+/);
  await page.getByTestId('payment-resolve').click();
  await page.getByTestId('note-text').fill('Đã đối chiếu sao kê ngân hàng');
  await page.getByTestId('note-ok').click();
  await toast(page, /Đã đánh dấu đã xử lí giao dịch/);
  await expect(detail.getByTestId('payment-resolved')).toContainText(
    'Đã đối chiếu sao kê ngân hàng',
  );
  await expect(page.getByTestId('payment-resolve').locator('button')).toBeDisabled();
  await page.keyboard.press('Escape');
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});
