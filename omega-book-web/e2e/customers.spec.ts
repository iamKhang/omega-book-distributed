import { APIRequestContext, Page, expect, test } from '@playwright/test';

import {
  ACCOUNTANT,
  ADMIN,
  MANAGER,
  PASSWORD,
  STAFF,
  capturePdfs,
  choose,
  collectConsoleErrors,
  login,
  logout,
  numberOf,
  registerDevice,
  searchList,
  toast,
} from './support';

/**
 * Lịch sử mua hàng của khách (chỉ bản web) với máy chủ thật: thêm khách, bán hai đơn cho khách ở
 * quầy, đơn đổi trả lập từ hoá đơn của khách; ngăn kéo khách hàng và trang lịch sử hiện đúng tổng
 * chi tiêu, số hoá đơn, sản phẩm hay mua; lọc ngày mua; mở hoá đơn (ghi trên đường dẫn), in lại PDF
 * (máy chủ tạo thật); đơn đổi trả mở sang Quản lí đơn đổi trả; người không có BILL_VIEW chỉ thấy
 * phần đổi trả. Không chụp màn hình: chỉ kiểm chữ, vai trò, data-testid trên DOM.
 */
test.describe.configure({ mode: 'serial' });

const PHONE = '0398765412';
const NAME = 'Khách lịch sử e2e';
const PEN = 'SP21010001';

let customerId = '';
const bills: { id: string; due: number }[] = [];
let returnId = '';

async function toastsGone(page: Page): Promise<void> {
  await page.mouse.move(5, 400);
  await expect(page.locator('.p-toast-message')).toHaveCount(0, { timeout: 15_000 });
}

async function closeDrawer(page: Page): Promise<void> {
  const drawer = page.locator('.p-drawer');
  if (await drawer.isVisible()) {
    await drawer.locator('.p-drawer-header button').last().click();
    await expect(drawer).toBeHidden();
  }
}

/** Đăng nhập bằng API như máy quầy JavaFX (Bearer, không cookie). */
async function apiLogin(request: APIRequestContext, employeeId: string): Promise<string> {
  const response = await request.post('/api/auth/login', {
    data: { employeeId, password: PASSWORD, force: true },
  });
  expect(response.ok()).toBe(true);
  return ((await response.json()) as { accessToken: string }).accessToken;
}

async function apiLogout(request: APIRequestContext, token: string): Promise<void> {
  await request.post('/api/auth/logout', { headers: { Authorization: `Bearer ${token}` } });
}

/** Bán bút bi cho khách (tra theo số điện thoại), trả tiền mặt 50.000; trả mã và số tiền. */
async function sellPens(page: Page, count: number): Promise<{ id: string; due: number }> {
  await page.goto('/sales/pos');
  await expect(page.locator('#sales-search')).toBeFocused();
  await page.locator('#sales-phone').fill(PHONE);
  await expect(page.getByTestId('customer-name')).toContainText(NAME);
  for (let i = 1; i <= count; i++) {
    await page.locator('#sales-search').fill(PEN);
    await page.locator('#sales-search').press('Enter');
    await expect(page.getByTestId('cart-count')).toHaveText(String(i));
  }
  await page.keyboard.press('F9');
  const checkout = page.getByTestId('checkout-panel');
  const dueText = checkout.getByTestId('checkout-due');
  await expect.poll(async () => numberOf(await dueText.textContent())).toBeGreaterThan(0);
  const due = numberOf(await dueText.textContent());
  await page.keyboard.press('Alt+Digit4');
  await expect(checkout.getByTestId('change')).toBeVisible();
  await checkout.getByRole('button', { name: 'Xác nhận thanh toán' }).click();
  const sold = page.locator('.p-toast').getByText(/Đã tạo thành công đơn hàng HD\d+/);
  await expect(sold).toBeVisible();
  return { id: /HD\d+/.exec((await sold.textContent()) ?? '')![0], due };
}

test('lịch sử mua hàng: tổng chi tiêu, lọc ngày, mở hoá đơn, in lại, đổi trả', async ({
  page,
  request,
}) => {
  const errors = collectConsoleErrors(page);
  const printed = await capturePdfs(page);
  await registerDevice(page, 'Quầy 1', 'Máy lịch sử mua hàng e2e');
  await login(page, STAFF);

  // Thêm khách hàng mới (chưa có hoá đơn nào)
  await page.goto('/sales/customers');
  await expect(page.getByRole('heading', { name: 'Khách hàng' })).toBeVisible();
  await page.getByRole('button', { name: 'Thêm khách hàng' }).click();
  const form = page.getByRole('dialog', { name: 'Thêm khách hàng' });
  await form.getByLabel('Họ và tên').fill(NAME);
  await form.getByLabel('Số điện thoại').fill(PHONE);
  await choose(page, 'Giới tính', 'Nam', form);
  await form.getByLabel('Ngày sinh').fill('12/08/1990');
  await form.getByLabel('Địa chỉ').fill('Cần Thơ');
  await form.getByRole('button', { name: 'Thêm khách hàng' }).click();
  const added = page.locator('.p-toast').getByText(/Đã thêm khách hàng KH\d+/);
  await expect(added).toBeVisible();
  customerId = /KH\d+/.exec((await added.textContent()) ?? '')![0];
  const purchases = page.getByTestId('customer-purchases');
  await expect(purchases.getByTestId('customer-bill-count')).toHaveText('0');
  await closeDrawer(page);

  // Hai đơn ở quầy cho khách này
  bills.push(await sellPens(page, 2));
  await toastsGone(page);
  bills.push(await sellPens(page, 3));
  await expect.poll(() => printed.length).toBe(2);
  const total = bills[0].due + bills[1].due;

  // Một đơn trả hàng (chờ xác nhận) lập từ hoá đơn đầu, như máy quầy JavaFX
  const manager = await apiLogin(request, MANAGER);
  const created = await request.post('/api/returns', {
    headers: { Authorization: `Bearer ${manager}` },
    data: {
      orderId: bills[0].id,
      type: 'REFUND',
      reason: 'Khách đổi ý (e2e lịch sử)',
      lines: [{ productId: PEN, quantity: 1, restockQuantity: 1 }],
      exchangeItems: [],
      bankAccount: {
        bankName: 'Vietcombank',
        accountNumber: '0123456789',
        accountHolder: 'KHACH E2E',
      },
    },
  });
  expect(created.status()).toBe(201);
  returnId = ((await created.json()) as { returnOrderId: string }).returnOrderId;

  // Ngăn kéo khách hàng: tóm tắt mua hàng, nút xem lịch sử
  await toastsGone(page);
  await page.goto('/sales/customers');
  await searchList(page, PHONE);
  await page.getByTestId(`customer-row-${customerId}`).click();
  await expect(purchases.getByTestId('customer-bill-count')).toHaveText('2');
  expect(numberOf(await purchases.getByTestId('customer-spent').textContent())).toBe(total);
  await page.getByTestId('customer-history-link').click();

  // Trang Lịch sử mua hàng
  await expect(page).toHaveURL(new RegExp(`/sales/customers/${customerId}$`));
  await expect(page.getByRole('heading', { name: 'Lịch sử mua hàng', level: 1 })).toBeVisible();
  await expect(page.getByText(`${NAME} · ${customerId} · ${PHONE}`)).toBeVisible();
  await expect(page.getByTestId('history-bills')).toHaveText('2');
  expect(numberOf(await page.getByTestId('history-total').textContent())).toBe(total);
  expect(numberOf(await page.getByTestId('history-average').textContent())).toBe(
    Math.round(total / 2),
  );
  await expect(page.getByTestId('history-last')).toHaveText('Hôm nay');
  await expect(page.getByTestId('history-returns')).toHaveText('1 đơn');
  await expect(page.getByTestId('history-returns-detail')).toHaveText('1 đơn đang chờ');
  const pen = page.getByTestId('history-top-products').getByTestId(`history-product-${PEN}`);
  await expect(pen).toContainText('Bút bi');
  await expect(pen).toContainText('2 hoá đơn');

  // Hoá đơn: mới nhất trước, số tiền, số sản phẩm, trạng thái đổi trả
  const rows = page.locator('[data-testid^="history-bill-HD"]');
  await expect(rows).toHaveCount(2);
  await expect(rows.first()).toHaveAttribute('data-testid', `history-bill-${bills[1].id}`);
  const first = page.getByTestId(`history-bill-${bills[0].id}`);
  expect(numberOf(await first.getByTestId('history-bill-total').textContent())).toBe(bills[0].due);
  await expect(first).toContainText('2 sản phẩm');
  await expect(first).toContainText('Có 1 đơn đổi trả');
  await expect(page.getByTestId(`history-bill-${bills[1].id}`)).toContainText('Hoàn tất');

  // Lọc ngày mua: tháng trước không có hoá đơn, hôm nay có đủ
  const dates = page.getByTestId('date-filter-ngay-mua');
  await dates.click();
  await page
    .getByRole('group', { name: 'Ngày mua' })
    .getByRole('button', { name: 'Tháng trước' })
    .click();
  await expect(page.getByText('Không có hoá đơn trong khoảng ngày này')).toBeVisible();
  await expect(page.getByTestId('history-bills')).toHaveText('0');
  await expect(page.getByTestId('history-last')).toHaveText('Chưa mua lần nào');
  await dates.click();
  await page
    .getByRole('group', { name: 'Ngày mua' })
    .getByRole('button', { name: 'Hôm nay' })
    .click();
  await expect(rows).toHaveCount(2);
  await expect(page.getByTestId('history-bills')).toHaveText('2');

  // Mở hoá đơn: chi tiết trong ngăn kéo, mã trên đường dẫn; in lại PDF
  await first.click();
  const detail = page.getByTestId('bill-detail');
  expect(
    numberOf(await detail.getByTestId('bill-total').getByTestId('money-value').textContent()),
  ).toBe(bills[0].due);
  await expect(detail.getByTestId('bill-lines')).toContainText('Bút bi');
  await expect(detail).toContainText('1 đơn đổi trả');
  await expect(page).toHaveURL(new RegExp(`\\?bill=${bills[0].id}$`));
  await page.locator('.p-drawer').getByRole('button', { name: 'In lại hoá đơn' }).click();
  await expect.poll(() => printed.at(-1)).toBe(`/api/bills/${bills[0].id}/pdf`);
  await closeDrawer(page);
  await expect(page).toHaveURL(new RegExp(`/sales/customers/${customerId}$`));

  // In lại ngay trên dòng (không mở ngăn kéo)
  await page.getByRole('button', { name: `In lại hoá đơn ${bills[1].id}` }).click();
  await expect.poll(() => printed.at(-1)).toBe(`/api/bills/${bills[1].id}/pdf`);
  await expect(page.locator('.p-drawer')).toBeHidden();

  // Tải lại trang có ?bill=: mở đúng hoá đơn
  await page.goto(`/sales/customers/${customerId}?bill=${bills[1].id}`);
  expect(
    numberOf(await page.getByTestId('bill-total').getByTestId('money-value').textContent()),
  ).toBe(bills[1].due);
  await closeDrawer(page);

  // Đổi trả của khách: mở sang Quản lí đơn đổi trả
  await page.getByTestId('history-tab-returns').click();
  const returned = page.getByTestId(`history-return-${returnId}`);
  await expect(returned).toContainText(bills[0].id);
  await expect(returned).toContainText('Đang chờ');
  await expect(returned).toContainText('hoàn cho khách');
  await returned.click();
  await expect(page).toHaveURL(new RegExp(`/sales/returns\\?q=${returnId}$`));
  await expect(page.getByTestId('return-detail')).toContainText(returnId);
  await closeDrawer(page);

  // Từ chối đơn (giữ dữ liệu chung gọn cho các test sau): không còn tính vào đổi trả
  const rejected = await request.post(`/api/returns/${returnId}/reject`, {
    headers: { Authorization: `Bearer ${manager}` },
  });
  expect(rejected.ok()).toBe(true);
  await apiLogout(request, manager);
  await page.goto(`/sales/customers/${customerId}`);
  await expect(page.getByTestId('history-returns')).toHaveText('0 đơn');
  await page.getByTestId('history-tab-returns').click();
  await expect(page.getByTestId(`history-return-${returnId}`)).toContainText('Đã từ chối');

  await toastsGone(page);
  await logout(page);
  expect(errors).toEqual([]);
});

test('không có BILL_VIEW: chỉ thấy đổi trả, không thấy số liệu mua hàng và hoá đơn', async ({
  page,
  request,
}) => {
  const errors = collectConsoleErrors(page);
  // Quản trị trừ quyền tra cứu hoá đơn của kế toán (quyền lẻ), làm xong thì trả lại như cũ
  const admin = await apiLogin(request, ADMIN);
  const auth = { Authorization: `Bearer ${admin}` };
  const before = (await (
    await request.get(`/api/employees/${ACCOUNTANT}/access`, { headers: auth })
  ).json()) as {
    assignments: { roleId: string; storeId?: string | null }[];
    overrides: { permission: string; storeId?: string | null; grant: boolean }[];
  };
  const original = {
    assignments: before.assignments.map((a) => ({ roleId: a.roleId, storeId: a.storeId ?? null })),
    overrides: before.overrides.map((o) => ({
      permission: o.permission,
      storeId: o.storeId ?? null,
      grant: o.grant,
    })),
  };
  const denied = await request.put(`/api/employees/${ACCOUNTANT}/access`, {
    headers: auth,
    data: {
      ...original,
      overrides: [...original.overrides, { permission: 'BILL_VIEW', storeId: null, grant: false }],
    },
  });
  expect(denied.ok()).toBe(true);
  try {
    await login(page, ACCOUNTANT);
    await page.goto('/sales/customers');
    await searchList(page, PHONE);
    await page.getByTestId(`customer-row-${customerId}`).click();
    const purchases = page.getByTestId('customer-purchases');
    await expect(purchases.getByTestId('customer-history-link')).toBeVisible();
    await expect(purchases.getByTestId('customer-spent')).toHaveCount(0);
    await purchases.getByTestId('customer-history-link').click();

    await expect(page.getByRole('heading', { name: 'Lịch sử mua hàng', level: 1 })).toBeVisible();
    await expect(page.getByTestId(`history-return-${returnId}`)).toContainText('Đã từ chối');
    await expect(page.getByTestId('history-tab-bills')).toHaveCount(0);
    await expect(page.getByTestId('history-stats')).toHaveCount(0);
    await expect(page.getByTestId('history-top-products')).toHaveCount(0);
    await expect(page.getByTestId('history-member')).toContainText(NAME);

    // Quản lí đơn bán cũng bị chặn
    await page.goto('/sales/bills');
    await toast(page, 'Không có quyền');
    await expect(page.getByTestId('greeting')).toBeVisible();
    await toastsGone(page);
    await logout(page);
  } finally {
    const restored = await request.put(`/api/employees/${ACCOUNTANT}/access`, {
      headers: auth,
      data: original,
    });
    expect(restored.ok()).toBe(true);
    await apiLogout(request, admin);
  }
  expect(errors).toEqual([]);
});
