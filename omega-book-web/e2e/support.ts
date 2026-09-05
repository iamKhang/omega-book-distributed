import { Page, expect } from '@playwright/test';

export const PASSWORD = 'OmegaTest2026';
export const MANAGER = 'NV120032023002';
export const STAFF = 'NV020032023001';

/** Lỗi CSP, lỗi script ghi ra console: test nào cũng kiểm là không có. */
export function collectConsoleErrors(page: Page): string[] {
  const errors: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error') {
      errors.push(message.text());
    }
  });
  page.on('pageerror', (error) => errors.push(error.message));
  return errors;
}

/** Đăng nhập qua trang đăng nhập; tài khoản đang mở ở nơi khác thì xác nhận "Đăng nhập tại đây". */
export async function login(page: Page, employeeId: string, password = PASSWORD): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Mã nhân viên').fill(employeeId);
  await page.getByLabel('Mật khẩu').fill(password);
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
  const here = page.getByRole('button', { name: 'Đăng nhập tại đây' });
  const greeting = page.getByTestId('greeting');
  await expect(here.or(greeting)).toBeVisible();
  if (await here.isVisible()) {
    await here.click();
  }
  await expect(greeting).toBeVisible();
}

export async function logout(page: Page): Promise<void> {
  await page.getByTestId('user-menu-button').click();
  await page.getByRole('menuitem', { name: 'Đăng xuất' }).click();
  await expect(page.getByRole('heading', { name: 'Đăng nhập' })).toBeVisible();
}
