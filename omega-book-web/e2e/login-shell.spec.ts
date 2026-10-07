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

  test('quản lý đăng nhập, thấy menu theo quyền, đăng xuất', async ({ page }) => {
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

    await nav.getByRole('link', { name: /Doanh thu/ }).click();
    await expect(page).toHaveURL(/\/reports\/sales$/);
    await expect(page.getByRole('heading', { name: 'Thống kê doanh thu' })).toBeVisible();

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

  test('quản trị hệ thống: mọi mục trên menu đều mở trang thật', async ({ page }) => {
    const errors = collectConsoleErrors(page);
    await login(page, ADMIN);
    const nav = page.getByRole('navigation');
    const links = nav.locator('a.ob-nav-item');
    const hrefs = await links.evaluateAll((items) =>
      items.map((a) => a.getAttribute('href') ?? '').filter((href) => href !== '/'),
    );
    // Quản trị có mọi quyền: thấy đủ các nhóm, cả Quản trị hệ thống
    expect(hrefs).toContain('/admin/stores');
    expect(hrefs).toContain('/admin/releases');
    expect(hrefs.length).toBeGreaterThan(30);
    await expect(nav.locator('.ob-phase')).toHaveCount(0);
    for (const href of hrefs) {
      await nav.locator(`a.ob-nav-item[href="${href}"]`).click();
      await expect(page).toHaveURL(new RegExp(`${href.replace(/\//g, '\\/')}$`));
      const main = page.locator('#main');
      // Bán hàng không có tiêu đề trang (ô quét chiếm chỗ); các màn hình khác có
      await expect(main.locator('h1, .ob-sales').first()).toBeVisible();
      await expect(main.getByText('Không tìm thấy trang')).toHaveCount(0);
      await expect(page.getByTestId('phase')).toHaveCount(0);
    }
    // Tìm nhanh có trang Giao diện
    await page.keyboard.press('Control+k');
    await page.getByRole('textbox', { name: 'Tìm màn hình' }).fill('giao dien');
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/appearance$/);
    await expect(page.getByRole('heading', { name: 'Giao diện' })).toBeVisible();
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
