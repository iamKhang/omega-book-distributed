import { expect, test } from '@playwright/test';

import { MANAGER, STAFF, collectConsoleErrors, login, logout } from './support';

test('quản lý đăng kí máy làm quầy, thu ngân thấy quầy, thu hồi', async ({ page, context }) => {
  const errors = collectConsoleErrors(page);
  await login(page, MANAGER);
  await expect(page.getByTestId('device-indicator')).toContainText('Máy chưa đăng kí quầy');

  await page.getByTestId('device-indicator').click();
  await expect(page.getByRole('heading', { name: 'Máy quầy web' })).toBeVisible();
  await page.getByRole('combobox', { name: 'Quầy' }).click();
  await page.getByRole('option', { name: 'Quầy 2' }).click();
  await page.getByLabel('Tên máy').fill('Máy e2e');
  await page.getByTestId('register-device').click();
  await expect(page.getByTestId('this-device')).toContainText('Quầy 2');
  await expect(page.getByTestId('device-indicator')).toContainText('Quầy 2');
  await expect(page.getByTestId('device-table')).toContainText('Máy e2e');

  // Mã máy là cookie HttpOnly chỉ gửi cho /api, JavaScript không đọc được
  const cookie = (await context.cookies()).find((c) => c.name === 'OMEGA_DEVICE');
  expect(cookie?.httpOnly).toBe(true);
  expect(cookie?.sameSite).toBe('Strict');
  expect(cookie?.path).toBe('/api');
  expect(await page.evaluate(() => document.cookie)).not.toContain('OMEGA_DEVICE');

  await logout(page);
  await login(page, STAFF);
  await expect(page.getByTestId('device-indicator')).toContainText('Quầy 2');
  await expect(page.getByTestId('cash-chip')).toContainText('Chưa mở ca');
  await logout(page);

  await login(page, MANAGER);
  await page.goto('/admin/devices');
  const row = page.getByRole('row', { name: /Máy e2e/ });
  await row.getByRole('button', { name: 'Thu hồi' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Thu hồi' }).click();
  await expect(page.getByTestId('device-indicator')).toContainText('Máy đã bị thu hồi');
  await logout(page);
  expect(errors).toEqual([]);
});
