import { expect, test } from '@playwright/test';

import { ADMIN, MANAGER, PASSWORD, STAFF, collectConsoleErrors, login, logout } from './support';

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
    await expect(page.getByTestId('login-error')).toContainText(
      'Mã nhân viên hoặc mật khẩu không chính xác',
    );
    expect(errors.filter((e) => !e.includes('401'))).toEqual([]);
  });

  test('quản lý đăng nhập, thấy menu theo quyền, đăng xuất', async ({ page }) => {
    const errors = collectConsoleErrors(page);
    await login(page, MANAGER);
    await expect(page.getByTestId('greeting')).toContainText('Khang');
    await expect(page.getByTestId('store-chip')).toContainText('OmegaBook Nguyễn Văn Bảo');

    const nav = page.getByRole('navigation');
    await expect(nav.getByRole('link', { name: /Bán hàng/ }).first()).toBeVisible();
    await expect(nav.getByRole('link', { name: /^Máy quầy$/ })).toBeVisible();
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

    // F5 giữ phiên (cookie HttpOnly của máy chủ)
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

  test('phiên là cookie HttpOnly: JavaScript không thấy token, F5 giữ phiên, đăng xuất rồi F5 về đăng nhập', async ({
    page,
    context,
    request,
  }) => {
    const errors = collectConsoleErrors(page);
    await login(page, STAFF);

    // Không còn token trong sessionStorage / localStorage
    const jwt = /eyJ[\w-]+\.[\w-]+\.[\w-]+/;
    const storage = await page.evaluate(() => {
      const all: string[] = [];
      for (const store of [sessionStorage, localStorage]) {
        for (let i = 0; i < store.length; i++) {
          const key = store.key(i) ?? '';
          all.push(`${key}=${store.getItem(key) ?? ''}`);
        }
      }
      return all;
    });
    expect(storage.filter((entry) => jwt.test(entry) || entry.startsWith('omega.auth'))).toEqual(
      [],
    );

    // Token là cookie HttpOnly chỉ gửi cho /api; document.cookie chỉ thấy cookie chống CSRF và cookie báo
    // đã đăng nhập (không bí mật)
    const cookies = await context.cookies();
    const session = cookies.find((c) => c.name === 'OMEGA_SESSION');
    expect(session?.httpOnly).toBe(true);
    expect(session?.sameSite).toBe('Strict');
    expect(session?.path).toBe('/api');
    expect(session?.value).toMatch(jwt);
    const visible = await page.evaluate(() => document.cookie);
    expect(visible).not.toContain('OMEGA_SESSION');
    expect(visible).not.toContain(session?.value ?? '?');
    expect(visible).not.toMatch(jwt);
    expect(visible).toContain('XSRF-TOKEN=');
    expect(visible).toContain('OMEGA_SIGNED_IN=1');

    // F5 và thẻ mới cùng trình duyệt vẫn đăng nhập
    await page.reload();
    await expect(page.getByTestId('greeting')).toBeVisible();
    const second = await context.newPage();
    await second.goto('/');
    await expect(second.getByTestId('greeting')).toBeVisible();
    await second.close();

    // Yêu cầu đổi dữ liệu không có token CSRF bị từ chối dù có cookie phiên
    const forged = await page.evaluate(async () => {
      const response = await fetch('/api/auth/logout', {
        method: 'POST',
        headers: { 'X-Omega-Client-App': 'web' },
      });
      return { status: response.status, body: await response.text() };
    });
    expect(forged.status).toBe(403);
    expect(forged.body).toContain('CSRF_TOKEN_INVALID');
    await page.reload();
    await expect(page.getByTestId('greeting')).toBeVisible();

    await logout(page);
    expect((await context.cookies()).map((c) => c.name)).not.toContain('OMEGA_SESSION');
    await page.reload();
    await expect(page.getByRole('heading', { name: 'Đăng nhập' })).toBeVisible();
    await page.goto('/inventory/stock');
    await expect(page).toHaveURL(/\/login/);
    expect(errors.filter((e) => !e.includes('403'))).toEqual([]);

    // Đăng nhập lại, rồi bị đăng nhập ở máy khác (JavaFX, Bearer): F5 về đăng nhập, cookie bị xoá
    await login(page, STAFF);
    const elsewhere = await request.post('/api/auth/login', {
      data: { employeeId: STAFF, password: PASSWORD, force: true },
    });
    expect(((await elsewhere.json()) as { accessToken?: string }).accessToken).toMatch(jwt);
    await page.reload();
    await expect(page.getByRole('heading', { name: 'Đăng nhập' })).toBeVisible();
    expect((await context.cookies()).map((c) => c.name)).not.toContain('OMEGA_SESSION');
    const token = ((await elsewhere.json()) as { accessToken: string }).accessToken;
    expect(
      (
        await request.post('/api/auth/logout', { headers: { Authorization: `Bearer ${token}` } })
      ).status(),
    ).toBe(204);
  });

  test('nhân viên bán hàng không thấy màn hình quản trị', async ({ page }) => {
    await login(page, STAFF);
    const nav = page.getByRole('navigation');
    await expect(nav.getByRole('link', { name: /Bán hàng/ }).first()).toBeVisible();
    await expect(nav.getByRole('link', { name: /^Máy quầy$/ })).toHaveCount(0);
    await expect(page.getByTestId('device-indicator')).toContainText('Máy chưa đăng kí quầy');
    await logout(page);
  });
});
