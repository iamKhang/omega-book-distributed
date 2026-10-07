import { Page, expect, test } from '@playwright/test';

import {
  ACCOUNTANT,
  ADMIN,
  MANAGER,
  PASSWORD,
  choose,
  collectConsoleErrors,
  confirmButton,
  login,
  logout,
  searchList,
  toast,
} from './support';

const CONTROL = `http://127.0.0.1:${process.env['OMEGA_E2E_CONTROL_PORT'] ?? '8091'}`;

/**
 * Quản trị hệ thống trên web (W8) với máy chủ thật: thêm cửa hàng rồi thấy ở ô chọn cửa hàng của
 * màn hình khác, ngừng hoạt động (bị chặn khi còn ca mở, được khi không còn), cho hoạt động lại;
 * cài đặt hệ thống đổi rồi trả về mặc định; thông tin doanh nghiệp đổi rồi kiểm trên PDF máy chủ
 * in (đọc chữ của PDF qua cổng điều khiển e2e), trả lại như cũ; phiên bản máy quầy: tải gói đã ký,
 * phát hành, máy đang đăng nhập theo ứng dụng (có "Không rõ (bản cũ)"), đặt rồi bỏ phiên bản tối
 * thiểu, thu hồi; quản lý cửa hàng không mở được các màn hình này. Chạy sau mọi spec khác (tên
 * file), mọi cài đặt đổi đều trả lại; cửa hàng thêm mới để ở trạng thái ngừng hoạt động.
 */

test.describe.configure({ mode: 'serial' });

/** Chờ thông báo nổi tự tắt (trước khi đăng xuất, để không che menu). */
async function toastsGone(page: Page): Promise<void> {
  await page.mouse.move(5, 400);
  await expect(page.locator('.p-toast-message')).toHaveCount(0, { timeout: 15_000 });
}

/** Đóng ngăn chi tiết bằng Esc, sau khi hộp thoại hỏi lại đã đóng hẳn (Esc không rơi vào nó). */
async function closeDrawer(page: Page): Promise<void> {
  await expect(page.locator('.p-confirmdialog')).toHaveCount(0);
  await page.keyboard.press('Escape');
  await expect(page.locator('.p-drawer')).toHaveCount(0);
}

const STORE_NAME = 'OmegaBook E2E Quận 9';

test('cửa hàng: thêm, thấy ở màn hình khác, ngừng hoạt động theo quy tắc, cho hoạt động lại', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  await login(page, ADMIN);
  await page
    .getByRole('navigation')
    .getByRole('link', { name: /^Cửa hàng/ })
    .click();
  await expect(page).toHaveURL(/\/admin\/stores$/);
  await expect(page.getByRole('heading', { name: 'Cửa hàng', exact: true })).toBeVisible();
  await expect(page.getByTestId('store-row-ST001')).toContainText('OmegaBook Nguyễn Văn Bảo');
  await expect(page.getByTestId('store-status-ST002')).toHaveText('Đang hoạt động');

  // Thêm: kiểm trên máy như StoreForm, mã để trống thì máy chủ tự cấp
  await page.getByTestId('store-add').click();
  const form = page.getByRole('dialog', { name: 'Thêm cửa hàng' });
  await form.getByTestId('store-save').click();
  await expect(form).toContainText('Tên cửa hàng không được để trống');
  await expect(form).toContainText('Địa chỉ không được để trống');
  await form.getByLabel('Tên cửa hàng').fill(STORE_NAME);
  await form.getByLabel('Địa chỉ').fill('1 Lê Văn Việt, Thủ Đức');
  await form.getByLabel('Số điện thoại').fill('123');
  await form.getByTestId('store-save').click();
  await expect(form).toContainText('Số điện thoại gồm 10 hoặc 11 chữ số, bắt đầu bằng 0');
  await form.getByLabel('Số điện thoại').fill('02838123456');
  await form.getByTestId('store-save').click();
  const added = page.locator('.p-toast').getByText(/Đã thêm cửa hàng /);
  await expect(added).toBeVisible();
  const storeId = /\((ST\w+)\) với quầy \1-Q1$/.exec(
    ((await added.textContent()) ?? '').trim(),
  )![1];
  const detail = page.getByTestId('store-detail');
  await expect(detail.getByTestId('store-detail-name')).toHaveText(STORE_NAME);
  await expect(detail.getByTestId('store-registers')).toHaveText('1/1');
  await expect(detail.getByTestId('store-detail-phone')).toHaveText('02838123456');
  await expect(detail.getByTestId('store-history')).toContainText('Thêm cửa hàng');
  await closeDrawer(page);

  // Cửa hàng mới có ở ô chọn cửa hàng của Quầy thu ngân, kèm quầy đầu tiên
  await page.goto('/cash/registers');
  await expect(page.getByRole('heading', { level: 1, name: 'Quầy thu ngân' })).toBeVisible();
  await choose(page, 'Cửa hàng', STORE_NAME);
  await expect(page.getByTestId(`register-row-${storeId}-Q1`)).toContainText('Quầy 1');

  // ST001 còn ca CATEST0001 mở: chưa ngừng được, nói rõ việc còn dở
  await page.goto('/admin/stores');
  await page.getByTestId('store-row-ST001').click();
  await page.getByTestId('store-deactivate').click();
  const blocked = page.getByRole('alertdialog', {
    name: 'Chưa ngừng hoạt động được OmegaBook Nguyễn Văn Bảo',
  });
  await expect(blocked).toContainText('Hãy xử lí xong các việc sau rồi thử lại:');
  await expect(blocked).toContainText('Ca thu ngân chưa kết');
  await expect(blocked).toContainText('CATEST0001');
  await expect(blocked.getByRole('button', { name: 'Quay lại' })).toHaveCount(0);
  await confirmButton(page, 'Đóng').click();
  await expect(page.getByTestId('store-detail-status')).toHaveText('Đang hoạt động');
  await closeDrawer(page);

  // Cửa hàng mới: không còn việc dở → hỏi lại kèm ảnh hưởng, rồi ngừng
  await searchList(page, storeId);
  await page.getByTestId('store-row-' + storeId).click();
  await page.getByTestId('store-deactivate').click();
  const ask = page.getByRole('alertdialog', { name: `Ngừng hoạt động ${STORE_NAME}?` });
  await expect(ask).toContainText('1 quầy thu ngân không mở ca được nữa.');
  await expect(ask).toContainText('Cho hoạt động lại được bất cứ lúc nào; dữ liệu cũ không mất.');
  await confirmButton(page, 'Ngừng hoạt động').click();
  await toast(page, `Đã ngừng hoạt động ${STORE_NAME}`);
  await expect(page.getByTestId('store-detail-status')).toHaveText('Ngừng hoạt động');
  await expect(page.getByTestId('store-inactive')).toContainText('Ngừng hoạt động từ');
  await expect(page.getByTestId('store-status-' + storeId)).toHaveText('Ngừng hoạt động');

  // Cho hoạt động lại
  await page.getByTestId('store-reactivate').click();
  await confirmButton(page, 'Cho hoạt động lại').click();
  await toast(page, `Đã cho ${STORE_NAME} hoạt động lại`);
  await expect(page.getByTestId('store-detail-status')).toHaveText('Đang hoạt động');
  await expect(page.getByTestId('store-history')).toContainText('Hoạt động lại');
  await expect(page.getByTestId('store-history')).toContainText('Ngừng hoạt động');

  // Sửa: mã không đổi được, điện thoại bỏ trống được
  await page.getByTestId('store-edit').click();
  const edit = page.getByRole('dialog', { name: 'Sửa cửa hàng ' + storeId });
  await expect(edit.getByLabel('Mã cửa hàng')).toHaveCount(0);
  await edit.getByLabel('Số điện thoại').fill('');
  await edit.getByTestId('store-save').click();
  await toast(page, `Đã cập nhật cửa hàng ${storeId}`);
  await expect(page.getByTestId('store-detail-phone')).toHaveText('—');

  // Trả lại: cửa hàng thử để ở trạng thái ngừng hoạt động (không ảnh hưởng lần chạy khác)
  await page.getByTestId('store-deactivate').click();
  await confirmButton(page, 'Ngừng hoạt động').click();
  await expect(page.getByTestId('store-detail-status')).toHaveText('Ngừng hoạt động');
  await closeDrawer(page);
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('cài đặt hệ thống: đổi một tham số, xem lịch sử, trả về mặc định', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, ADMIN);
  await page.goto('/admin/settings');
  await expect(page.getByRole('heading', { name: 'Cài đặt hệ thống' })).toBeVisible();
  const input = page.locator('#setting-voucher-failed-window-minutes');
  await expect(input).toBeVisible();
  const original = await input.inputValue();
  await expect(page.getByTestId('settings-changes')).toHaveText('Không có thay đổi chưa lưu');

  // Ngoài giới hạn: báo dưới ô, không gửi
  await input.fill('5000');
  await page.getByTestId('settings-save').click();
  await expect(page.getByTestId('setting-voucher-failed-window-minutes-error')).toHaveText(
    'Khoảng thời gian đếm lần nhập sai phải từ 1 đến 1440 phút',
  );

  const changed = original === '25' ? '26' : '25';
  await input.fill(changed);
  await expect(page.getByTestId('settings-changes')).toHaveText('1 thay đổi chưa lưu');
  await page.getByTestId('settings-save').click();
  const ask = page.getByRole('alertdialog', { name: 'Lưu 1 thay đổi?' });
  await expect(ask).toContainText(
    `• Khoảng thời gian đếm lần nhập sai: ${original} → ${changed} phút`,
  );
  await expect(ask).toContainText('Áp dụng ngay cho mọi cửa hàng');
  await confirmButton(page, 'Lưu cài đặt').click();
  await toast(page, 'Đã lưu 1 thay đổi cài đặt hệ thống');
  await expect(page.getByTestId('setting-voucher-failed-window-minutes-modified')).toContainText(
    'bởi Đỗ Chủ Chuỗi',
  );

  // Lịch sử thay đổi
  await page.getByTestId('tab-history').click();
  const history = page.getByTestId('settings-history');
  await expect(history).toContainText('Khoảng thời gian đếm lần nhập sai');
  await expect(history).toContainText(`${changed} phút`);

  // Trả về mặc định
  await page.getByTestId('tab-settings').click();
  await page.getByTestId('setting-voucher-failed-window-minutes-default').click();
  await expect(input).toHaveValue(original);
  await page.getByTestId('settings-save').click();
  await confirmButton(page, 'Lưu cài đặt').click();
  await toast(page, 'Đã lưu 1 thay đổi cài đặt hệ thống');
  await expect(page.getByTestId('setting-voucher-failed-window-minutes-default')).toHaveCount(0);
  await expect(page.getByTestId('settings-changes')).toHaveText('Không có thay đổi chưa lưu');
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('thông tin doanh nghiệp: đổi tên, xem trước, PDF máy chủ in dùng tên mới, trả lại', async ({
  page,
  request,
}) => {
  const errors = collectConsoleErrors(page);
  const texts: string[] = [];
  await page.addInitScript(() => {
    window.print = () => undefined;
  });
  await page.route(/\/api\/cash-sessions\/[^/]+\/pdf$/, async (route) => {
    const response = await route.fetch();
    expect(response.headers()['content-type']).toContain('application/pdf');
    const text = await request.post(`${CONTROL}/pdf-text`, { data: await response.body() });
    texts.push(await text.text());
    await route.fulfill({ status: 200, contentType: 'text/plain', body: 'PDF' });
  });

  await login(page, ADMIN);
  await page.goto('/admin/company');
  await expect(page.getByRole('heading', { name: 'Thông tin doanh nghiệp' })).toBeVisible();
  const name = page.getByLabel('Tên doanh nghiệp');
  const hotline = page.getByLabel('Hotline');
  await expect(page.getByTestId('company-status')).toHaveText('Đã lưu');
  const originalName = await name.inputValue();
  const originalHotline = await hotline.inputValue();

  await hotline.fill('abc');
  await page.getByTestId('company-save').click();
  await expect(page.getByTestId('company-hotline-error')).toBeVisible();

  await name.fill('Omega Book E2E');
  await hotline.fill('1800 9999');
  await expect(page.getByTestId('company-status')).toHaveText('Có thay đổi chưa lưu');
  await expect(page.getByTestId('preview-heading')).toHaveText('OMEGA BOOK E2E');
  await expect(page.getByTestId('preview-hotline')).toHaveText(
    'Tổng đài góp ý/khiếu nại: 1800 9999',
  );
  await page.getByTestId('company-save').click();
  await toast(page, 'Đã lưu thông tin doanh nghiệp; phiếu in từ bây giờ dùng thông tin mới');
  await expect(page.getByTestId('company-status')).toHaveText('Đã lưu');

  // Phiếu ca do máy chủ in: đầu phiếu theo tên mới (phiếu ca không in hotline)
  await page.goto('/cash/sessions');
  await page.getByTestId('cash-row-CATEST0001').click();
  await page.getByTestId('cash-print').click();
  await expect.poll(() => texts.length).toBe(1);
  expect(texts[0]).toContain('OMEGA BOOK E2E');
  expect(texts[0]).toContain('PHIẾU KẾT CA THU NGÂN');
  await closeDrawer(page);

  // Trả lại như cũ
  await page.goto('/admin/company');
  await expect(page.getByTestId('company-status')).toHaveText('Đã lưu');
  await name.fill(originalName);
  await hotline.fill(originalHotline);
  await page.getByTestId('company-save').click();
  await toast(page, 'Đã lưu thông tin doanh nghiệp; phiếu in từ bây giờ dùng thông tin mới');
  await expect(name).toHaveValue(originalName);
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('phiên bản máy quầy: tải gói, phát hành, máy đang đăng nhập, phiên bản tối thiểu, thu hồi', async ({
  page,
  request,
}) => {
  const errors = collectConsoleErrors(page);
  // Một máy cũ đăng nhập không gửi tên ứng dụng: hiện "Không rõ (bản cũ)"
  const old = await request.post('/api/auth/login', {
    data: { employeeId: ACCOUNTANT, password: PASSWORD, force: true },
  });
  expect(old.ok()).toBe(true);
  const token = ((await old.json()) as { accessToken: string }).accessToken;

  await login(page, ADMIN);
  await page
    .getByRole('navigation')
    .getByRole('link', { name: /Phiên bản máy quầy/ })
    .click();
  await expect(page.getByRole('heading', { name: 'Phiên bản máy quầy' })).toBeVisible();
  await expect(page.getByTestId('release-key')).toContainText('Khoá công khai của máy chủ:');

  // Tải gói đã ký lên: máy chủ kiểm bản kê, SHA-256, chữ ký
  const bundle = await request.get(`${CONTROL}/release-bundle?version=2.0.0&platform=win`);
  expect(bundle.ok()).toBe(true);
  await page.getByTestId('release-file').setInputFiles({
    name: 'omega-book-2.0.0-win.zip',
    mimeType: 'application/zip',
    buffer: await bundle.body(),
  });
  await toast(page, /Đã tải lên 2\.0\.0 \(Windows\): chữ ký đúng\./);
  await expect(page.getByTestId('release-title')).toHaveText('2.0.0 · Windows');
  await expect(page.getByTestId('release-status')).toHaveText('Bản nháp');
  await expect(page.getByTestId('release-check')).toContainText('SHA-256 của cả 2 file khớp');
  await expect(page.getByTestId('release-notes')).toHaveText('Bản thử e2e');
  await expect(page.getByTestId('release-files')).toContainText('lib/omega-book-common.jar');

  await page.getByTestId('release-publish').click();
  await expect(page.getByRole('alertdialog', { name: 'Phát hành 2.0.0?' })).toContainText(
    'Máy quầy Windows sẽ thấy phiên bản 2.0.0',
  );
  await confirmButton(page, 'Phát hành').click();
  await toast(page, 'Đã phát hành 2.0.0 cho Windows');
  await expect(page.getByTestId('release-status')).toHaveText('Đã phát hành');
  await expect(page.getByTestId('release-delete')).toHaveCount(0);

  // Nền tảng và máy đang đăng nhập
  await page.getByTestId('tab-platforms').click();
  await expect(page.getByTestId('platform-latest-win')).toHaveText('2.0.0');
  await expect(page.getByTestId('platform-minimum-win')).toHaveText('Không giới hạn');
  const usage = page.getByTestId('usage-table');
  await expect(usage).toContainText('Web (trình duyệt)');
  await expect(usage).toContainText('Không rõ (bản cũ)');

  // Phiên bản tối thiểu: không được cao hơn bản mới nhất; đặt rồi bỏ
  await page.getByTestId('platform-row-win').click();
  await page.getByTestId('release-set-minimum').click();
  const dialog = page.getByRole('dialog', { name: 'Phiên bản tối thiểu · Windows' });
  await dialog.getByLabel('Phiên bản tối thiểu').fill('3.0');
  await dialog.getByTestId('minimum-save').click();
  await expect(dialog.getByTestId('minimum-error')).toHaveText(
    'Không được cao hơn bản mới nhất đã phát hành (2.0.0)',
  );
  await dialog.getByLabel('Phiên bản tối thiểu').fill('2.0.0');
  await dialog.getByTestId('minimum-save').click();
  await toast(page, 'Máy quầy Windows cần tối thiểu 2.0.0');
  await expect(page.getByTestId('platform-minimum-win')).toHaveText('2.0.0');

  await page.getByTestId('release-set-minimum').click();
  await expect(dialog.getByLabel('Phiên bản tối thiểu')).toHaveValue('2.0.0');
  await dialog.getByLabel('Phiên bản tối thiểu').fill('');
  await dialog.getByTestId('minimum-save').click();
  await toast(page, 'Đã bỏ giới hạn phiên bản cho Windows');
  await expect(page.getByTestId('platform-minimum-win')).toHaveText('Không giới hạn');

  // Thu hồi (trả lại: không còn bản nào phát hành)
  await page.getByTestId('tab-releases').click();
  await page.getByTestId('release-row-2.0.0-win').click();
  await expect(page.getByTestId('release-status')).toHaveText('Đã phát hành');
  await page.getByTestId('release-withdraw').click();
  await page.locator('#reason-text').fill('Thử e2e xong');
  await page.getByTestId('reason-ok').click();
  await toast(page, 'Đã thu hồi 2.0.0');
  await expect(page.getByTestId('release-status')).toHaveText('Đã thu hồi');
  await expect(page.getByTestId('release-withdrawn')).toContainText('Thử e2e xong');

  // Nhật ký
  await page.getByTestId('tab-history').click();
  const history = page.getByTestId('release-history');
  await expect(history).toContainText('Tải lên');
  await expect(history).toContainText('Phát hành');
  await expect(history).toContainText('Thu hồi');

  const out = await request.post('/api/auth/logout', {
    headers: { Authorization: `Bearer ${token}` },
  });
  expect(out.ok()).toBe(true);
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('quản lý cửa hàng không mở được màn hình quản trị hệ thống', async ({ page }) => {
  await login(page, MANAGER);
  const nav = page.getByRole('navigation');
  await expect(nav.getByRole('link', { name: /Máy quầy web/ })).toBeVisible();
  for (const name of [/^Cửa hàng/, /Cài đặt hệ thống/, /Thông tin doanh nghiệp/, /Phiên bản/]) {
    await expect(nav.getByRole('link', { name })).toHaveCount(0);
  }
  for (const url of ['/admin/stores', '/admin/company', '/admin/releases']) {
    await page.goto(url);
    await expect(page.getByText('Tài khoản của bạn không thể sử dụng chức năng này')).toBeVisible();
    await expect(page.getByTestId('greeting')).toBeVisible();
    await expect(page).toHaveURL(/\/$/);
  }
  // Trang Giao diện thì ai cũng mở được (từ menu người dùng)
  await page.getByTestId('user-menu-button').click();
  await page.getByRole('menuitem', { name: 'Giao diện' }).click();
  await expect(page.getByRole('heading', { name: 'Giao diện' })).toBeVisible();
  const accent = () =>
    page.evaluate(() =>
      getComputedStyle(document.documentElement).getPropertyValue('--ob-accent').trim(),
    );
  const before = await accent();
  await page.getByTestId('preset-WARM').click();
  await toast(page, 'Đã áp mẫu "Ấm". Nhấn Lưu để giữ.');
  await expect(page.getByTestId('appearance-unsaved')).toBeVisible();
  const dark = (await page.locator('html.dark').count()) > 0;
  await expect.poll(accent).toBe(dark ? '#fb923c' : '#c2410c');
  await expect(page.getByTestId('appearance-contrast')).toContainText(
    'Mọi cặp chữ/nền đều đạt chuẩn tương phản WCAG AA.',
  );
  await page.getByTestId('appearance-revert').click();
  await expect(page.getByTestId('appearance-unsaved')).toHaveCount(0);
  await expect.poll(accent).toBe(before);
  await toastsGone(page);
  await logout(page);
});
