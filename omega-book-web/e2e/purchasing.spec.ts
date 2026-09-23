import { expect, test } from '@playwright/test';

import {
  ACCOUNTANT,
  MANAGER,
  STAFF,
  choose,
  collectConsoleErrors,
  confirmButton,
  login,
  logout,
  nb,
  numberOf,
  searchList,
  stockOf,
  toast,
} from './support';

/**
 * Nhập hàng trên web (W4) với máy chủ thật: lập đơn đặt hàng, đặt hàng, nhận một phần (có hàng
 * hỏng) → tồn kho tăng, hàng đang về; đóng đơn; kế toán thanh toán công nợ nhà cung cấp; nhân viên
 * bán hàng không lập đơn, không xem công nợ, không xuất huỷ. Không chụp màn hình: chỉ kiểm chữ và
 * vai trò trên DOM.
 */
test.describe.configure({ mode: 'serial' });

const PRODUCT = 'SP11020002';
let orderId = '';
let receiptId = '';

test('lập đơn, đặt hàng, nhận một phần: tồn kho tăng; đóng đơn khi NCC không giao nốt', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  const before = await stockOf(page, PRODUCT);

  await page.goto('/purchasing/orders');
  await expect(page.getByRole('heading', { name: 'Đơn đặt hàng' })).toBeVisible();
  await page.getByTestId('order-create').click();
  const editor = page.getByTestId('order-editor');
  await expect(editor).toBeVisible();
  await page.getByTestId('order-save').click();
  await expect(editor.getByTestId('order-editor-error')).toHaveText('Chưa chọn nhà cung cấp');
  await choose(page, 'Nhà cung cấp', 'NCC0001 - Kim Đồng', editor);
  await expect(editor.getByTestId('order-terms')).toHaveText('Chiết khấu sách 30% · nợ 30 ngày');
  await page.locator('#order-product').fill(PRODUCT);
  await page.locator('#order-product').press('Enter');
  await expect(editor.getByTestId('line-' + PRODUCT)).toContainText('Sách sắp hết hàng');
  await expect(editor.getByLabel('Chiết khấu ' + PRODUCT)).toHaveValue('30');
  await expect(editor.getByLabel('Giá nhập ' + PRODUCT)).toHaveValue('35000');
  await editor.getByLabel('Số lượng ' + PRODUCT).fill('5');
  await editor.getByLabel('Số lượng ' + PRODUCT).press('Tab');
  await expect(editor.getByTestId('order-editor-total')).toContainText('175.000');
  await page.locator('#order-note').fill('Đơn e2e');
  await page.getByTestId('order-save').click();
  await toast(page, /Đã lưu nháp đơn \S+\. Bấm "Đặt hàng" để chốt đơn/);

  const detail = page.getByTestId('order-detail');
  await expect(detail.getByTestId('order-status')).toHaveText('Nháp');
  orderId = ((await detail.getByRole('heading').first().textContent()) ?? '').trim();
  expect(orderId).not.toBe('');
  await expect(detail.getByTestId('order-total')).toContainText('175.000');
  await expect(page.getByTestId('order-receive')).toHaveCount(0);

  // Đặt hàng
  await page.getByTestId('order-place').click();
  await expect(page.locator('.p-confirmdialog')).toContainText(`Chốt đơn ${orderId} gửi Kim Đồng`);
  await confirmButton(page, 'Đặt hàng').click();
  await toast(page, `Đã đặt hàng ${orderId}`);
  await expect(detail.getByTestId('order-status')).toHaveText('Đã đặt');
  await expect(page.getByTestId('order-edit')).toHaveCount(0);

  // Nhận một phần: 3 đạt, 1 hỏng (cần ghi chú), còn 1 chưa giao
  await page.getByTestId('order-receive').click();
  const receive = page.getByTestId('receive-dialog');
  await expect(receive.getByLabel('Nhận đạt ' + PRODUCT)).toHaveValue('5');
  await receive.getByLabel('Nhận đạt ' + PRODUCT).fill('6');
  await page.getByTestId('receive-submit').click();
  await expect(receive.getByTestId('receive-error')).toContainText(
    `${PRODUCT} chỉ còn 5 cái chưa giao`,
  );
  await receive.getByLabel('Nhận đạt ' + PRODUCT).fill('3');
  await receive.getByLabel('Hỏng/thiếu ' + PRODUCT).fill('1');
  await page.getByTestId('receive-submit').click();
  await expect(receive.getByTestId('receive-error')).toHaveText(
    `Ghi chú lí do hỏng/thiếu của ${PRODUCT}`,
  );
  await receive.getByLabel('Ghi chú ' + PRODUCT).fill('Rách bìa');
  await page.locator('#receipt-document').fill('HD-E2E-01');
  await expect(receive.getByTestId('receive-value')).toContainText('105.000');
  await page.getByTestId('receive-submit').click();
  await toast(page, /Đã lập phiếu nhập kho \S+/);
  await expect(detail.getByTestId('order-status')).toHaveText('Đang nhận');
  await expect(detail.getByTestId('order-remaining')).toContainText('2/5 cái');
  await expect(detail.getByTestId('order-receipts')).toContainText('HD-E2E-01');
  receiptId = (
    (await detail.getByTestId('order-receipts').locator('tbody tr td').first().textContent()) ?? ''
  ).trim();

  // Tồn kho tăng 3 (hàng hỏng không nhập kho), 2 cái đang về
  expect(await stockOf(page, PRODUCT)).toBe(before + 3);
  await expect(page.getByTestId('stock-row-' + PRODUCT).getByTestId('stock-on-order')).toHaveText(
    '2',
  );

  // Đóng đơn: lí do bắt buộc
  await page.goto('/purchasing/orders');
  await searchList(page, orderId);
  await page.getByTestId('order-row-' + orderId).click();
  await page.getByTestId('order-close').click();
  const reason = page.getByTestId('reason-dialog');
  await expect(reason).toContainText('Còn 2 sản phẩm chưa giao sẽ không nhận nữa');
  await page.getByTestId('reason-ok').click();
  await expect(reason).toContainText('Vui lòng nhập lí do');
  await page.locator('#reason-text').fill('NCC hết hàng');
  await page.getByTestId('reason-ok').click();
  await toast(page, `Đã đóng đơn ${orderId}`);
  await expect(detail.getByTestId('order-status')).toHaveText('Đã đóng');
  await expect(detail.getByTestId('order-close-reason')).toHaveText('NCC hết hàng');
  await expect(page.getByTestId('order-close')).toHaveCount(0);

  // Phiếu nhập kho của lần nhận
  await page.goto('/purchasing/receipts');
  await searchList(page, receiptId);
  const row = page.getByTestId('receipt-row-' + receiptId);
  await expect(row).toContainText(orderId);
  await row.click();
  await expect(page.getByTestId('receipt-total')).toContainText('105.000');
  await expect(page.getByTestId('receipt-lines')).toContainText('Rách bìa');
  await page.keyboard.press('Escape');
  await expect(page.getByTestId('receipt-detail')).toHaveCount(0);
  await logout(page);
  expect(errors).toEqual([]);
});

test('kế toán xem công nợ nhà cung cấp và thanh toán', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, ACCOUNTANT);
  await page.goto('/purchasing/payables');
  await expect(page.getByRole('heading', { name: 'Công nợ nhà cung cấp' })).toBeVisible();
  await searchList(page, 'NCC0001');
  await page.getByTestId('payable-row-NCC0001').click();
  const detail = page.getByTestId('payable-detail');
  const balance = numberOf(
    await detail.getByTestId('payable-balance').getByTestId('money-value').textContent(),
  );
  expect(balance).toBeGreaterThanOrEqual(105_000);
  await expect(page.getByTestId('ledger')).toContainText('Nhập hàng');
  await expect(page.getByTestId('ledger')).toContainText(receiptId);

  await page.getByTestId('payable-pay').click();
  const dialog = page.getByTestId('payment-dialog');
  await expect(dialog).toContainText('Số tiền thanh toán được trừ vào các khoản nợ cũ nhất trước');
  await page.locator('#payment-amount').fill('999999999');
  await page.getByTestId('payment-submit').click();
  await expect(dialog).toContainText('Số tiền vượt quá công nợ còn lại');
  await page.locator('#payment-amount').fill('50.000');
  await choose(page, 'Hình thức', 'Tiền mặt', dialog);
  await page.locator('#payment-reference').fill('PC-E2E-01');
  await page.getByTestId('payment-submit').click();
  await toast(page, /Đã ghi nhận thanh toán 50\.000\s₫ cho Kim Đồng, còn nợ/);
  await expect(dialog).toHaveCount(0);
  await expect
    .poll(async () =>
      numberOf(
        await detail.getByTestId('payable-balance').getByTestId('money-value').textContent(),
      ),
    )
    .toBe(balance - 50_000);
  await expect(page.getByTestId('ledger')).toContainText('Thanh toán');
  await expect(page.getByTestId('ledger')).toContainText('PC-E2E-01');
  expect(nb(await page.getByTestId('ledger').textContent())).toContain('-50.000');
  await page.keyboard.press('Escape');
  await expect(detail).toHaveCount(0);
  await logout(page);
  expect(errors).toEqual([]);
});

test('nhân viên bán hàng: nhận hàng được, không lập đơn, không xem công nợ, không xuất huỷ', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  await login(page, STAFF);
  const nav = page.getByRole('navigation');
  await expect(nav.getByRole('link', { name: /Đơn đặt hàng/ })).toBeVisible();
  await expect(nav.getByRole('link', { name: /Công nợ nhà cung cấp/ })).toHaveCount(0);
  await expect(nav.getByRole('link', { name: /Xuất huỷ/ })).toHaveCount(0);

  await page.goto('/purchasing/orders');
  await expect(page.getByRole('heading', { name: 'Đơn đặt hàng' })).toBeVisible();
  await expect(page.getByTestId('order-create')).toHaveCount(0);
  await searchList(page, orderId);
  await page.getByTestId('order-row-' + orderId).click();
  await expect(page.getByTestId('order-status')).toHaveText('Đã đóng');
  await expect(page.getByTestId('order-cancel')).toHaveCount(0);

  await page.goto('/purchasing/receipts');
  await expect(page.getByTestId('receipt-create')).toBeVisible();
  await page.goto('/inventory/stocktakes');
  await expect(page.getByRole('heading', { name: 'Kiểm kê' })).toBeVisible();
  await expect(page.getByTestId('stocktake-open')).toHaveCount(0);
  await page.goto('/inventory/stock');
  await expect(page.getByRole('heading', { name: 'Tồn kho' })).toBeVisible();
  await expect(page.getByTestId('stock-export')).toBeVisible();

  for (const path of [
    '/purchasing/payables',
    '/inventory/write-offs',
    '/purchasing/supplier-returns',
  ]) {
    await page.goto(path);
    await expect(page.getByText('Tài khoản của bạn không thể sử dụng chức năng này')).toBeVisible();
    await expect(page.getByTestId('greeting')).toBeVisible();
  }
  await logout(page);
  expect(errors).toEqual([]);
});
