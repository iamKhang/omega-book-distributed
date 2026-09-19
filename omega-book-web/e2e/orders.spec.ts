import { Page, expect, test } from '@playwright/test';

import {
  ACCOUNTANT,
  MANAGER,
  PASSWORD,
  STAFF,
  capturePdfs,
  collectConsoleErrors,
  login,
  logout,
  nb,
  registerDevice,
  toast,
} from './support';

/**
 * Đơn hàng, đổi trả trên web (W3) với máy chủ thật: tìm hoá đơn vừa bán theo ngày và mã, in lại
 * PDF; lập đơn trả hàng và đơn đổi sang hàng đắt hơn từ hoá đơn đó; xác nhận; kế toán hoàn tiền;
 * quản lý xác nhận đơn khách trả thêm tiền mặt trên quầy chưa mở ca (mở ca ngay trong hộp thoại),
 * tiền vào ca và khớp khi kết ca; tài khoản không có quyền đổi trả. Không chụp màn hình: chỉ kiểm
 * chữ và vai trò trên DOM.
 */
test.describe.configure({ mode: 'serial' });

let billId = '';
let refundReturn = '';
let exchangeReturn = '';

/** Mệnh giá tiền Việt (khung đếm tiền theo tờ), lớn trước. */
const NOTES = [500_000, 200_000, 100_000, 50_000, 20_000, 10_000, 5_000, 2_000, 1_000];
const money = (value: number) => value.toLocaleString('vi-VN');

function amountOf(text: string | null): number {
  return Number(nb(text).replace(/[^\d]/g, ''));
}

async function search(page: Page, text: string): Promise<void> {
  // Danh sách đã tải xong (phím tắt gắn khi màn hình mở)
  await expect(page.locator('tr.ob-list-row, .ob-state').first()).toBeVisible();
  await page.keyboard.press('Control+KeyF');
  await expect(page.locator('#list-search')).toBeFocused();
  await page.locator('#list-search').fill(text);
  await page.locator('#list-search').press('Enter');
}

/** Lập đơn từ trang Tạo đơn đổi trả đang mở hoá đơn; trả về mã đơn. */
async function submitReturn(page: Page): Promise<string> {
  await page.getByTestId('return-submit').click();
  const title = page.getByTestId('return-done').getByRole('heading', { name: /^Đã tạo đơn / });
  await expect(title).toBeVisible();
  return /^Đã tạo đơn (\S+)$/.exec(((await title.textContent()) ?? '').trim())![1];
}

test('tìm hoá đơn vừa bán theo ngày, in lại; lập đơn trả hàng và đơn đổi hàng; xác nhận', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page);
  await registerDevice(page, 'Quầy 1', 'Máy đổi trả e2e');
  await login(page, STAFF);

  // Bán 2 bút bi bằng tiền mặt ở quầy đang mở ca
  await page.goto('/sales/pos');
  await expect(page.locator('#sales-search')).toBeFocused();
  await page.keyboard.press('Alt+KeyL');
  await expect(page.getByTestId('customer-name')).toContainText('Khách lẻ');
  for (const count of ['1', '2']) {
    await page.locator('#sales-search').fill('SP21010001');
    await page.locator('#sales-search').press('Enter');
    await expect(page.getByTestId('cart-count')).toHaveText(count);
  }
  await expect(page.getByTestId('cart-count')).toHaveText('2');
  await page.keyboard.press('F9');
  const checkout = page.getByTestId('checkout-panel');
  await expect(checkout.getByTestId('checkout-due')).toContainText('40.000');
  await page.keyboard.press('Alt+Digit4');
  await expect(checkout.getByTestId('change')).toContainText('10.000');
  await checkout.getByRole('button', { name: 'Xác nhận thanh toán' }).click();
  const sold = page.locator('.p-toast').getByText(/Đã tạo thành công đơn hàng HD\d+/);
  await expect(sold).toBeVisible();
  billId = /HD\d+/.exec((await sold.textContent()) ?? '')![0];
  await expect.poll(() => printed.length).toBe(1);

  // Quản lí đơn bán: lọc ngày mua hôm nay, tìm theo mã
  await page.goto('/sales/bills');
  await expect(page.getByRole('heading', { name: 'Quản lí đơn bán' })).toBeVisible();
  const dates = page.getByTestId('date-filter-ngay-mua');
  await expect(dates).toHaveText(/Ngày mua: Tất cả/);
  await dates.click();
  await page
    .getByRole('group', { name: 'Ngày mua' })
    .getByRole('button', { name: 'Hôm nay' })
    .click();
  const today = new Date().toLocaleDateString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'Asia/Ho_Chi_Minh',
  });
  await expect(dates).toHaveText(new RegExp(`Ngày mua: ${today.replace(/\//g, '\\/')}`));
  await search(page, billId);
  const row = page.getByTestId(`bill-row-${billId}`);
  await expect(row).toBeVisible();
  await expect(page.locator('tr.ob-list-row')).toHaveCount(1);
  await expect(row).toContainText('40.000');
  await row.click();
  const detail = page.getByTestId('bill-detail');
  await expect(detail.getByTestId('bill-total')).toContainText('40.000');
  await expect(detail.getByTestId('bill-lines')).toContainText('Bút bi');
  await page.getByRole('button', { name: 'In lại hoá đơn' }).click();
  await expect.poll(() => printed.at(-1)).toBe(`/api/bills/${billId}/pdf`);

  // Tạo đổi trả từ hoá đơn: trả 1 bút, hoàn tiền qua chuyển khoản
  await page.getByRole('button', { name: 'Tạo đổi trả' }).click();
  await expect(page).toHaveURL(new RegExp(`/sales/returns/new\\?bill=${billId}$`));
  await expect(page.getByTestId('return-bill-state')).toHaveText('Còn được đổi trả');
  await expect(page.locator('#return-bill')).toHaveValue(billId);
  await page.getByTestId('return-next').click();
  await expect(page.getByTestId('return-remaining-SP21010001')).toContainText(
    'Đã mua 2 · Đã đổi trả 0 · Còn lại 2',
  );
  await page.locator('#return-qty-SP21010001').fill('1');
  await page.locator('#return-qty-SP21010001').press('Tab');
  await expect(page.getByTestId('return-damaged-SP21010001')).toHaveText('Không có hàng lỗi');
  const headline = page.getByTestId('return-summary').getByTestId('return-headline');
  await expect(headline).toContainText('Hoàn cho khách');
  await expect(headline).toContainText('20.000');
  await page.getByTestId('return-next').click();
  await expect(page.getByText('Khách trả hàng và nhận lại tiền qua chuyển khoản.')).toBeVisible();
  await page.getByTestId('return-next').click();
  await expect(page.getByTestId('return-review')).toContainText('Bút bi');
  // Thiếu lí do, tài khoản: báo theo ô
  await page.getByTestId('return-submit').click();
  await expect(page.locator('#return-reason-error')).toHaveText('Vui lòng nhập lí do đổi trả');
  await expect(page.locator('#return-bank-number-error')).toHaveText('Vui lòng nhập số tài khoản');
  await page.locator('#return-reason').fill('Khách mua dư một cây');
  await page.locator('#return-bank-name').fill('Vietcombank');
  await page.locator('#return-bank-number').fill('0123456789');
  await page.locator('#return-bank-holder').fill('NGUYEN VAN A');
  refundReturn = await submitReturn(page);
  await expect(page.getByTestId('return-done-message')).toContainText('Khách được hoàn 20.000');

  // Đổi trả tiếp hoá đơn này: đổi bút còn lại sang sách đắt hơn, khách trả thêm
  await page.getByRole('button', { name: 'Đổi trả tiếp hoá đơn này' }).click();
  await expect(page.getByTestId('return-bill-state')).toHaveText('Còn được đổi trả');
  await page.getByTestId('return-next').click();
  await expect(page.getByTestId('return-remaining-SP21010001')).toContainText(
    'Đã đổi trả 1 · Còn lại 1',
  );
  await page.getByRole('button', { name: 'Trả hết' }).click();
  await expect(page.locator('#return-qty-SP21010001')).toHaveValue('1');
  await page.getByTestId('return-next').click();
  await page.getByRole('button', { name: 'Đổi hàng', exact: true }).click();
  await expect(
    page.getByText('Chưa có hàng khách nhận. Nhập mã sản phẩm rồi bấm Thêm.'),
  ).toBeVisible();
  await page.locator('#exchange-code').fill('SP11020001');
  await page.locator('#exchange-code').press('Enter');
  await expect(page.getByTestId('exchange-item-SP11020001')).toContainText('Sách có khuyến mãi');
  await expect(headline).toContainText('Khách trả thêm');
  const due = amountOf(await headline.getByTestId('money-value').textContent());
  expect(due).toBeGreaterThan(0);
  await page.getByTestId('return-next').click();
  await expect(page.getByTestId('return-amount-due-note')).toContainText(
    `Khách trả thêm ${money(due)}`,
  );
  await expect(page.getByTestId('return-bank-card')).toHaveCount(0);
  await page.locator('#return-reason').fill('Khách đổi sang sách');
  exchangeReturn = await submitReturn(page);
  await page.getByRole('button', { name: 'In phiếu' }).click();
  await expect.poll(() => printed.at(-1)).toBe(`/api/returns/${exchangeReturn}/pdf`);

  // Quản lí đơn đổi trả: xác nhận đơn trả hàng (nhân viên có quyền xác nhận)
  await page.getByRole('button', { name: 'Mở Quản lí đơn đổi trả' }).click();
  await expect(page.getByRole('heading', { name: 'Quản lí đơn đổi trả' })).toBeVisible();
  await search(page, billId);
  await expect(page.locator('tr.ob-list-row')).toHaveCount(2);
  await page.getByTestId(`return-row-${refundReturn}`).click();
  const returnDetail = page.getByTestId('return-detail');
  await expect(returnDetail.getByTestId('return-status')).toHaveText('Đang chờ');
  await page.getByTestId('return-approve').click();
  const approve = page.getByTestId('approve-dialog');
  await expect(approve).toContainText(`Xác nhận đơn ${refundReturn}?`);
  await expect(approve.getByTestId('approve-effects')).toContainText(
    'Nhập lại kho 1 sản phẩm còn nguyên vẹn',
  );
  await page.getByTestId('approve-ok').click();
  await toast(page, `Đã xác nhận đơn ${refundReturn}`);
  await expect(returnDetail.getByTestId('return-status')).toHaveText('Đã xác nhận');
  await expect(returnDetail.getByTestId('return-refund')).toContainText('Chờ kế toán chuyển khoản');

  // Nhân viên bán hàng không có quyền hoàn tiền
  await page.goto('/sales/refunds');
  await toast(page, 'Không có quyền');
  await expect(page).toHaveURL(/\/$/);
  await logout(page);
  expect(errors).toEqual([]);
});

test('kế toán hoàn tiền; không lập, không xác nhận được đơn đổi trả', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page);
  await login(page, ACCOUNTANT);

  // Không có nút "Tạo đổi trả" ở hoá đơn, vẫn in lại được
  await page.goto('/sales/bills');
  await search(page, billId);
  await page.getByTestId(`bill-row-${billId}`).click();
  await expect(page.getByTestId('bill-detail')).toBeVisible();
  await expect(page.getByRole('button', { name: 'In lại hoá đơn' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Tạo đổi trả' })).toHaveCount(0);

  // Xem đơn đổi trả, in phiếu; không có Xác nhận / Từ chối
  await page.goto('/sales/returns');
  await search(page, exchangeReturn);
  await page.getByTestId(`return-row-${exchangeReturn}`).click();
  await expect(page.getByTestId('return-status')).toHaveText('Đang chờ');
  await page.getByRole('button', { name: 'In phiếu' }).click();
  await expect.poll(() => printed.at(-1)).toBe(`/api/returns/${exchangeReturn}/pdf`);
  await expect(page.getByTestId('return-approve')).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Từ chối' })).toHaveCount(0);

  // Không vào được Tạo đơn đổi trả
  await page.goto('/sales/returns/new');
  await toast(page, 'Không có quyền');
  await expect(page).toHaveURL(/\/$/);

  // Hoàn tiền: khoản của đơn vừa xác nhận, ghi mã giao dịch
  await page.goto('/sales/refunds');
  await expect(page.getByRole('heading', { name: 'Hoàn tiền' })).toBeVisible();
  const row = page.getByTestId(`refund-row-${refundReturn}`);
  await expect(row).toContainText('20.000');
  await expect(row).toContainText('0123456789');
  await row.click();
  const detail = page.getByTestId('refund-detail');
  await expect(detail.getByTestId('refund-amount')).toContainText('Cần chuyển cho khách');
  await expect(detail).toContainText('NGUYEN VAN A');
  await page.getByTestId('refund-complete').click();
  const form = page.getByTestId('refund-complete-form');
  await expect(page.locator('#refund-reference')).toBeFocused();
  await page.getByTestId('refund-complete-ok').click();
  await expect(form).toContainText('Vui lòng nhập mã giao dịch chuyển khoản');
  await page.locator('#refund-reference').fill('FT26356E2E01');
  await page.locator('#refund-reference').press('Enter');
  await toast(page, `Đã ghi nhận hoàn tiền cho đơn ${refundReturn}`);
  await expect(detail.getByTestId('refund-status')).toHaveText('Đã hoàn tiền');
  await expect(detail.getByTestId('refund-reference')).toHaveText('FT26356E2E01');
  await expect(row).toHaveCount(0);

  // Khoản đã hoàn hiện ở bộ lọc "Đã hoàn tiền" (Esc đóng ngăn chi tiết)
  await page.keyboard.press('Escape');
  await expect(detail).toBeHidden();
  await page.getByRole('combobox', { name: 'Trạng thái' }).click();
  await page.getByRole('option', { name: 'Đã hoàn tiền' }).click();
  await expect(row).toContainText('FT26356E2E01');
  await logout(page);
  expect(errors).toEqual([]);
});

test('khách trả thêm tiền mặt: quầy chưa mở ca thì mở ca rồi xác nhận, tiền khớp khi kết ca', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  await registerDevice(page, 'Quầy 2', 'Máy xác nhận e2e');
  await login(page, MANAGER);
  await page.goto('/sales/returns');
  await search(page, exchangeReturn);
  await page.getByTestId(`return-row-${exchangeReturn}`).click();
  const detail = page.getByTestId('return-detail');
  await expect(detail.getByTestId('return-headline')).toContainText('Khách trả thêm');
  const due = amountOf(
    await detail.getByTestId('return-headline').getByTestId('money-value').textContent(),
  );

  // Quầy 2 chưa mở ca: không xác nhận được, mở ca ngay từ hộp thoại
  await page.getByTestId('return-approve').click();
  const approve = page.getByTestId('approve-dialog');
  await expect(approve.getByTestId('approve-cash')).toContainText('Quầy 2 chưa mở ca');
  await expect(page.getByRole('button', { name: 'Xác nhận đơn' })).toBeDisabled();
  await page.getByTestId('approve-open-cash').click();
  const open = page.getByRole('dialog', { name: /^Mở ca/ });
  await expect(open).toBeVisible();
  await open.getByLabel(/Số tờ 100\.000/).fill('5');
  await open.getByTestId('cash-open-submit').click();
  await toast(page, /Đã mở ca .* tại Quầy 2/);
  await expect(page.getByTestId('cash-chip')).toContainText(/Ca /);

  // Xác nhận: khách trả phần chênh lệch bằng tiền mặt, vào ca của Quầy 2
  await page.getByTestId('return-approve').click();
  await expect(approve.getByTestId('approve-cash')).toContainText(/Tiền thu vào ca \S+ của Quầy 2/);
  await expect(approve.getByRole('button', { name: 'Tiền mặt' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await expect(approve.getByTestId('approve-effects')).toContainText(
    new RegExp(`Thu thêm ${money(due).replace(/\./g, '\\.')}\\s₫ \\(Tiền mặt\\)`),
  );
  await expect(approve.getByTestId('approve-effects')).toContainText(
    'Xuất kho 1 sản phẩm giao cho khách',
  );
  await page.getByTestId('approve-ok').click();
  await toast(page, `Đã xác nhận đơn ${exchangeReturn}`);
  await expect(detail.getByTestId('return-status')).toHaveText('Đã xác nhận');
  await expect(detail.getByTestId('return-headline')).toContainText('Đã thu: Tiền mặt');

  // Kết ca: tiền phải có = tiền đầu ca + tiền khách trả thêm (Esc đóng ngăn chi tiết)
  await page.keyboard.press('Escape');
  await expect(detail).toBeHidden();
  await page.getByTestId('cash-chip').click();
  const settings = page.waitForResponse((r) => r.url().includes('/api/cash-settings/'));
  await page.getByRole('menuitem', { name: 'Kết ca' }).click();
  const close = page.getByRole('dialog', { name: 'Kết ca' });
  await expect(close).toBeVisible();
  await settings;
  const counts = new Map<number, number>([[100_000, 5]]);
  let rest = due;
  for (const note of NOTES) {
    const n = Math.floor(rest / note);
    if (n > 0) {
      counts.set(note, (counts.get(note) ?? 0) + n);
      rest -= n * note;
    }
  }
  expect(rest).toBe(0);
  for (const [note, n] of counts) {
    const label = new RegExp(`^Số tờ ${money(note).replace(/\./g, '\\.')}\\s`);
    await close.getByLabel(label).fill(String(n));
  }
  await close.getByLabel('Tiền để lại cho ca sau').fill('500000');
  await close.getByLabel('Mã người đồng kiểm').fill(STAFF);
  await close.getByLabel('Mật khẩu', { exact: true }).fill(PASSWORD);
  await close.getByTestId('cash-close-submit').click();
  await expect(close.getByTestId('cash-close-confirm')).toContainText(money(500_000 + due));
  await close.getByTestId('cash-close-submit').click();
  const result = page.getByRole('dialog', { name: /^Đã kết ca/ });
  await expect(result).toContainText(`Tiền phải có: ${money(500_000 + due)}`);
  await expect(result).toContainText('Chênh lệch: Khớp');
  await result.getByRole('button', { name: 'Đóng' }).click();
  await expect(page.getByTestId('cash-chip')).toContainText('Chưa mở ca');
  await logout(page);
  expect(errors).toEqual([]);
});
