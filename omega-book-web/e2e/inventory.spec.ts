import { expect, test } from '@playwright/test';

import {
  MANAGER,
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
 * Kho trên web (W4) với máy chủ thật: chuyển kho ST001 → ST002 rồi cửa hàng nhận báo thiếu; kiểm
 * kê có chênh lệch, ghi nguyên nhân, cân bằng kho; xuất huỷ; thẻ kho và báo cáo nhập – xuất – tồn.
 * Dùng SP11020003 để không đụng hàng các test bán hàng sau dùng. Không chụp màn hình: chỉ kiểm chữ
 * và vai trò trên DOM.
 */
test.describe.configure({ mode: 'serial' });

const PRODUCT = 'SP11020003';
const ST002_STAFF = 'NV020032023002';

test('chuyển kho sang cửa hàng khác; cửa hàng nhận xác nhận, báo thiếu', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  const before = await stockOf(page, PRODUCT);

  await page.goto('/inventory/transfers');
  await expect(page.getByRole('heading', { name: 'Chuyển kho' })).toBeVisible();
  await page.getByTestId('transfer-create').click();
  const dialog = page.getByTestId('transfer-dialog');
  await expect(dialog.getByTestId('transfer-from')).toHaveText('OmegaBook Nguyễn Văn Bảo');
  // Chưa chọn cửa hàng nhận
  await page.getByTestId('transfer-submit').click();
  await expect(dialog.getByTestId('transfer-error')).toHaveText('Chưa chọn cửa hàng nhận');
  await choose(page, 'Đến cửa hàng', 'OmegaBook Lê Đức Thọ');
  await page.getByTestId('transfer-submit').click();
  await expect(dialog.getByTestId('transfer-error')).toHaveText('Chưa có sản phẩm nào');
  await page.locator('#transfer-product').fill(PRODUCT);
  await page.locator('#transfer-product').press('Enter');
  await expect(dialog.getByTestId('line-' + PRODUCT)).toContainText('Sách khuyến mãi đã hết hạn');
  await expect(page.locator('#transfer-product')).toHaveValue('');
  await dialog.getByLabel('Số lượng ' + PRODUCT).fill('2');
  await dialog.getByLabel('Số lượng ' + PRODUCT).press('Tab');
  await expect(dialog.getByTestId('line-total')).toHaveText('1 sản phẩm, 2 cái');
  await page.getByTestId('transfer-submit').click();
  await toast(page, /Đã xuất chuyển \S+ đến OmegaBook Lê Đức Thọ/);

  const detail = page.getByTestId('transfer-detail');
  await expect(detail.getByTestId('transfer-status')).toHaveText('Đang chuyển');
  const transferId = ((await detail.getByRole('heading').first().textContent()) ?? '').trim();
  expect(transferId).not.toBe('');
  await expect(detail.getByTestId('transfer-line-' + PRODUCT)).toContainText('2');
  // Cửa hàng chuyển không nhận được phiếu của mình
  await expect(page.getByTestId('transfer-receive').locator('button')).toBeDisabled();
  await expect(page.getByTestId('transfer-cancel').locator('button')).toBeEnabled();
  expect(await stockOf(page, PRODUCT)).toBe(before - 2);
  await logout(page);

  // Nhân viên cửa hàng nhận
  await login(page, ST002_STAFF);
  const receivedBefore = await stockOf(page, PRODUCT);
  await page.goto('/inventory/transfers');
  await searchList(page, transferId);
  await page.getByTestId('transfer-row-' + transferId).click();
  await expect(page.getByTestId('transfer-detail')).toBeVisible();
  await expect(page.getByTestId('transfer-cancel')).toHaveCount(0);
  await page.getByTestId('transfer-receive').click();
  const receive = page.getByTestId('transfer-receive-dialog');
  await expect(receive).toContainText('Từ OmegaBook Nguyễn Văn Bảo');
  await receive.getByLabel('Thực nhận ' + PRODUCT).fill('1');
  await page.getByTestId('transfer-receive-submit').click();
  await expect(receive.getByTestId('transfer-receive-error')).toHaveText(
    `${PRODUCT} nhận thiếu 1, cần ghi chú lí do`,
  );
  await receive.getByLabel('Ghi chú ' + PRODUCT).fill('Rách bìa 1 cuốn');
  await page.getByTestId('transfer-receive-submit').click();
  await toast(page, `Đã nhận hàng ${transferId}, thiếu 1 sản phẩm`);
  await expect(page.getByTestId('transfer-status')).toHaveText('Đã nhận');
  await expect(page.getByTestId('transfer-shortage')).toContainText('1 cái');
  await expect(page.getByTestId('transfer-line-' + PRODUCT)).toContainText('Rách bìa 1 cuốn');
  expect(await stockOf(page, PRODUCT)).toBe(receivedBefore + 1);
  await logout(page);
  expect(errors).toEqual([]);
});

test('kiểm kê có chênh lệch: ghi nguyên nhân rồi cân bằng kho theo số đếm', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  const before = await stockOf(page, PRODUCT);
  expect(before).toBeGreaterThan(1);

  await page.goto('/inventory/stocktakes');
  await page.getByTestId('stocktake-open').click();
  const open = page.getByTestId('stocktake-open-dialog');
  await open.getByText('Theo danh sách mã sản phẩm').click();
  await page.getByTestId('stocktake-open-submit').click();
  await expect(open.getByTestId('stocktake-open-error')).toHaveText('Nhập ít nhất một mã sản phẩm');
  await page.locator('#scope-ids').fill(`${PRODUCT}, ${PRODUCT}`);
  await page.locator('#stocktake-note').fill('Kiểm kê e2e');
  await page.getByTestId('stocktake-open-submit').click();
  await toast(page, /Đã mở phiếu \S+ với 1 sản phẩm/);
  const detail = page.getByTestId('stocktake-detail');
  await expect(detail.getByTestId('stocktake-status')).toHaveText('Đang kiểm');
  await expect(detail.getByTestId('stocktake-counted')).toHaveText('0/1');

  // Đếm: gõ mã rồi Enter (+1), súng quét (+1), rồi sửa thẳng số đếm thành thiếu 1
  await page.getByTestId('stocktake-count').click();
  const sheet = page.getByTestId('count-sheet');
  const counted = sheet.getByLabel('Thực đếm ' + PRODUCT);
  await expect(page.locator('#count-scan')).toBeFocused();
  await page.locator('#count-scan').fill(PRODUCT.toLowerCase());
  await page.locator('#count-scan').press('Enter');
  await expect(counted).toHaveValue('1');
  await sheet.focus();
  await page.keyboard.type(PRODUCT);
  await page.keyboard.press('Enter');
  await expect(counted).toHaveValue('2');
  await counted.fill(String(before - 1));
  await counted.press('Tab');
  await expect(sheet.getByTestId('count-summary')).toHaveText(
    'Đã đếm 0/1 sản phẩm · 1 dòng chưa lưu',
  );
  await page.getByTestId('count-save').click();
  await toast(page, 'Đã lưu 1 dòng');
  await expect(sheet.getByTestId('count-summary')).toHaveText('Đã đếm 1/1 sản phẩm');
  await expect(sheet.getByTestId('count-' + PRODUCT)).toContainText('−1');
  await page.locator('#main').getByRole('button', { name: 'Đóng', exact: true }).click();
  await expect(sheet).toHaveCount(0);

  // Chưa ghi nguyên nhân: không cân bằng được
  await expect(detail.getByTestId('stocktake-missing')).toContainText(
    '1 sản phẩm bị lệch chưa ghi nguyên nhân',
  );
  await page.getByTestId('stocktake-balance').click();
  await toast(page, 'Chưa cân bằng được kho');

  await page.getByTestId('stocktake-count').click();
  await sheet.getByLabel('Nguyên nhân ' + PRODUCT).fill('Mất 1 cuốn');
  await sheet.getByLabel('Nguyên nhân ' + PRODUCT).press('Tab');
  await page.getByTestId('count-save').click();
  await toast(page, 'Đã lưu 1 dòng');
  await page.locator('#main').getByRole('button', { name: 'Đóng', exact: true }).click();
  await expect(detail.getByTestId('stocktake-missing')).toHaveCount(0);
  await expect(detail.getByTestId('stocktake-shortage')).toHaveText('−1');

  await page.getByTestId('stocktake-balance').click();
  await expect(page.locator('.p-confirmdialog')).toContainText('thiếu 1');
  await confirmButton(page, 'Cân bằng kho').click();
  await toast(page, /Đã cân bằng kho theo phiếu \S+/);
  await expect(detail.getByTestId('stocktake-status')).toHaveText('Đã cân bằng');
  await expect(page.getByTestId('stocktake-balance')).toHaveCount(0);
  expect(await stockOf(page, PRODUCT)).toBe(before - 1);
  await logout(page);
  expect(errors).toEqual([]);
});

test('xuất huỷ hàng bán được; thẻ kho và nhập – xuất – tồn', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  const before = await stockOf(page, PRODUCT);

  await page.goto('/inventory/write-offs');
  await page.getByTestId('write-off-create').click();
  const dialog = page.getByTestId('write-off-dialog');
  await page.getByTestId('write-off-submit').click();
  await expect(dialog.getByTestId('write-off-error')).toHaveText('Vui lòng nhập lí do xuất huỷ');
  await page.locator('#write-off-reason').fill('Sách ướt không bán được');
  await page.locator('#write-off-product').fill(PRODUCT);
  await page.locator('#write-off-product').press('Enter');
  const source = dialog.getByLabel('Lấy từ ' + PRODUCT);
  await expect(source).toHaveValue('DAMAGED');
  await source.selectOption('SELLABLE');
  await page.getByTestId('write-off-submit').click();
  await expect(page.locator('.p-confirmdialog')).toContainText('không khôi phục được');
  await confirmButton(page, 'Xuất huỷ').click();
  await toast(page, /Đã xuất huỷ \S+, giá trị 20\.000/);
  const detail = page.getByTestId('write-off-detail');
  await expect(detail.getByTestId('write-off-total')).toContainText('20.000');
  await expect(detail.getByTestId('write-off-lines')).toContainText('Hàng bán được');
  const writeOffId = ((await detail.getByRole('heading').first().textContent()) ?? '').trim();
  expect(await stockOf(page, PRODUCT)).toBe(before - 1);

  // Chi tiết tồn kho → thẻ kho của sản phẩm
  await page.getByTestId('stock-row-' + PRODUCT).click();
  await expect(page.getByTestId('stock-recent')).toContainText('Xuất huỷ');
  await page.getByTestId('stock-open-card').click();
  await expect(page).toHaveURL(/\/inventory\/stock-card\?store=ST001&product=SP11020003$/);
  await expect(page.getByRole('heading', { name: 'Thẻ kho' })).toBeVisible();
  await expect(page.locator('#list-search')).toHaveValue(PRODUCT);
  const card = page.locator('tbody');
  await expect(card.getByText('Xuất huỷ', { exact: true }).first()).toBeVisible();
  await expect(card.getByText('Điều chỉnh kiểm kê', { exact: true }).first()).toBeVisible();
  await expect(card.getByText('Chuyển kho đi', { exact: true }).first()).toBeVisible();
  await page.locator('#card-reference').fill(writeOffId);
  await page.locator('#card-reference').press('Enter');
  await expect(page.locator('tbody tr')).toHaveCount(1);
  await expect(page.locator('tbody tr')).toContainText('−1');

  await page.getByTestId('tab-summary').click();
  await expect(page.getByText('Chọn kỳ rồi bấm Xem báo cáo')).toBeVisible();
  await page.getByTestId('summary-run').click();
  const row = page.getByTestId('summary-' + PRODUCT);
  await expect(row).toBeVisible();
  expect(numberOf(await row.locator('td').nth(5).textContent())).toBe(before - 1);
  await expect(page.getByTestId('summary-total')).toContainText('sản phẩm · nhập');
  expect(nb(await page.getByTestId('summary-total').textContent())).toContain('giá trị');
  await logout(page);
  expect(errors).toEqual([]);
});
