import { readFile } from 'node:fs/promises';

import { Page, expect, test } from '@playwright/test';

import {
  ADMIN,
  MANAGER,
  STAFF,
  capturePdfs,
  choose,
  collectConsoleErrors,
  confirmButton,
  login,
  logout,
  nb,
  registerDevice,
  searchList,
  toast,
} from './support';

/**
 * Khuyến mãi và voucher trên web (W5) với máy chủ thật: chương trình khuyến mãi sản phẩm (cảnh báo
 * dưới giá vốn khi kích hoạt, áp vào báo giá ở quầy), khuyến mãi hoá đơn, dừng có lí do; đợt voucher
 * (sinh mã, kích hoạt, phát hành, in phiếu PDF, xuất Excel), dùng mã ở quầy, mã đã dùng bị từ chối;
 * phân quyền. Dùng SP11020003 (test bán hàng sau không dùng) và dừng mọi chương trình đã tạo ở cuối.
 * Không chụp màn hình: chỉ kiểm chữ và vai trò trên DOM.
 */
const PRODUCT = 'SP11020003';
const PRODUCT_PROMO = 'KM e2e sách giảm 40%';
const ORDER_PROMO = 'KM e2e hoá đơn giảm 3.000';
const BATCH = 'Đợt e2e giảm 5.000';

test.describe.configure({ mode: 'serial' });

let productPromo = '';
let batchId = '';
let voucher = '';

async function openPromotions(page: Page): Promise<void> {
  await page.goto('/catalog/promotions');
  await expect(page.getByRole('heading', { name: 'Chương trình khuyến mãi' })).toBeVisible();
}

async function openSales(page: Page): Promise<void> {
  await page.goto('/sales/pos');
  await expect(page.locator('#sales-search')).toBeFocused();
  await expect(page.getByTestId('cash-chip')).toContainText('Ca CATEST0001');
}

async function walkInWith(page: Page, ...codes: string[]): Promise<void> {
  await page.locator('#sales-search').focus();
  await page.keyboard.press('Alt+KeyL');
  await expect(page.getByTestId('customer-name')).toContainText('Khách lẻ');
  for (const code of codes) {
    await page.locator('#sales-search').fill(code);
    await page.locator('#sales-search').press('Enter');
  }
}

async function cancelOrder(page: Page): Promise<void> {
  await page.getByTestId('cancel-order').click();
  await confirmButton(page, 'Huỷ đơn').click();
  await toast(page, 'Đã hủy thành công hóa đơn');
  await expect(page.getByTestId('cart-count')).toHaveText('0');
}

/** Đóng ngăn kéo chi tiết bằng nút đóng của nó. */
async function closeDrawer(page: Page): Promise<void> {
  await page.locator('.p-drawer .p-drawer-close-button').click();
  await expect(page.locator('.p-drawer')).toHaveCount(0);
}

/** Dừng chương trình đang mở ở ngăn kéo, có lí do. */
async function stopShown(page: Page, reason: string): Promise<void> {
  await page.getByTestId('promo-stop').click();
  const dialog = page.getByTestId('reason-dialog');
  await expect(dialog).toContainText('Hoá đơn tính tiền sau lúc này không còn được hưởng');
  await page.locator('#reason-text').fill(reason);
  await page.getByTestId('reason-ok').click();
  await expect(page.getByTestId('promo-status')).toHaveText('Đã dừng');
  await expect(page.getByTestId('promo-stop-reason')).toHaveText(reason);
}

test('khuyến mãi sản phẩm: lưu nháp, kích hoạt có cảnh báo dưới giá vốn, áp vào quầy', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  await registerDevice(page, 'Quầy 1', 'Máy khuyến mãi e2e');
  await login(page, MANAGER);
  await openPromotions(page);
  await page.getByTestId('promo-create-product').click();
  const editor = page.getByTestId('promo-editor');
  await expect(editor).toBeVisible();
  await page.locator('#promo-name').fill(PRODUCT_PROMO);
  await page.locator('#promo-discount').fill('40');
  await page.locator('#promo-product-code').fill(PRODUCT);
  await page.locator('#promo-product-code').press('Enter');
  await expect(page.getByTestId('promo-product-' + PRODUCT)).toBeVisible();
  // Thêm trùng: báo ngay, không thêm dòng
  await page.locator('#promo-product-code').fill(PRODUCT);
  await page.locator('#promo-product-code').press('Enter');
  await expect(page.getByTestId('promo-product-error')).toHaveText(
    `Sản phẩm ${PRODUCT} đã có trong danh sách`,
  );
  await expect(page.getByTestId('promo-product-count')).toHaveText('1 sản phẩm');
  await expect(page.getByTestId('promo-preview-headline')).toContainText(
    'Giảm 40% giá bán cho 1 sản phẩm',
  );
  await page.getByTestId('promo-save').click();
  await toast(page, /Đã lưu nháp chương trình .*\. Bấm "Kích hoạt" để áp dụng/);
  const detail = page.getByTestId('promo-detail');
  await expect(page.getByTestId('promo-status')).toHaveText('Nháp');
  productPromo = (await page.getByTestId('promo-id').textContent())!.trim();
  // Giá khuyến mãi 18.000 dưới giá vốn 20.000: cảnh báo, không chặn
  await expect(page.getByTestId('promo-warnings')).toContainText('Dưới giá vốn');
  await expect(detail.getByTestId('promo-detail-product-' + PRODUCT)).toContainText('18.000');

  await page.getByTestId('promo-activate').click();
  const confirm = page.locator('.p-confirmdialog');
  await expect(confirm).toContainText(`Kích hoạt chương trình "${PRODUCT_PROMO}"?`);
  await expect(confirm).toContainText('Lưu ý:');
  await expect(confirm).toContainText('Dưới giá vốn');
  await confirmButton(page, 'Kích hoạt').click();
  await toast(page, `Đã kích hoạt chương trình ${productPromo}`);
  await expect(page.getByTestId('promo-status')).toHaveText('Đang diễn ra');
  await expect(page.getByTestId('promo-history')).toContainText('Kích hoạt');
  await expect(page.getByTestId('promo-delete')).toHaveCount(0);
  await expect(page.locator('.p-confirmdialog')).toHaveCount(0);
  await page.keyboard.press('Escape');
  await expect(page.getByTestId('promo-row-' + productPromo)).toContainText('Đang diễn ra');
  await logout(page);

  // Ở quầy: giá sau giảm 18.000, ghi tên chương trình trên dòng
  await login(page, STAFF);
  await openSales(page);
  await walkInWith(page, PRODUCT);
  const line = page.getByTestId('cart-line-' + PRODUCT);
  await expect(line).toContainText(PRODUCT_PROMO);
  expect(nb(await line.textContent())).toContain('−12.000');
  await expect(page.getByTestId('total-due')).toContainText('18.000');
  await cancelOrder(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('khuyến mãi hoá đơn: áp vào báo giá ở quầy, dừng có lí do', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await registerDevice(page, 'Quầy 1', 'Máy khuyến mãi e2e');
  await login(page, MANAGER);
  await openPromotions(page);
  await page.getByTestId('promo-create-order').click();
  const editor = page.getByTestId('promo-editor');
  await expect(editor).toBeVisible();
  await page.locator('#promo-name').fill(ORDER_PROMO);
  await choose(page, 'Cách giảm', 'Giảm tiền', editor);
  await page.locator('#promo-discount').fill('3000');
  await page.locator('#promo-min').fill('30000');
  // Chỉ có quyền ở cửa hàng gốc: chọn sẵn cửa hàng đó
  await expect(page.locator('#store-ST001')).toBeChecked();
  await expect(page.getByTestId('promo-preview-headline')).toContainText(
    'Giảm 3.000 ₫ cho đơn từ 30.000 ₫',
  );
  await page.getByTestId('promo-save').click();
  await toast(page, /Đã lưu nháp chương trình/);
  const orderPromo = (await page.getByTestId('promo-id').textContent())!.trim();
  await page.getByTestId('promo-activate').click();
  await confirmButton(page, 'Kích hoạt').click();
  await expect(page.getByTestId('promo-status')).toHaveText('Đang diễn ra');
  await expect(page.locator('.p-confirmdialog')).toHaveCount(0);
  await page.keyboard.press('Escape');
  await logout(page);

  // Khách lẻ mua 2 bút bi (40.000): được giảm 3.000 trên hoá đơn
  await login(page, STAFF);
  await openSales(page);
  await walkInWith(page, 'SP21010001', 'SP21010001');
  await expect(page.getByTestId('cart-count')).toHaveText('2');
  await expect(page.getByTestId('promotion-chip')).toContainText(ORDER_PROMO);
  await expect(page.getByTestId('total-due')).toContainText('37.000');
  await cancelOrder(page);
  await logout(page);

  // Dừng: đơn tính tiền sau đó không còn được giảm
  await login(page, MANAGER);
  await openPromotions(page);
  await searchList(page, orderPromo);
  await page.getByTestId('promo-row-' + orderPromo).click();
  await expect(page.getByTestId('promo-status')).toHaveText('Đang diễn ra');
  await stopShown(page, 'Hết ngân sách khuyến mãi');
  await toast(page, `Đã dừng chương trình ${orderPromo}`);
  await expect(page.getByTestId('promo-history')).toContainText('Hết ngân sách khuyến mãi');
  await page.keyboard.press('Escape');
  await logout(page);
  expect(errors).toEqual([]);
});

test('đợt voucher: sinh mã, kích hoạt, phát hành, in phiếu, xuất Excel', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page, /\/api\/voucher-batches\/[^/]+\/codes\/sheet$/);
  await login(page, ADMIN);
  await page.goto('/catalog/vouchers');
  await expect(page.getByRole('heading', { name: 'Voucher' })).toBeVisible();
  await page.getByTestId('voucher-create').click();
  const editor = page.getByTestId('voucher-editor');
  await expect(editor).toBeVisible();
  await page.locator('#voucher-name').fill(BATCH);
  await page.locator('#voucher-prefix').fill('E2E');
  await expect(page.getByTestId('voucher-prefix-hint')).toContainText('Ví dụ mã: E2E-');
  await page.locator('#voucher-discount').fill('5000');
  // Quyền ở mọi cửa hàng: mặc định toàn chuỗi
  await expect(page.locator('#stores-all')).toBeChecked();
  await expect(page.getByTestId('voucher-preview-headline')).toContainText(
    'Mỗi mã giảm 5.000 ₫ cho mọi đơn',
  );
  await page.getByTestId('voucher-save').click();
  await toast(page, /Đã lưu nháp đợt .*\. Sinh hoặc nhập mã, rồi bấm "Kích hoạt"/);
  await expect(page.getByTestId('batch-status')).toHaveText('Nháp');
  batchId = (await page.getByTestId('batch-id').textContent())!.trim();
  // Giảm tiền mà không có đơn tối thiểu: cảnh báo (không chặn) ngay sau khi lưu
  const warnings = page.getByTestId('batch-warnings');
  await expect(warnings).toContainText('Đã lưu, nhưng lưu ý:');
  await expect(warnings).toContainText('không có đơn tối thiểu');
  await page.getByRole('button', { name: 'Đã hiểu' }).click();
  await expect(warnings).toHaveCount(0);
  await page.getByTestId('tab-terms').click();
  await expect(page.getByTestId('tab-terms')).toHaveText('Điều kiện (1)');
  await expect(page.getByTestId('batch-terms')).toContainText('Cảnh báo (không chặn)');
  await page.getByTestId('tab-codes').click();

  // Sinh 3 mã
  await page.getByTestId('codes-generate').click();
  const generate = page.getByTestId('generate-dialog');
  await expect(generate).toContainText('Ví dụ: E2E-');
  await page.locator('#generate-quantity').fill('0');
  await page.getByTestId('generate-submit').click();
  await expect(page.getByTestId('generate-error')).toHaveText('Mỗi lần sinh từ 1 đến 10.000 mã');
  await page.locator('#generate-quantity').fill('3');
  await page.getByTestId('generate-submit').click();
  await toast(page, `Đã sinh 3 mã cho đợt ${batchId}`);
  await expect(page.getByTestId('voucher-total')).toHaveText('3');
  await expect(page.locator('[data-testid^="code-row-"]')).toHaveCount(3);
  await expect(page.getByTestId('codes-page')).toHaveText('Trang 1/1 · 3 mã');

  // Kích hoạt: đợt đã có mã nên không nhắc sinh mã
  await page.getByTestId('batch-activate').click();
  const confirm = page.locator('.p-confirmdialog');
  await expect(confirm).toContainText(`Kích hoạt đợt "${BATCH}"?`);
  await expect(confirm).not.toContainText('Đợt chưa có mã nào');
  await expect(confirm).toContainText('Lưu ý:');
  await confirmButton(page, 'Kích hoạt').click();
  await toast(page, `Đã kích hoạt đợt ${batchId}`);
  await expect(page.getByTestId('batch-status')).toHaveText('Đang chạy');

  // Phát hành mọi mã chưa phát hành
  await page.getByTestId('tab-issue').click();
  await expect(page.locator('#issue-all')).toBeChecked();
  await page.locator('#issue-note').fill('Tặng khách e2e');
  await page.getByTestId('issue-submit').click();
  await expect(confirm).toContainText(`Phát hành mọi mã chưa phát hành (3 mã) của đợt ${batchId}?`);
  await confirmButton(page, 'Phát hành').click();
  await toast(page, 'Đã phát hành 3 mã');
  await expect(page.getByTestId('voucher-issued')).toHaveText('3');

  await page.getByTestId('tab-codes').click();
  const first = page.locator('[data-testid^="code-row-"]').first();
  await expect(first).toContainText('Đã phát hành');
  await expect(first).toContainText('Tặng khách e2e');
  voucher = (await first.getByTestId('code-value').textContent())!.trim();
  expect(voucher).toMatch(/^E2E-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]$/);

  // In phiếu: mọi mã chưa dùng, PDF do máy chủ dựng
  await page.getByTestId('codes-print').click();
  await expect(confirm).toContainText('In 3 phiếu (mọi mã chưa dùng của đợt), 1 trang A4?');
  await confirmButton(page, 'In phiếu').click();
  await expect.poll(() => printed.length).toBe(1);
  expect(printed[0]).toBe(`/api/voucher-batches/${batchId}/codes/sheet`);

  // Xuất Excel: file của máy chủ (xlsx là zip, bắt đầu bằng "PK")
  const exported = page.waitForResponse((r) => r.url().endsWith('/codes/export/xlsx'));
  const download = page.waitForEvent('download');
  await page.getByTestId('codes-export').click();
  const response = await exported;
  expect(response.status()).toBe(200);
  expect(response.headers()['content-type']).toContain('spreadsheetml');
  const file = await download;
  expect(file.suggestedFilename()).toBe(`Voucher_${batchId}.xlsx`);
  const bytes = await readFile((await file.path())!);
  expect(bytes.subarray(0, 2).toString()).toBe('PK');
  await toast(page, `Đã xuất 3 mã ra Voucher_${batchId}.xlsx`);

  await page.getByTestId('tab-history').click();
  await expect(page.getByTestId('voucher-events')).toContainText('Phát hành');
  await expect(page.getByTestId('voucher-events')).toContainText('Sinh mã');
  await closeDrawer(page);
  // Thông báo nổi che nút tài khoản: rời chuột để nó tự tắt
  await page.mouse.move(0, 400);
  await expect(page.locator('.p-toast-message')).toHaveCount(0, { timeout: 15_000 });
  await logout(page);
  expect(errors).toEqual([]);
});

test('dùng mã voucher ở quầy; dùng lại bị từ chối; tra mã thấy hoá đơn', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  expect(voucher).not.toBe('');
  const printed = await capturePdfs(page);
  await registerDevice(page, 'Quầy 1', 'Máy khuyến mãi e2e');
  await login(page, STAFF);
  await openSales(page);
  await walkInWith(page, 'SP21010001');
  await expect(page.getByTestId('cart-count')).toHaveText('1');
  await page.keyboard.press('Alt+KeyV');
  await expect(page.locator('#sales-voucher')).toBeFocused();
  // Gõ không dấu gạch, chữ thường: vẫn nhận
  await page.locator('#sales-voucher').fill(voucher.replace(/-/g, '').toLowerCase());
  await page.locator('#sales-voucher').press('Enter');
  await expect(page.getByTestId('voucher-chip')).toBeVisible();
  await expect(page.getByTestId('voucher-discount')).toContainText('5.000');
  await expect(page.getByTestId('total-due')).toContainText('15.000');
  await page.keyboard.press('F9');
  await expect(page.getByTestId('checkout-panel').getByTestId('checkout-due')).toContainText(
    '15.000',
  );
  await page.keyboard.press('Alt+Digit4');
  const panel = page.getByTestId('checkout-panel');
  await expect(panel.getByTestId('given-total')).toContainText('50.000');
  await expect(panel.getByTestId('change')).toContainText('35.000');
  await page.keyboard.press('Enter');
  await toast(page, /Đã tạo thành công đơn hàng/);
  await expect.poll(() => printed.length).toBe(1);
  await expect(page.getByTestId('cart-count')).toHaveText('0');
  const sale = nb(await page.getByTestId('last-sale-text').textContent());
  const orderId = /Đơn (\S+)/.exec(sale)![1];

  // Mã đã dùng: máy chủ từ chối (bấm nút thay cho phím tắt: khung in hoá đơn vừa giữ tiêu điểm)
  await page.getByRole('button', { name: 'Khách lẻ' }).click();
  await expect(page.getByTestId('customer-name')).toContainText('Khách lẻ');
  await page.locator('#sales-search').fill('SP21010001');
  await page.locator('#sales-search').press('Enter');
  await expect(page.getByTestId('cart-count')).toHaveText('1');
  await page.locator('#sales-voucher').fill(voucher);
  await page.getByTestId('voucher-apply').click();
  await toast(page, /Không áp dụng được mã voucher/);
  await expect(page.getByTestId('voucher-chip')).toHaveCount(0);
  await cancelOrder(page);
  await logout(page);

  // Tra mã: đã dùng ở hoá đơn vừa bán
  await login(page, ADMIN);
  await page.goto('/catalog/vouchers');
  await page.getByTestId('voucher-lookup').click();
  await page.locator('#lookup-code').fill('E2E-0000');
  await page.locator('#lookup-code').press('Enter');
  await expect(page.getByTestId('lookup-error')).toBeVisible();
  await page.locator('#lookup-code').fill(voucher);
  await page.locator('#lookup-code').press('Enter');
  await expect(page.getByTestId('lookup-status')).toHaveText('Đã dùng');
  await expect(page.getByTestId('lookup-code-value')).toHaveText(voucher);
  await expect(page.getByTestId('lookup-history')).toContainText('Dùng ở hoá đơn ' + orderId);
  await expect(page.getByTestId('lookup-history')).toContainText('Giảm 5.000');
  await page.getByTestId('lookup-dialog').press('Escape');
  await logout(page);
  // Máy chủ từ chối mã đã dùng (422), không có mã vừa tra (404): đúng như mong đợi
  expect(errors.filter((e) => !/status of (404|422)/.test(e))).toEqual([]);
});

test('phân quyền: nhân viên không tạo, không vào voucher; quản lý cửa hàng thấy mã bị che', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  await login(page, STAFF);
  await openPromotions(page);
  await expect(page.getByTestId('promo-create-product')).toHaveCount(0);
  await expect(page.getByTestId('promo-create-order')).toHaveCount(0);
  await searchList(page, productPromo);
  await page.getByTestId('promo-row-' + productPromo).click();
  await expect(page.getByTestId('promo-status')).toHaveText('Đang diễn ra');
  await expect(page.getByTestId('promo-stop')).toHaveCount(0);
  await expect(page.getByTestId('promo-edit')).toHaveCount(0);
  await page.keyboard.press('Escape');
  await page.goto('/catalog/vouchers');
  await expect(page.getByText('Tài khoản của bạn không thể sử dụng chức năng này')).toBeVisible();
  await logout(page);

  // Đợt toàn chuỗi; quản lý chỉ có quyền voucher ở ST001, không có quyền xem toàn bộ mã
  await login(page, MANAGER);
  await page.goto('/catalog/vouchers');
  await searchList(page, batchId);
  await page.getByTestId('batch-row-' + batchId).click();
  await expect(page.getByTestId('batch-status')).toHaveText('Đang chạy');
  await expect(page.getByTestId('codes-export').getByRole('button')).toBeDisabled();
  await expect(page.getByTestId('codes-print').getByRole('button')).toBeDisabled();
  await expect(page.getByTestId('codes-generate').getByRole('button')).toBeDisabled();
  await expect(page.getByTestId('codes-hint')).toContainText(
    'Cần quyền "Tạo đợt voucher, sinh, nhập, phát hành, huỷ mã, dừng đợt, mở khoá nhập voucher" ở mọi cửa hàng của đợt',
  );
  await expect(page.getByTestId('batch-stop').getByRole('button')).toBeDisabled();
  const value = await page
    .locator('[data-testid^="code-row-"]')
    .first()
    .getByTestId('code-value')
    .textContent();
  expect(value).toContain('*');
  await page.getByTestId('tab-issue').click();
  await expect(page.getByTestId('issue-notice')).toContainText('Cần quyền');
  await expect(page.getByTestId('issue-submit').getByRole('button')).toBeDisabled();
  await page.keyboard.press('Escape');

  // Dọn: dừng khuyến mãi sản phẩm để các test sau không thấy
  await openPromotions(page);
  await searchList(page, productPromo);
  await page.getByTestId('promo-row-' + productPromo).click();
  await stopShown(page, 'Kết thúc thử nghiệm e2e');
  await page.keyboard.press('Escape');
  await logout(page);
  expect(errors).toEqual([]);
});
