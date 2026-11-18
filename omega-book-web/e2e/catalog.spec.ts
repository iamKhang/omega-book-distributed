import { Locator, Page, expect, test } from '@playwright/test';

import { MANAGER, STAFF, collectConsoleErrors, login, logout } from './support';

/**
 * Hàng hoá trên web (W2) với máy chủ thật: thương hiệu, nhà cung cấp, sản phẩm có ảnh, nhập từ
 * Excel, in tem mã vạch, khách hàng, quyền chỉ xem. Không chụp màn hình: chỉ kiểm chữ và vai trò
 * trên DOM. Mỗi test đăng xuất ở cuối để test sau (cả file khác) đăng nhập không bị "đang đăng
 * nhập ở nơi khác".
 */
const CONTROL = `http://127.0.0.1:${process.env['OMEGA_E2E_CONTROL_PORT'] ?? '8091'}`;
const ACCOUNTANT = 'NV220032023003';
const nb = (text: string | null) => (text ?? '').replace(/\u00a0/g, ' ');

/** PNG 1×1 hợp lệ (máy chủ đọc được nội dung ảnh). */
const PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==',
  'base64',
);

async function toast(page: Page, text: string | RegExp): Promise<string> {
  const item = page.locator('.p-toast').getByText(text).first();
  await expect(item).toBeVisible({ timeout: 15_000 });
  return nb(await item.textContent());
}

/** Ảnh đã tải và giải mã xong (không phải biểu tượng thay thế, không bị CSP hay máy chủ từ chối). */
async function expectImageLoaded(image: Locator) {
  await expect
    .poll(() => image.evaluate((img: HTMLImageElement) => (img.complete ? img.naturalWidth : 0)))
    .toBeGreaterThan(0);
}

function drawer(page: Page) {
  return page.locator('.p-drawer');
}

/** Ô chọn PrimeNG theo nhãn (trong hộp thoại): mở rồi chọn dòng (danh sách gắn vào body). */
async function choose(page: Page, scope: Locator, label: string, option: string): Promise<void> {
  await scope.getByRole('combobox', { name: label }).click();
  await page.getByRole('option', { name: option, exact: true }).click();
}

/** Đóng khung chi tiết (nếu đang mở) rồi đăng xuất. */
async function closeAndLogout(page: Page): Promise<void> {
  if (await drawer(page).isVisible()) {
    await page.keyboard.press('Escape');
    await expect(drawer(page)).toBeHidden();
  }
  await logout(page);
}

test.describe.configure({ mode: 'serial' });

test('thương hiệu: thêm, sửa, tìm; nhà cung cấp: kiểm tra và thêm', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  await page.goto('/catalog/brands');
  await expect(page.getByRole('heading', { name: 'Thương hiệu' })).toBeVisible();
  await expect(page.getByTestId('brand-row-TH0001')).toContainText('Thiên Long');
  await expect(page.getByTestId('list-page')).toContainText(/Hiển thị 1–\d+ trên \d+ · Trang 1\/1/);

  // Thêm: bỏ trống thì báo dưới ô như máy quầy
  await page.getByRole('button', { name: 'Thêm thương hiệu' }).click();
  const form = page.getByRole('dialog', { name: 'Thêm thương hiệu' });
  await form.getByRole('button', { name: 'Thêm thương hiệu' }).click();
  await expect(form.getByText('Tên thương hiệu không được để trống')).toBeVisible();
  await expect(form.getByText('Quốc gia không được để trống')).toBeVisible();
  await form.getByLabel('Tên thương hiệu').fill('Hồng Hà e2e');
  await form.getByLabel('Quốc gia').fill('Việt Nam');
  await form.getByLabel('Quốc gia').press('Enter');
  const added = await toast(page, /Đã thêm thương hiệu TH\d+/);
  const brandId = /TH\d+/.exec(added)![0];
  // Thêm xong: danh sách tìm theo mã mới, khung chi tiết mở
  await expect(page.locator('#list-search')).toHaveValue(brandId);
  await expect(page.getByTestId(`brand-row-${brandId}`)).toBeVisible();
  await expect(drawer(page).getByTestId('detail-name')).toHaveText('Hồng Hà e2e');
  await expect(drawer(page).getByTestId('brand-products')).toHaveText('0');

  // Sửa từ khung chi tiết
  await drawer(page).getByRole('button', { name: 'Sửa' }).click();
  const edit = page.getByRole('dialog', { name: `Sửa thương hiệu ${brandId}` });
  await expect(edit.getByLabel('Tên thương hiệu')).toHaveValue('Hồng Hà e2e');
  await edit.getByLabel('Quốc gia').fill('Nhật Bản');
  await edit.getByRole('button', { name: 'Lưu thay đổi' }).click();
  await toast(page, `Đã cập nhật thương hiệu ${brandId}`);
  await expect(page.getByTestId(`brand-row-${brandId}`)).toContainText('Nhật Bản');
  await page.keyboard.press('Escape');

  // Tìm bằng Ctrl+F; không có kết quả thì có "Xoá bộ lọc"
  await page.keyboard.press('Control+KeyF');
  await expect(page.locator('#list-search')).toBeFocused();
  await page.locator('#list-search').fill('không có thương hiệu này');
  await page.locator('#list-search').press('Enter');
  await expect(page.getByText('Không có kết quả')).toBeVisible();
  await page.getByTestId('list-clear-filters').click();
  await expect(page.getByTestId('brand-row-TH0001')).toBeVisible();
  // Bàn phím: Tab tới dòng, Enter mở chi tiết
  await page.getByTestId('brand-row-TH0001').focus();
  await page.keyboard.press('Enter');
  await expect(drawer(page).getByTestId('detail-name')).toHaveText('Thiên Long');
  await page.keyboard.press('Escape');

  // Nhà cung cấp
  await page.goto('/catalog/suppliers');
  await expect(page.getByTestId('supplier-row-NCC0001')).toBeVisible();
  await page.getByRole('button', { name: 'Thêm nhà cung cấp' }).click();
  const supplier = page.getByRole('dialog', { name: 'Thêm nhà cung cấp' });
  await supplier.getByLabel('Tên nhà cung cấp').fill('Phương Nam e2e');
  await supplier.getByLabel('Địa chỉ').fill('TP HCM');
  await supplier.getByLabel('Mã số thuế').fill('123');
  await supplier.getByLabel('Chiết khấu sách (%)').fill('30');
  await supplier.getByRole('button', { name: 'Thêm nhà cung cấp' }).click();
  await expect(
    supplier.getByText('Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số'),
  ).toBeVisible();
  await supplier.getByLabel('Mã số thuế').fill('0301234567');
  await supplier.getByRole('button', { name: 'Thêm nhà cung cấp' }).click();
  const supplierToast = await toast(page, /Đã thêm nhà cung cấp NCC\d+/);
  const supplierId = /NCC\d+/.exec(supplierToast)![0];
  await expect(page.getByTestId(`supplier-row-${supplierId}`)).toContainText('30%');
  await expect(drawer(page)).toContainText('Chiết khấu sách');
  await closeAndLogout(page);
  expect(errors).toEqual([]);
});

test('sản phẩm: thêm sách có ảnh, sửa giá và thêm ảnh', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  await page.goto('/catalog/products');
  await expect(page.getByRole('heading', { name: 'Sản phẩm' })).toBeVisible();
  await expect(page.getByTestId('product-row-SP11020001')).toBeVisible();

  await page.getByRole('button', { name: 'Thêm sản phẩm' }).click();
  const form = page.getByRole('dialog', { name: 'Thêm sản phẩm' });
  await form.getByRole('button', { name: 'Thêm sản phẩm' }).click();
  await expect(form.getByText('Tên sản phẩm không được để trống')).toBeVisible();
  await expect(form.getByText('Tác giả sách không được để trống')).toBeVisible();

  await form.getByLabel('Tên sản phẩm').fill('Sách thêm tay e2e');
  await form.getByLabel('Giá bán').fill('86000');
  await form.getByLabel('VAT (%)').fill('5');
  await form.getByLabel('Tác giả').fill('Tác giả e2e');
  await form.getByLabel('Nhà xuất bản').fill('NXB Trẻ');
  await form.getByLabel('Năm xuất bản').fill('2024');
  await form.getByLabel('Số trang').fill('200');
  await form.getByLabel('Ngôn ngữ').fill('Tiếng Việt');
  await form.getByTestId('gallery-file').setInputFiles({
    name: 'bia.png',
    mimeType: 'image/png',
    buffer: PNG,
  });
  await expect(form.getByTestId('gallery-caption')).toHaveText('Ảnh 1/1 (chưa lưu)');
  // Không phải ảnh: bị từ chối trước khi gửi
  await form.getByTestId('gallery-file').setInputFiles({
    name: 'ghichu.txt',
    mimeType: 'text/plain',
    buffer: Buffer.from('không phải ảnh'),
  });
  await expect(
    form.getByText(/Không thêm được 1 ảnh\. ghichu\.txt: không phải ảnh JPEG/),
  ).toBeVisible();
  await form.getByRole('button', { name: 'Thêm sản phẩm' }).click();

  const added = await toast(page, /Đã thêm sản phẩm SP\d+/);
  const productId = /SP\d+/.exec(added)![0];
  await expect(form).toBeHidden();
  await expect(page.locator('#list-search')).toHaveValue(productId);
  await expect(page.getByTestId(`product-row-${productId}`)).toContainText('Sách thêm tay e2e');
  const detail = drawer(page);
  await expect(detail.getByTestId('detail-name')).toHaveText('Sách thêm tay e2e');
  await expect(detail.getByTestId('gallery-caption')).toHaveText('Ảnh 1/1');
  await expect(detail.locator('img')).toHaveCount(1);
  // Ảnh đã lưu là <img src="/api/products/…"> (cookie phiên tự đi kèm, không tải bằng HttpClient):
  // trình duyệt phải tải và giải mã được, ở khung chi tiết lẫn ô ảnh nhỏ của danh sách
  await expect(detail.locator('img')).toHaveAttribute(
    'src',
    new RegExp(`^/api/products/${productId}/images/[0-9a-f-]{36}$`),
  );
  await expectImageLoaded(detail.locator('img'));
  await expectImageLoaded(page.getByTestId(`product-row-${productId}`).locator('img'));
  await expect(detail).toContainText('Hết hàng ở cửa hàng');

  // Sửa: loại bị khoá, đổi giá, thêm ảnh thứ hai
  await detail.getByRole('button', { name: 'Sửa' }).click();
  const edit = page.getByRole('dialog', { name: `Sửa sản phẩm ${productId}` });
  await expect(edit.getByText('Không thể đổi loại của sản phẩm đã có.')).toBeVisible();
  await expect(edit.getByLabel('Giá bán')).toHaveValue('86000');
  await edit.getByLabel('Giá bán').fill('99000');
  await edit.getByTestId('gallery-file').setInputFiles({
    name: 'sau.png',
    mimeType: 'image/png',
    buffer: PNG,
  });
  await expect(edit.getByTestId('gallery-caption')).toHaveText('Ảnh 2/2 (chưa lưu)');
  await edit.getByRole('button', { name: 'Đặt làm ảnh chính' }).click();
  await expect(edit.getByTestId('gallery-caption')).toHaveText('Ảnh 1/2 (chưa lưu)');
  await edit.getByRole('button', { name: 'Lưu thay đổi' }).click();
  await toast(page, `Đã cập nhật sản phẩm ${productId}`);
  await expect(detail.getByTestId('detail-price')).toContainText('99.000');
  await expect(detail.getByTestId('gallery-caption')).toHaveText('Ảnh 1/2');
  await expect(page.getByTestId(`product-row-${productId}`)).toContainText('99.000');
  await closeAndLogout(page);
  expect(errors).toEqual([]);
});

test('nhập sản phẩm từ Excel: xem trước có dòng lỗi rồi ghi', async ({ page, request }) => {
  const errors = collectConsoleErrors(page);
  const file = await request.get(`${CONTROL}/import-file`);
  expect(file.status()).toBe(200);
  const buffer = await file.body();

  await login(page, MANAGER);
  await page.goto('/catalog/products');
  await page.getByRole('button', { name: 'Nhập từ Excel' }).click();
  const wizard = page.getByRole('dialog', { name: 'Nhập sản phẩm từ Excel' });
  await expect(wizard.getByRole('heading', { name: 'Tải tệp mẫu' })).toBeVisible();

  // File không phải .xlsx: báo ngay, không gửi
  await wizard.getByTestId('import-file-input').setInputFiles({
    name: 'sai.csv',
    mimeType: 'text/csv',
    buffer: Buffer.from('a,b'),
  });
  await expect(wizard.getByTestId('import-file-message')).toHaveText(
    'Tệp sai.csv không phải tệp Excel .xlsx. Hãy dùng tệp mẫu.',
  );

  await wizard.getByTestId('import-file-input').setInputFiles({
    name: 'nhap-e2e.xlsx',
    mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    buffer,
  });
  await expect(wizard.getByTestId('import-status')).toHaveText('Chờ nhập');
  await expect(wizard.getByTestId('import-summary')).toContainText(
    /^3 dòng có dữ liệu: 2 hợp lệ \(\d+ có cảnh báo\), 1 lỗi, 0 bỏ qua vì đã có sản phẩm$/,
  );
  await expect(wizard.getByRole('tab', { name: 'Sách (2)' })).toBeVisible();
  await expect(wizard.getByRole('tab', { name: 'Văn phòng phẩm (1)' })).toBeVisible();

  // Lọc dòng lỗi, xem thông báo theo cột
  await wizard.getByTestId('import-filter-ERRORS').click();
  await expect(wizard.getByRole('tab', { name: 'Sách (1)' })).toBeVisible();
  const broken = wizard.getByRole('row').filter({ hasText: 'Sách lỗi e2e' });
  await expect(broken).toContainText('Lỗi');
  await broken.click();
  const side = wizard.getByTestId('import-row-detail');
  await expect(side).toContainText(/Lỗi - Tác giả: /);
  await expect(side).toContainText(/Lỗi - Năm xuất bản: /);

  // Dòng hợp lệ có ảnh
  await wizard.getByTestId('import-filter-VALID').click();
  const valid = wizard.getByRole('row').filter({ hasText: 'Sách nhập e2e' });
  await valid.click();
  await expect(side.getByRole('heading', { name: 'Ảnh', exact: true })).toBeVisible();
  await expect(side.locator('img')).toHaveCount(1);

  // Ghi: hỏi xác nhận như máy quầy
  await wizard.getByRole('button', { name: 'Nhập 2 dòng hợp lệ' }).click();
  const confirm = page.getByRole('alertdialog', { name: 'Nhập sản phẩm' });
  await expect(confirm).toContainText('Thêm 2 sản phẩm mới từ tệp nhap-e2e.xlsx?');
  await confirm.getByRole('button', { name: 'Nhập 2 sản phẩm' }).click();
  await expect(wizard.getByTestId('import-status')).toHaveText('Đã nhập');
  await expect(wizard.getByTestId('import-result')).toContainText('Đã thêm 2 sản phẩm.');
  await expect(wizard.getByRole('button', { name: 'Tải tệp lỗi' })).toBeVisible();
  await wizard.getByRole('button', { name: 'Xong' }).click();
  await expect(wizard).toBeHidden();

  // Sản phẩm mới có trong danh sách
  await page.locator('#list-search').fill('nhập e2e');
  await page.locator('#list-search').press('Enter');
  await expect(page.getByRole('row').filter({ hasText: 'Sách nhập e2e' })).toHaveCount(1);
  await expect(page.getByRole('row').filter({ hasText: 'Bút nhập e2e' })).toHaveCount(1);
  await expect(page.getByRole('row').filter({ hasText: 'Sách lỗi e2e' })).toHaveCount(0);
  await closeAndLogout(page);
  expect(errors).toEqual([]);
});

test('in tem mã vạch: PDF máy chủ tạo thật', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  const printed: string[] = [];
  await page.addInitScript(() => {
    window.print = () => undefined;
  });
  await page.route(/\/api\/products\/[^/]+\/barcode-labels$/, async (route) => {
    const response = await route.fetch();
    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toContain('application/pdf');
    expect((await response.body()).subarray(0, 4).toString()).toBe('%PDF');
    printed.push(new URL(route.request().url()).pathname);
    await route.fulfill({ status: 200, contentType: 'text/plain', body: 'PDF' });
  });
  await login(page, STAFF);
  await page.goto('/catalog/products');
  await page.getByTestId('product-row-SP21010001').click();
  await expect(drawer(page).getByTestId('detail-name')).toBeVisible();
  await expect(drawer(page)).toContainText('Chi tiết văn phòng phẩm');
  await drawer(page).getByRole('button', { name: 'In tem mã vạch' }).click();
  await expect.poll(() => printed).toEqual(['/api/products/SP21010001/barcode-labels']);
  await closeAndLogout(page);
  expect(errors).toEqual([]);
});

test('khách hàng: thêm, sửa; khách vãng lai không sửa được', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, STAFF);
  await page.goto('/sales/customers');
  await expect(page.getByRole('heading', { name: 'Khách hàng' })).toBeVisible();
  await page.getByTestId('customer-row-KH000000000').click();
  await expect(drawer(page)).toContainText('Khách lẻ');
  await expect(drawer(page).getByRole('button', { name: 'Sửa' })).toBeDisabled();
  await page.keyboard.press('Escape');

  await page.getByRole('button', { name: 'Thêm khách hàng' }).click();
  const form = page.getByRole('dialog', { name: 'Thêm khách hàng' });
  await form.getByLabel('Họ và tên').fill('Khách e2e');
  await form.getByLabel('Số điện thoại').fill('0123456789');
  await choose(page, form, 'Giới tính', 'Nữ');
  await form.getByLabel('Ngày sinh').fill('05/03/1995');
  await form.getByLabel('Địa chỉ').fill('Hà Nội');
  await form.getByRole('button', { name: 'Thêm khách hàng' }).click();
  await expect(
    form.getByText('Số điện thoại gồm 10 chữ số, bắt đầu bằng 02, 03, 05, 07, 08 hoặc 09'),
  ).toBeVisible();
  await form.getByLabel('Số điện thoại').fill('0987000111');
  await form.getByRole('button', { name: 'Thêm khách hàng' }).click();
  const added = await toast(page, /Đã thêm khách hàng KH\d+/);
  const customerId = /KH\d+/.exec(added)![0];
  await expect(page.getByTestId(`customer-row-${customerId}`)).toContainText('0987000111');
  await expect(drawer(page)).toContainText('Còn 1.000 điểm để lên hạng Bạc');
  await expect(drawer(page)).toContainText(/05\/03\/1995 · \d+ tuổi/);

  await drawer(page).getByRole('button', { name: 'Sửa' }).click();
  const edit = page.getByRole('dialog', { name: `Sửa khách hàng ${customerId}` });
  await edit.getByLabel('Địa chỉ').fill('Đà Nẵng');
  await edit.getByRole('button', { name: 'Lưu thay đổi' }).click();
  await toast(page, `Đã cập nhật thông tin khách hàng ${customerId}`);
  await expect(drawer(page)).toContainText('Đà Nẵng');
  await closeAndLogout(page);
  expect(errors).toEqual([]);
});

test('quyền chỉ xem: kế toán xem, in tem được nhưng không thêm, sửa, nhập', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, ACCOUNTANT);
  await page.goto('/catalog/products');
  await expect(page.getByRole('heading', { name: 'Sản phẩm' })).toBeVisible();
  await expect(page.getByTestId('product-row-SP11020001')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Xuất Excel' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Thêm sản phẩm' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Nhập từ Excel' })).toHaveCount(0);
  await page.getByTestId('product-row-SP11020001').click();
  await expect(drawer(page).getByRole('button', { name: 'In tem mã vạch' })).toBeVisible();
  await expect(drawer(page).getByRole('button', { name: 'Sửa' })).toHaveCount(0);
  await page.keyboard.press('Escape');

  await page.goto('/catalog/brands');
  await expect(page.getByTestId('brand-row-TH0001')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Thêm thương hiệu' })).toHaveCount(0);
  await page.goto('/catalog/suppliers');
  await expect(page.getByTestId('supplier-row-NCC0001')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Thêm nhà cung cấp' })).toHaveCount(0);
  await page.goto('/sales/customers');
  await expect(page.getByTestId('customer-row-KH199200001')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Thêm khách hàng' })).toHaveCount(0);
  await closeAndLogout(page);
  expect(errors).toEqual([]);
});
