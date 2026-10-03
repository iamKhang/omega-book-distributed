import { expect, test } from '@playwright/test';

import { ADMIN, MANAGER, STAFF, collectConsoleErrors, login, logout } from './support';

test.describe('Đăng nhập, khung ứng dụng, đăng xuất', () => {
  test('báo lỗi như máy quầy khi bỏ trống, sai mật khẩu', async ({ page }) => {
    const errors = collectConsoleErrors(page);
    await page.goto('/');
    await expect(page).toHaveURL(/\/login/);
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
    await expect(page.getByText('Vui lòng nhập mã nhân viên')).toBeVisible();
    await page.getByLabel('Mã nhân viên').fill(STAFF);
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
    await expect(page.getByText('Vui lòng nhập mật khẩu')).toBeVisible();
    await page.getByLabel('Mật khẩu').fill('sai-mat-khau');
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
    await expect(page.getByTestId('login-error')).toContainText(':');
    expect(errors.filter((e) => !e.includes('401'))).toEqual([]);
  });

  test('quản lý đăng nhập, thấy menu theo quyền, trang đang chuyển, đăng xuất', async ({
    page,
  }) => {
    const errors = collectConsoleErrors(page);
    await login(page, MANAGER);
    await expect(page.getByTestId('greeting')).toContainText('Khang');
    await expect(page.getByTestId('store-chip')).toContainText('OmegaBook Nguyễn Văn Bảo');

    const nav = page.getByRole('navigation');
    await expect(nav.getByRole('link', { name: /Bán hàng/ }).first()).toBeVisible();
    await expect(nav.getByRole('link', { name: /Máy quầy web/ })).toBeVisible();
    // Quyền toàn chuỗi của Quản trị (cửa hàng, cài đặt) không có ở Cửa hàng trưởng
    await expect(nav.getByRole('link', { name: /Cài đặt hệ thống/ })).toHaveCount(0);

    await nav.getByRole('link', { name: /Tồn kho/ }).click();
    await expect(page).toHaveURL(/\/inventory\/stock$/);
    await expect(page.getByRole('heading', { name: 'Tồn kho' })).toBeVisible();
    await expect(page.getByTestId('phase')).toHaveCount(0);

    // Thống kê đã chuyển ở W7: không còn trang "đang chuyển"
    await nav.getByRole('link', { name: /Doanh thu/ }).click();
    await expect(page).toHaveURL(/\/reports\/sales$/);
    await expect(page.getByRole('heading', { name: 'Thống kê doanh thu' })).toBeVisible();
    await expect(page.getByTestId('phase')).toHaveCount(0);

    // Gõ thẳng địa chỉ màn hình không có quyền: về trang chủ, báo như máy quầy
    await page.goto('/admin/settings');
    await expect(page.getByText('Tài khoản của bạn không thể sử dụng chức năng này')).toBeVisible();
    await expect(page.getByTestId('greeting')).toBeVisible();

    // F5 trong cùng tab giữ phiên (token trong sessionStorage)
    await page.reload();
    await expect(page.getByTestId('greeting')).toBeVisible();

    // Bảng phím tắt F1, tìm nhanh Ctrl+K
    await page.keyboard.press('F1');
    await expect(page.getByTestId('shortcut-sheet')).toContainText('Alt+C');
    await page.keyboard.press('Escape');
    await page.keyboard.press('Control+k');
    await page.getByRole('textbox', { name: 'Tìm màn hình' }).fill('ca thu ngan');
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/cash\/sessions$/);

    await logout(page);
    await page.goto('/');
    await expect(page).toHaveURL(/\/login/);
    expect(errors).toEqual([]);
  });

  test('màn hình của giai đoạn sau: trang "đang chuyển" ghi giai đoạn sẽ làm', async ({ page }) => {
    const errors = collectConsoleErrors(page);
    await login(page, ADMIN);
    const nav = page.getByRole('navigation');
    // Quản trị cửa hàng (W8) chỉ quản trị hệ thống có quyền
    await nav.getByRole('link', { name: /^Cửa hàng/ }).click();
    await expect(page).toHaveURL(/\/stores$/);
    await expect(page.getByTestId('phase')).toHaveText('W8');
    await logout(page);
    expect(errors).toEqual([]);
  });

  test('nhân viên bán hàng không thấy màn hình quản trị', async ({ page }) => {
    await login(page, STAFF);
    const nav = page.getByRole('navigation');
    await expect(nav.getByRole('link', { name: /Bán hàng/ }).first()).toBeVisible();
    await expect(nav.getByRole('link', { name: /Máy quầy web/ })).toHaveCount(0);
    await expect(page.getByTestId('device-indicator')).toContainText('Máy chưa đăng kí quầy');
    await logout(page);
  });
});
