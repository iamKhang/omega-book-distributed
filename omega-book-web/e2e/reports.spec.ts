import { readFile } from 'node:fs/promises';

import { Download, Page, expect, test } from '@playwright/test';

import {
  MANAGER,
  STAFF,
  capturePdfs,
  choose,
  collectConsoleErrors,
  login,
  logout,
  nb,
  numberOf,
  registerDevice,
} from './support';

/**
 * Thống kê trên web (W7) với máy chủ thật: doanh thu tháng này đổi đúng sau một hoá đơn bán trong
 * lần chạy (so số trước/sau, không so tổng cố định vì các spec khác cũng bán), mở chứng từ từ bảng
 * số liệu của biểu đồ, xuất Excel; các màn hình thống kê khác tải và lọc được; tài khoản không có
 * quyền xem thống kê. Không chụp màn hình: chỉ kiểm chữ và vai trò trên DOM.
 */
test.describe.configure({ mode: 'serial' });

const HOME_STORE = 'OmegaBook Nguyễn Văn Bảo';
let billId = '';

/** Hôm nay theo giờ Việt Nam: [dd/MM/yyyy, yyyy-MM-dd]. */
function today(): [string, string] {
  const parts = new Intl.DateTimeFormat('en-GB', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'Asia/Ho_Chi_Minh',
  }).formatToParts(new Date());
  const get = (type: string) => parts.find((p) => p.type === type)!.value;
  return [
    `${get('day')}/${get('month')}/${get('year')}`,
    `${get('year')}-${get('month')}-${get('day')}`,
  ];
}

/** Đợi số liệu tải xong (dòng trạng thái ghi phạm vi số liệu). */
async function loaded(page: Page, text: string | RegExp = 'Cửa hàng:'): Promise<void> {
  await expect(page.getByTestId('report-status')).toContainText(text);
  await expect(page.getByTestId('report-status')).not.toContainText('Đang tải');
}

async function openReport(page: Page, url: string, heading: string): Promise<void> {
  await page.goto(url);
  await expect(page.getByRole('heading', { name: heading, level: 1 })).toBeVisible();
  await loaded(page);
}

async function period(page: Page, name: string): Promise<void> {
  await page.getByRole('group', { name: 'Kỳ thống kê' }).getByRole('button', { name }).click();
}

async function salesFigures(page: Page): Promise<{ bills: number; netSales: number }> {
  const bills = numberOf(await page.getByTestId('tile-bills').textContent());
  const detail = nb(await page.getByTestId('tile-revenue-detail').textContent());
  expect(detail).toMatch(/^Gồm VAT: /);
  // Ô số khớp dòng tổng của bảng theo thời gian
  const total = page.getByTestId('sales-period-table').locator('tfoot td');
  await expect(total.first()).toHaveText('Tổng');
  expect(numberOf(await total.nth(1).textContent())).toBe(bills);
  return { bills, netSales: numberOf(detail) };
}

async function xlsx(download: Download): Promise<void> {
  const bytes = await readFile((await download.path())!);
  expect(bytes.subarray(0, 2).toString()).toBe('PK');
}

/** Thông báo nổi che nút tài khoản: rời chuột để nó tự tắt rồi mới đăng xuất. */
async function quietLogout(page: Page): Promise<void> {
  await page.mouse.move(0, 400);
  await expect(page.locator('.p-toast-message')).toHaveCount(0, { timeout: 15_000 });
  await logout(page);
}

test('doanh thu tháng này tăng đúng sau một hoá đơn; mở chứng từ từ biểu đồ; xuất Excel', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page);
  const [todayText, todayIso] = today();

  // Trước khi bán: số liệu tháng này của mọi cửa hàng quản lý được xem
  await login(page, MANAGER);
  await openReport(page, '/reports/sales', 'Thống kê doanh thu');
  await expect(
    page.getByRole('group', { name: 'Kỳ thống kê' }).getByRole('button', { name: 'Tháng này' }),
  ).toHaveAttribute('aria-pressed', 'true');
  await expect(page.getByTestId('report-status')).toContainText('So sánh: Kỳ trước');
  const before = await salesFigures(page);
  await logout(page);

  // Bán một bút bi tiền mặt ở Quầy 1 (ca đang mở của nhân viên bán hàng)
  await registerDevice(page, 'Quầy 1', 'Máy thống kê e2e');
  await login(page, STAFF);
  await page.goto('/sales/pos');
  await expect(page.locator('#sales-search')).toBeFocused();
  await page.keyboard.press('Alt+KeyL');
  await expect(page.getByTestId('customer-name')).toContainText('Khách lẻ');
  await page.locator('#sales-search').fill('SP21010001');
  await page.locator('#sales-search').press('Enter');
  await expect(page.getByTestId('cart-count')).toHaveText('1');
  await page.keyboard.press('F9');
  const checkout = page.getByTestId('checkout-panel');
  await expect(checkout.getByTestId('checkout-due')).toContainText('20.000');
  await page.keyboard.press('Alt+Digit4');
  await checkout.getByRole('button', { name: 'Xác nhận thanh toán' }).click();
  const sold = page.locator('.p-toast').getByText(/Đã tạo thành công đơn hàng HD\d+/);
  await expect(sold).toBeVisible();
  billId = /HD\d+/.exec((await sold.textContent()) ?? '')![0];
  await expect.poll(() => printed.length).toBe(1);
  await quietLogout(page);

  // Sau khi bán: thêm đúng một hoá đơn, doanh số thuần (gồm VAT) thêm 20.000
  await login(page, MANAGER);
  await openReport(page, '/reports/sales', 'Thống kê doanh thu');
  const after = await salesFigures(page);
  expect(after.bills).toBe(before.bills + 1);
  expect(after.netSales).toBe(before.netSales + 20_000);

  // Biểu đồ có câu tóm tắt cho trình đọc màn hình và bảng số liệu thay thế
  await expect(page.getByTestId('sales-chart')).toHaveAttribute('role', 'img');
  await expect(page.getByTestId('sales-chart')).toHaveAttribute(
    'aria-label',
    /Doanh thu thuần theo ngày/,
  );
  await page.getByRole('button', { name: 'Bảng số liệu' }).click();
  const dayLabel = todayText.slice(0, 5);
  await page.getByRole('button', { name: `${dayLabel}: xem chứng từ` }).click();

  // Cửa sổ chứng từ của ngày hôm nay: có hoá đơn vừa bán, xem chi tiết
  const dialog = page.getByRole('dialog', { name: `Chứng từ ${todayText}` });
  await expect(dialog).toBeVisible();
  await expect(dialog.getByTestId('documents-status')).toContainText(
    'chứng từ  ·  Doanh thu thuần:',
  );
  const row = dialog.getByTestId('documents-table').locator('tbody tr', { hasText: billId });
  await expect(row).toHaveCount(1);
  await expect(row).toContainText('Hoá đơn');
  await expect(row).toContainText('Tiền mặt');
  await expect(dialog.getByTestId('document-detail')).toContainText('Chưa chọn chứng từ');
  await row.click();
  const detail = dialog.getByTestId('document-detail');
  await expect(detail.getByRole('heading', { name: `Hoá đơn ${billId}` })).toBeVisible();
  await expect(detail).toContainText('Bút bi');
  await expect(detail).toContainText('20.000');

  // Sắp theo mã chứng từ (bấm tên cột)
  const idHeader = dialog
    .getByTestId('documents-table')
    .getByRole('columnheader', { name: 'Mã chứng từ' });
  await idHeader.getByRole('button').click();
  await expect(idHeader).toHaveAttribute('aria-sort', 'ascending');

  // Xuất Excel danh sách chứng từ
  let download = page.waitForEvent('download');
  await dialog.getByTestId('documents-export').click();
  let file = await download;
  expect(file.suggestedFilename()).toBe(`ChungTu_${todayIso}_${todayIso}.xlsx`);
  await xlsx(file);
  await expect(
    page.locator('.p-toast').getByText(`Đã xuất chứng từ ra ChungTu_${todayIso}_${todayIso}.xlsx`),
  ).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(dialog).toHaveCount(0);

  // Hôm nay ở cửa hàng gốc, không so sánh; mở chứng từ từ một dòng của bảng theo thời gian
  await period(page, 'Hôm nay');
  await choose(page, 'Cửa hàng', HOME_STORE);
  await choose(page, 'So sánh', 'Không so sánh');
  await loaded(page, `Cửa hàng: ${HOME_STORE}`);
  await expect(page.getByTestId('report-status')).toContainText(`Kỳ: ${todayText}`);
  await expect(page.getByTestId('report-status')).toContainText('So sánh: Không so sánh');
  await expect(page.getByTestId('tile-bills')).not.toHaveText('0');
  await expect(
    page.getByTestId('sales-period-table').getByRole('columnheader', { name: 'Kỳ so sánh' }),
  ).toHaveCount(0);
  await page.getByTestId('sales-period-table').locator('tbody tr').first().click();
  await expect(page.getByRole('dialog', { name: `Chứng từ ${todayText}` })).toContainText(billId);
  await page.getByTestId('documents-close').click();
  await expect(page.getByRole('dialog')).toHaveCount(0);

  // Thẻ thanh toán, thuế GTGT
  await page.getByRole('tab', { name: 'Thanh toán' }).click();
  await expect(page.getByTestId('sales-payment-table')).toContainText(
    'Hoá đơn thanh toán tiền mặt',
  );
  await page.getByRole('tab', { name: 'Thuế GTGT' }).click();
  await expect(page.getByTestId('sales-vat-table')).toContainText('Tiền thuế GTGT');

  // Xuất Excel thống kê doanh thu (file do máy chủ dựng)
  download = page.waitForEvent('download');
  await page.getByTestId('report-export').click();
  file = await download;
  expect(file.suggestedFilename()).toBe(`ThongKeDoanhThu_${todayIso}_${todayIso}.xlsx`);
  await xlsx(file);

  // Làm mới bằng phím tắt (F5 để trình duyệt tải lại trang)
  const refreshed = page.waitForResponse((r) => r.url().includes('/api/reports/sales'));
  await page.keyboard.press('Alt+Shift+R');
  expect((await refreshed).status()).toBe(200);
  await loaded(page, `Cửa hàng: ${HOME_STORE}`);

  // Trang chủ: chỉ số hôm nay
  await page.goto('/');
  await expect(page.getByTestId('home-figures')).toContainText('Chỉ hiện số liệu bạn có quyền xem');
  await expect(page.getByTestId('kpi-bills')).not.toContainText('…');
  expect(
    numberOf(await page.getByTestId('kpi-bills').locator('.ob-tile-value').textContent()),
  ).toBeGreaterThan(0);
  await expect(page.getByTestId('kpi-cash')).toContainText('ở các cửa hàng bạn được xem');

  await quietLogout(page);
  expect(errors).toEqual([]);
});

test('các màn hình thống kê khác tải số liệu và lọc được', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  const [todayText] = today();
  await login(page, MANAGER);

  // Hàng hoá: hôm nay có bút bi vừa bán; lọc trên máy; theo nhóm; hàng chậm bán
  await openReport(page, '/reports/products', 'Thống kê hàng hoá');
  await period(page, 'Hôm nay');
  await loaded(page, `Kỳ: ${todayText}`);
  const products = page.getByTestId('product-table');
  await expect(products).toContainText('SP21010001');
  await page.locator('#product-search').fill('SP21010001');
  await expect(products.locator('tbody tr')).toHaveCount(1);
  await expect(page.getByTestId('product-sales-totals')).toContainText(/^1 sản phẩm/);
  await page.locator('#product-search').fill('không có sản phẩm này');
  await expect(products).toContainText('Không có sản phẩm nào bán trong kỳ');
  await expect(page.getByTestId('product-sales-totals')).toContainText('0 sản phẩm (lọc từ');
  await page.getByTestId('product-clear-filters').click();
  await expect(page.getByTestId('product-sales-totals')).not.toContainText('lọc từ');
  await page.getByRole('button', { name: 'Theo nhóm', exact: true }).click();
  await choose(page, 'Nhóm theo', 'Thương hiệu');
  await expect(page.getByRole('heading', { name: 'Theo thương hiệu' })).toBeVisible();
  await expect(page.getByTestId('product-group-note')).toContainText('Chỉ tính văn phòng phẩm');
  await expect(page.getByTestId('product-group-table').locator('tfoot')).toContainText('Tổng');
  await page.getByTestId('product-tab-slow').click();
  await expect(page.getByTestId('product-slow-status')).toContainText('không bán từ');
  await choose(page, 'Không bán trong', '30 ngày');
  await expect(page.getByTestId('product-slow-totals')).toContainText('dòng  ·  Tồn:');

  // Khuyến mãi: đổi cửa hàng
  await openReport(page, '/reports/promotions', 'Thống kê khuyến mãi');
  await choose(page, 'Cửa hàng', HOME_STORE);
  await loaded(page, `Cửa hàng: ${HOME_STORE}`);
  await expect(page.getByTestId('promotion-bill-table')).toContainText('Không có khuyến mãi');
  await expect(page.getByTestId('tile-promotion-bills')).toBeVisible();

  // Voucher: năm nay
  await openReport(page, '/reports/vouchers', 'Thống kê voucher');
  await period(page, 'Năm nay');
  await loaded(page, `Kỳ: 01/01/${todayText.slice(6)}`);
  await expect(page.getByTestId('voucher-bill-table')).toContainText('Có dùng mã voucher');
  await expect(page.getByTestId('tile-voucher-codes')).toContainText('/');

  // Khách hàng: so cùng kỳ năm trước, các thẻ
  await openReport(page, '/reports/customers', 'Thống kê khách hàng');
  await choose(page, 'So sánh', 'Cùng kỳ năm trước');
  await loaded(page, 'So sánh: Cùng kỳ năm trước');
  await expect(page.getByTestId('customer-rank-table')).toBeVisible();
  await page.getByTestId('customer-tab-demographic').click();
  await expect(page.getByTestId('customer-demographic-table')).toContainText('Từ 18 đến 40 tuổi');
  await page.getByTestId('customer-tab-top').click();
  await expect(page.getByTestId('customer-top-table')).toContainText('Số điện thoại');

  // Nhân viên: hôm nay ở cửa hàng gốc, có người bán vừa bán; quản lý xem được ca thu ngân
  await openReport(page, '/reports/employees', 'Thống kê nhân viên');
  await period(page, 'Hôm nay');
  await choose(page, 'Cửa hàng', HOME_STORE);
  await loaded(page, `Cửa hàng: ${HOME_STORE}`);
  await expect(page.getByTestId('employee-seller-table')).toContainText(STAFF);
  await expect(page.getByTestId('employee-seller-totals')).toContainText('Số hoá đơn:');
  await page.getByTestId('employee-tab-cashiers').click();
  await expect(page.getByTestId('employee-cashier-table')).toContainText('Số ca đã mở');

  // Kỳ không hợp lệ: báo ngay, không tải
  await page.getByTestId('report-from').fill('2030-01-02');
  await page.getByTestId('report-to').fill('2030-01-01');
  await page.getByTestId('report-to').dispatchEvent('change');
  await expect(page.getByTestId('report-status')).toHaveText(
    'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc',
  );
  await expect(
    page.getByRole('group', { name: 'Kỳ thống kê' }).getByRole('button', { name: 'Tùy chọn' }),
  ).toHaveAttribute('aria-pressed', 'true');
  await expect(page.getByTestId('report-export').getByRole('button')).toBeDisabled();

  await quietLogout(page);
  expect(errors).toEqual([]);
});

test('nhân viên bán hàng không có quyền xem thống kê', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, STAFF);
  const nav = page.getByRole('navigation');
  await expect(nav.getByRole('link', { name: /Bán hàng/ }).first()).toBeVisible();
  await expect(nav.getByRole('link', { name: /Doanh thu/ })).toHaveCount(0);
  await expect(page.getByTestId('kpi-sales')).toHaveCount(0);
  await page.goto('/reports/sales');
  await expect(page.getByText('Tài khoản của bạn không thể sử dụng chức năng này')).toBeVisible();
  await expect(page.getByTestId('greeting')).toBeVisible();
  await quietLogout(page);
  expect(errors).toEqual([]);
});
