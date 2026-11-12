import { Page, expect, test } from '@playwright/test';

import {
  ADMIN,
  MANAGER,
  choose,
  collectConsoleErrors,
  confirmButton,
  login,
  logout,
  searchList,
  toast,
} from './support';

/**
 * Nhân sự trên web (W6) với máy chủ thật: thêm nhân viên (mật khẩu tạm), phân vai trò tại cửa
 * hàng, menu theo quyền, cho thôi việc (đăng nhập bị từ chối), đặt lại mật khẩu, sửa quyền của vai
 * trò, đăng xuất từ xa. Chỉ đụng nhân viên, vai trò do test tạo (không khoá, không đổi quyền tài
 * khoản mẫu các spec khác dùng). Chỉ kiểm chữ, vai trò trên DOM.
 */
test.describe.configure({ mode: 'serial' });

const NAME = 'Trần Thị Kiểm Thử';
const ROLE = 'Thủ kho e2e';
const STORE = 'OmegaBook Nguyễn Văn Bảo';
let employeeId = '';
let password = '';

async function toastsGone(page: Page): Promise<void> {
  // Chuột đứng trên thông báo thì PrimeNG giữ thông báo lại: đưa chuột ra chỗ khác
  await page.mouse.move(5, 400);
  await expect(page.locator('.p-toast-message')).toHaveCount(0, { timeout: 15_000 });
}

/** Đóng ngăn chi tiết (nút đóng ở đầu ngăn). */
async function closeDrawer(page: Page): Promise<void> {
  const drawer = page.locator('.p-drawer');
  if (await drawer.isVisible()) {
    await drawer.locator('.p-drawer-header button').last().click();
    await expect(drawer).toBeHidden();
  }
}

/** Đăng nhập mong bị từ chối: trả câu báo lỗi. */
async function loginRefused(page: Page, id: string, secret: string): Promise<string> {
  await page.goto('/login');
  await page.getByLabel('Mã nhân viên').fill(id);
  await page.getByLabel('Mật khẩu').fill(secret);
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
  const error = page.getByTestId('login-error');
  await expect(error).toBeVisible();
  return (await error.textContent()) ?? '';
}

/** Mở nhân viên (mọi trạng thái) trong màn hình Quản lí nhân viên. */
async function openEmployee(page: Page, id: string): Promise<void> {
  await page.goto('/staff/employees');
  await expect(page.getByRole('heading', { name: 'Nhân viên', level: 1 })).toBeVisible();
  await choose(page, 'Trạng thái', 'Tất cả');
  await searchList(page, id);
  await expect(page.locator('tr.ob-list-row')).toHaveCount(1);
  await page.getByTestId('employee-row-' + id).click();
  await expect(page.getByTestId('employee-detail')).toContainText(id);
}

/** Thêm một phân công trong hộp thoại Phân quyền rồi lưu. */
async function assign(page: Page, role: string): Promise<void> {
  await page.getByTestId('employee-access').locator('button').click();
  const dialog = page.getByTestId('access-dialog');
  await expect(dialog).toBeVisible();
  await choose(page, /^Vai trò$/, role);
  await choose(page, 'Phạm vi vai trò', STORE);
  await page.getByTestId('add-role-button').click();
  await expect(page.getByTestId('access-preview')).toBeVisible();
  await page.getByTestId('access-save').locator('button').click();
  await toast(page, `Đã lưu phân quyền của ${NAME}`);
  await expect(page.getByTestId('access-preview')).toHaveCount(0);
  await page.getByTestId('access-close').click();
  await expect(dialog).toHaveCount(0);
}

test('thêm nhân viên, phân vai trò tại cửa hàng: nhân viên chỉ thấy menu được phép', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  const tail = String(Date.now()).slice(-8);
  await login(page, MANAGER);
  await page
    .getByRole('navigation')
    .getByRole('link', { name: /Quản lí nhân viên/ })
    .click();
  await expect(page.getByRole('heading', { name: 'Nhân viên', level: 1 })).toBeVisible();

  // Kiểm ô như máy quầy trước khi gửi
  await page.getByTestId('employee-create').locator('button').click();
  const form = page.getByRole('dialog', { name: 'Thêm nhân viên' });
  await form.getByTestId('employee-save').click();
  await expect(form).toContainText('Họ tên không được để trống');
  await expect(form).toContainText('Vui lòng chọn giới tính');

  await form.getByLabel('Họ tên').fill(NAME);
  await form.getByLabel('Chức danh').fill('Nhân viên thử việc');
  await form.getByText('Nữ', { exact: true }).click();
  await form.getByLabel('Ngày sinh').fill('15/03/2001');
  await form.getByLabel('Số điện thoại').fill('09' + tail);
  await form.getByLabel('Số CCCD').fill('0790' + tail);
  // Cửa hàng trưởng chỉ có một cửa hàng quản lí được: chọn sẵn
  await expect(form.getByRole('combobox', { name: 'Cửa hàng gốc' })).toContainText(STORE);
  await form.getByLabel('Địa chỉ').fill('12 Nguyễn Văn Bảo, Gò Vấp');
  await form.getByTestId('employee-save').click();

  // Mật khẩu tạm chỉ hiện một lần
  const shown = page.getByTestId('password-dialog');
  await expect(shown).toContainText('Nhân viên chưa có vai trò nào');
  password = await page.getByTestId('temp-password').inputValue();
  expect(password.length).toBeGreaterThanOrEqual(8);
  employeeId = /\((NV\d+)\)/.exec((await shown.textContent()) ?? '')![1];
  await toast(page, `Đã thêm nhân viên ${NAME} (${employeeId})`);
  await page.getByTestId('password-done').click();
  await expect(page.getByTestId('temp-password')).toHaveCount(0);
  await expect(page.locator(`input[value="${password}"]`)).toHaveCount(0);

  // Ngăn chi tiết mở sẵn; phân vai trò Nhân viên bán hàng tại cửa hàng
  const detail = page.getByTestId('employee-detail');
  await expect(detail.getByTestId('employee-status')).toHaveText('Đang làm việc');
  await assign(page, 'Nhân viên bán hàng');
  await expect(page.getByTestId('employee-roles-' + employeeId)).toContainText(
    'Nhân viên bán hàng',
  );
  await page.getByTestId('employee-tab-access').click();
  await expect(detail.getByTestId('employee-assignments')).toContainText('Nhân viên bán hàng');
  await expect(detail.getByTestId('eff-SALE_CREATE-ST001')).toBeVisible();
  await closeDrawer(page);
  await toastsGone(page);
  await logout(page);

  // Nhân viên mới đăng nhập bằng mật khẩu tạm: chỉ có màn hình bán hàng
  await login(page, employeeId, password);
  const nav = page.getByRole('navigation');
  await expect(nav.getByRole('link', { name: /Bán hàng/ }).first()).toBeVisible();
  await expect(nav.getByRole('link', { name: /Quản lí nhân viên/ })).toHaveCount(0);
  await expect(nav.getByRole('link', { name: /Ca thu ngân/ })).toHaveCount(0);
  await expect(nav.getByRole('link', { name: /Đối soát thanh toán/ })).toHaveCount(0);
  await expect(nav.getByRole('link', { name: /Xuất huỷ/ })).toHaveCount(0);
  await page.goto('/staff/employees');
  await expect(page.getByText('Tài khoản của bạn không thể sử dụng chức năng này')).toBeVisible();
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('cho thôi việc: đăng nhập bị từ chối; làm việc lại, đặt lại mật khẩu', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  await openEmployee(page, employeeId);
  await page.getByTestId('employee-terminate').locator('button').click();
  await confirmButton(page, 'Cho thôi việc').click();
  await toast(page, `Đã cho ${NAME} thôi việc`);
  await expect(page.getByTestId('employee-status')).toHaveText('Đã nghỉ việc');
  await closeDrawer(page);
  await toastsGone(page);
  await logout(page);

  expect(await loginRefused(page, employeeId, password)).toContain(
    'Tài khoản đã bị vô hiệu hóa do nhân viên đã thôi việc',
  );

  await login(page, MANAGER);
  await openEmployee(page, employeeId);
  await page.getByTestId('employee-reactivate').locator('button').click();
  await confirmButton(page, 'Cho làm việc lại').click();
  await toast(page, `Đã cho ${NAME} làm việc lại`);
  await expect(page.getByTestId('employee-status')).toHaveText('Đang làm việc');

  await page.getByTestId('employee-reset-password').locator('button').click();
  await expect(page.locator('.p-confirmdialog')).toContainText(
    'phiên đăng nhập đang mở của nhân viên sẽ bị đóng',
  );
  await confirmButton(page, 'Đặt lại mật khẩu').click();
  await expect(page.getByTestId('password-dialog')).toContainText('Đã đặt lại mật khẩu.');
  const fresh = await page.getByTestId('temp-password').inputValue();
  expect(fresh).not.toBe(password);
  await page.getByTestId('password-done').click();
  await closeDrawer(page);
  await toastsGone(page);
  await logout(page);

  // Mật khẩu cũ hết dùng được
  expect(await loginRefused(page, employeeId, password)).not.toBe('');
  password = fresh;
  await login(page, employeeId, password);
  await logout(page);
  // Chỉ có lỗi tải của hai lần đăng nhập bị từ chối (403 đã thôi việc, 401 sai mật khẩu)
  expect(errors.filter((e) => !/status of 40[13]/.test(e))).toEqual([]);
  expect(errors.length).toBe(2);
});

test('sửa quyền của vai trò: nhân viên có vai trò thấy ngay màn hình mới, bỏ quyền thì mất', async ({
  page,
}) => {
  const errors = collectConsoleErrors(page);
  await login(page, ADMIN);
  await page.goto('/staff/roles');
  await expect(page.getByRole('heading', { name: 'Vai trò và quyền', level: 1 })).toBeVisible();
  await expect(page.getByTestId('role-list')).toContainText('Quản trị hệ thống');

  // Thêm vai trò trống, phân cho nhân viên mới tại cửa hàng
  await page.getByTestId('role-add').locator('button').click();
  const dialog = page.getByTestId('role-dialog');
  await dialog.getByLabel('Tên vai trò').fill(ROLE);
  await page.getByTestId('role-save').click();
  await toast(page, `Đã thêm vai trò ${ROLE}`);
  await expect(page.getByTestId('role-title')).toHaveText(ROLE);

  await openEmployee(page, employeeId);
  await assign(page, ROLE);
  await toastsGone(page);

  // Tích quyền xem phiếu xuất huỷ rồi lưu
  await page.goto('/staff/roles');
  await page.getByRole('button', { name: new RegExp(ROLE) }).click();
  await expect(page.getByTestId('role-title')).toHaveText(ROLE);
  await page.getByTestId('permission-search').fill('WRITE_OFF_VIEW');
  await page.getByTestId('perm-WRITE_OFF_VIEW').getByRole('checkbox').check();
  await expect(page.getByTestId('perm-flag-WRITE_OFF_VIEW')).toHaveText('Thêm, chưa lưu');
  await expect(page.getByTestId('roles-status')).toHaveText('Có 1 vai trò thay đổi chưa lưu');
  await page.getByTestId('roles-save').locator('button').click();
  await toast(page, 'Đã lưu quyền của 1 vai trò');
  await expect(page.getByTestId('perm-flag-WRITE_OFF_VIEW')).toHaveCount(0);

  // Nhật ký phân quyền ghi lại
  await page.getByTestId('tab-audit').click();
  await expect(page.locator('[data-testid^="audit-row-"]').first()).toBeVisible();
  await page.keyboard.press('Control+KeyF');
  await page.locator('#list-search').fill(employeeId);
  await page.locator('#list-search').press('Enter');
  await expect(page.locator('[data-testid^="audit-row-"]', { hasText: 'Tạo vai trò' })).toHaveCount(
    0,
  );
  await expect(page.locator('tr', { hasText: 'Đổi phân công, quyền lẻ' }).first()).toBeVisible();
  await toastsGone(page);
  await logout(page);

  await login(page, employeeId, password);
  await expect(page.getByRole('navigation').getByRole('link', { name: /Xuất huỷ/ })).toBeVisible();
  await logout(page);

  // Bỏ quyền: nhân viên không còn thấy màn hình
  await login(page, ADMIN);
  await page.goto('/staff/roles');
  await page.getByRole('button', { name: new RegExp(ROLE) }).click();
  await page.getByTestId('permission-search').fill('WRITE_OFF_VIEW');
  await page.getByTestId('perm-WRITE_OFF_VIEW').getByRole('checkbox').uncheck();
  await page.getByTestId('roles-save').locator('button').click();
  await toast(page, 'Đã lưu quyền của 1 vai trò');
  await toastsGone(page);
  await logout(page);
  await login(page, employeeId, password);
  await expect(page.getByTestId('greeting')).toBeVisible();
  await expect(page.getByRole('navigation').getByRole('link', { name: /Xuất huỷ/ })).toHaveCount(0);
  await logout(page);
  expect(errors).toEqual([]);
});

test('phiên đăng nhập: đăng xuất từ xa phiên của nhân viên khác, không đăng xuất phiên mình', async ({
  page,
  browser,
}) => {
  const errors = collectConsoleErrors(page);
  const other = await browser.newContext();
  const otherPage = await other.newPage();
  await login(otherPage, employeeId, password);

  await login(page, MANAGER);
  await page
    .getByRole('navigation')
    .getByRole('link', { name: /Phiên đăng nhập/ })
    .click();
  await expect(page.getByRole('heading', { name: 'Phiên đăng nhập', level: 1 })).toBeVisible();

  // Phiên của chính mình: không đăng xuất từ xa được
  await searchList(page, MANAGER.toLowerCase());
  const mine = page.locator('tr.ob-list-row', { hasText: 'phiên của bạn' });
  await expect(mine).toHaveCount(1);
  await mine.click();
  await expect(page.getByTestId('session-detail')).toContainText('Đây là phiên bạn đang dùng');
  await expect(page.getByTestId('session-end').locator('button')).toBeDisabled();
  await closeDrawer(page);

  // Phiên đang mở của nhân viên mới
  await searchList(page, employeeId);
  await choose(page, 'Trạng thái', 'Đang đăng nhập');
  const row = page.locator('tr.ob-list-row', { hasText: 'Đang đăng nhập' });
  await expect(row).toHaveCount(1);
  await expect(row).toContainText('Trình duyệt');
  await row.click();
  await page.getByTestId('session-end').locator('button').click();
  await expect(page.locator('.p-confirmdialog')).toContainText(`Đăng xuất phiên của ${NAME}`);
  await confirmButton(page, 'Đăng xuất').click();
  await toast(page, /Đã đăng xuất phiên /);
  await expect(page.getByTestId('session-detail')).toContainText('Quản lý đăng xuất từ xa');
  await expect(page.getByTestId('session-end')).toHaveCount(0);

  // Máy kia: lần gọi tiếp theo bị từ chối, về trang đăng nhập
  await otherPage.reload();
  await expect(otherPage.getByRole('heading', { name: 'Đăng nhập' })).toBeVisible();
  await other.close();
  await closeDrawer(page);
  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('cửa hàng trưởng: vai trò chỉ xem, không tự phân quyền cho mình', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  await page.goto('/staff/roles');
  await expect(page.getByTestId('roles-status')).toHaveText('Chỉ xem');
  await expect(page.getByTestId('role-add')).toHaveCount(0);
  await expect(page.getByTestId('roles-save')).toHaveCount(0);
  await expect(page.getByTestId('tab-audit')).toHaveCount(0);
  await expect(page.getByTestId('perm-CASH_VIEW').getByRole('checkbox')).toBeDisabled();

  await openEmployee(page, MANAGER);
  await expect(page.getByTestId('employee-access').locator('button')).toBeDisabled();
  await expect(page.getByTestId('employee-terminate').locator('button')).toBeDisabled();
  await expect(page.getByTestId('employee-reset-password').locator('button')).toBeDisabled();
  await closeDrawer(page);
  await logout(page);
  expect(errors).toEqual([]);
});
