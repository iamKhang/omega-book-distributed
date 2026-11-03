import { Page, expect, test } from '@playwright/test';

import {
  ACCOUNTANT,
  MANAGER,
  PASSWORD,
  STAFF,
  choose,
  collectConsoleErrors,
  login,
  logout,
  nb,
  numberOf,
  registerDevice,
  toast,
} from './support';

/**
 * Quỹ tiền mặt: phiếu thu, phiếu chi ngoài bán hàng (chỉ ở web, docs/quy-tien-mat.md) với máy chủ
 * thật. Thu ngân mở ca ở Quầy 2, lập phiếu chi trong hạn mức, phiếu chi vượt hạn mức (quản lí nhập
 * mật khẩu), phiếu thu, in phiếu (PDF của máy chủ, đọc chữ ở máy chủ); quản lí huỷ một phiếu, kết ca:
 * tiền phải có đã trừ phiếu chi, cộng phiếu thu. Chạy sau orders.spec, trước promotions.spec (cùng cơ
 * sở dữ liệu): không đụng ca CATEST0001 của Quầy 1, ca mở trong test được kết. Chỉ kiểm chữ, vai trò.
 */
const CONTROL = `http://127.0.0.1:${process.env['OMEGA_E2E_CONTROL_PORT'] ?? '8091'}`;

/** Chờ thông báo nổi tự tắt (trước khi đăng xuất, để không che menu). */
async function toastsGone(page: Page): Promise<void> {
  await page.mouse.move(5, 400);
  await expect(page.locator('.p-toast-message')).toHaveCount(0, { timeout: 15_000 });
}

async function openPettyFromChip(page: Page): Promise<void> {
  await page.getByTestId('cash-chip').click();
  await page.getByRole('menuitem', { name: 'Lập phiếu thu / chi' }).click();
}

test.describe.configure({ mode: 'serial' });

test('phiếu chi trong và vượt hạn mức, phiếu thu, in, huỷ, tiền phải có khi kết ca', async ({
  page,
  request,
}) => {
  const errors = collectConsoleErrors(page);
  // PDF thật của máy chủ: đọc chữ bằng máy chủ điều khiển e2e, trình duyệt nhận bản chữ.
  const pdfTexts: string[] = [];
  await page.addInitScript(() => {
    window.print = () => undefined;
  });
  await page.route(/\/api\/petty-cash\/[^/]+\/pdf$/, async (route) => {
    const response = await route.fetch();
    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toContain('application/pdf');
    const text = await request.post(`${CONTROL}/pdf-text`, { data: await response.body() });
    pdfTexts.push(await text.text());
    await route.fulfill({ status: 200, contentType: 'text/plain', body: 'PDF' });
  });
  await registerDevice(page, 'Quầy 2', 'Máy thu chi e2e');

  // Thu ngân mở ca ở Quầy 2: 10 × 100.000
  await login(page, STAFF);
  await page.getByTestId('cash-chip').click();
  await page.getByRole('menuitem', { name: 'Mở ca' }).click();
  const open = page.getByRole('dialog', { name: /^Mở ca/ });
  await open.getByLabel(/Số tờ 100\.000/).fill('10');
  await open.getByTestId('cash-open-submit').click();
  await toast(page, /Đã mở ca .* tại Quầy 2/);
  await expect(page.getByTestId('cash-chip')).toContainText(/Ca \S+/);
  const sessionId = /Ca (\S+)/.exec(nb(await page.getByTestId('cash-chip').textContent()))![1];

  // Phiếu chi trong hạn mức (500.000): ghi quỹ ngay, in phiếu
  await openPettyFromChip(page);
  const dialog = page.getByTestId('petty-dialog');
  await expect(dialog.getByRole('dialog', { name: 'Lập phiếu thu / chi' })).toBeVisible();
  await expect(dialog).toContainText(sessionId);
  await dialog.getByTestId('petty-submit').click();
  await expect(dialog).toContainText('Vui lòng chọn khoản mục');
  await expect(dialog).toContainText('Vui lòng nhập lí do chi');
  await choose(page, 'Khoản mục', 'Mua văn phòng phẩm', dialog);
  await dialog.getByLabel('Số tiền').fill('120000');
  await dialog.getByLabel('Lí do chi').fill('Mua giấy in hoá đơn');
  await dialog.getByLabel('Người nhận tiền').fill('Nhà sách Phương Nam');
  await dialog.getByLabel('Chứng từ kèm theo').fill('HĐ 0012345');
  await expect(dialog.getByTestId('petty-approval')).toHaveCount(0);
  await dialog.getByTestId('petty-submit').click();
  await toast(page, /Đã lập phiếu chi PC\d+: 120\.000/);
  const created = dialog.getByTestId('petty-created');
  await expect(created).toContainText('Phiếu chi PC');
  const first = /(PC\d+)/.exec(nb(await created.textContent()))![1];
  await dialog.getByTestId('petty-print').click();
  await expect.poll(() => pdfTexts.length).toBe(1);
  expect(pdfTexts[0]).toContain('PHIẾU CHI');
  expect(pdfTexts[0]).toContain('Số: ' + first);
  expect(pdfTexts[0]).toContain('Một trăm hai mươi nghìn đồng');
  expect(pdfTexts[0]).toContain('Nhà sách Phương Nam');
  expect(pdfTexts[0]).toContain('Người nhận tiền');

  // Phiếu chi vượt hạn mức: thu ngân không có quyền duyệt, quản lí nhập mã, mật khẩu tại quầy
  await dialog.getByRole('button', { name: 'Lập phiếu khác' }).click();
  await expect(dialog.getByTestId('petty-submit')).toBeVisible();
  await choose(page, 'Khoản mục', 'Tạm ứng cho nhân viên', dialog);
  await dialog.getByLabel('Số tiền').fill('600000');
  await dialog.getByLabel('Lí do chi').fill('Tạm ứng mua bao bì');
  await expect(dialog.getByTestId('petty-approval')).toContainText('vượt hạn mức 500.000');
  await dialog.getByLabel('Mã quản lí duyệt').fill(MANAGER);
  await dialog.getByLabel('Mật khẩu', { exact: true }).fill('SaiMatKhau1');
  await dialog.getByTestId('petty-submit').click();
  await expect(dialog.locator('#petty-approver-id-error')).not.toBeEmpty();
  await expect(dialog.getByTestId('petty-created')).toHaveCount(0);
  await dialog.getByLabel('Mật khẩu', { exact: true }).fill(PASSWORD);
  await dialog.getByTestId('petty-submit').click();
  await expect(dialog.getByTestId('petty-created')).toContainText(
    'Duyệt chi vượt hạn mức: Lê Hoàng Khang',
  );
  const second = /(PC\d+)/.exec(nb(await dialog.getByTestId('petty-created').textContent()))![1];

  // Phiếu thu: bổ sung tiền lẻ
  await dialog.getByRole('button', { name: 'Lập phiếu khác' }).click();
  await dialog.getByRole('button', { name: 'Phiếu thu' }).click();
  await choose(page, 'Khoản mục', 'Bổ sung tiền lẻ vào két', dialog);
  await dialog.getByLabel('Số tiền').fill('50.000');
  await dialog.getByLabel('Lí do thu').fill('Đổi tiền lẻ ở ngân hàng');
  await dialog.getByLabel('Người nộp tiền').fill('Trần Thị Bán');
  await dialog.getByTestId('petty-submit').click();
  await toast(page, /Đã lập phiếu thu PT\d+: 50\.000/);
  await dialog.getByRole('button', { name: 'Đóng' }).click();
  await expect(dialog.getByRole('dialog')).toHaveCount(0);

  // Màn hình Phiếu thu chi của thu ngân: xem được, không huỷ được
  await page
    .getByRole('navigation')
    .getByRole('link', { name: /Phiếu thu chi/ })
    .click();
  await expect(page.getByRole('heading', { name: 'Phiếu thu chi', level: 1 })).toBeVisible();
  await expect
    .poll(async () => numberOf(await page.getByTestId('kpi-petty-out-value').textContent()))
    .toBe(720_000);
  expect(numberOf(await page.getByTestId('kpi-petty-in-value').textContent())).toBe(50_000);
  await page.getByTestId('petty-row-' + first).click();
  const detail = page.getByTestId('petty-detail');
  await expect(detail.getByTestId('petty-reason')).toHaveText('Mua giấy in hoá đơn');
  await expect(detail.getByTestId('petty-events')).toContainText('Lập phiếu');
  await expect(page.getByTestId('petty-void').locator('button')).toBeDisabled();
  await page.keyboard.press('Escape');
  await toastsGone(page);
  await logout(page);

  // Quản lí huỷ phiếu chi đầu (lập nhầm): không tính vào quỹ nữa
  await login(page, MANAGER);
  await page.goto('/cash/petty-cash');
  await expect(page.getByRole('heading', { name: 'Phiếu thu chi', level: 1 })).toBeVisible();
  await page.getByTestId('petty-row-' + first).click();
  await expect(page.getByTestId('petty-void').locator('button')).toBeEnabled();
  await page.getByTestId('petty-void').click();
  await page.getByTestId('note-ok').click();
  await expect(page.getByTestId('note-dialog')).toContainText('Vui lòng nhập lí do huỷ phiếu');
  await page.getByTestId('note-text').fill('Lập nhầm, đã trả tiền lại két');
  await page.getByTestId('note-ok').click();
  await toast(page, `Đã huỷ phiếu ${first}`);
  await expect(detail.getByTestId('petty-status')).toHaveText('Đã huỷ');
  await expect(detail.getByTestId('petty-voided')).toContainText('Lập nhầm, đã trả tiền lại két');
  await expect(detail.getByTestId('petty-events')).toContainText('Huỷ phiếu');
  await expect
    .poll(async () => numberOf(await page.getByTestId('kpi-petty-out-value').textContent()))
    .toBe(600_000);
  await expect(page.getByTestId('kpi-petty-voided')).toContainText('1');
  // In lại phiếu đã huỷ: phiếu ghi "ĐÃ HUỶ"
  await page.getByTestId('petty-detail-print').click();
  await expect.poll(() => pdfTexts.length).toBe(2);
  expect(pdfTexts[1]).toContain('ĐÃ HUỶ');
  await page.keyboard.press('Escape');

  // Kết ca hộ từ thanh ca: tiền phải có = 1.000.000 − 600.000 + 50.000
  await page.getByTestId('cash-chip').click();
  const settings = page.waitForResponse((r) => r.url().includes('/api/cash-settings/'));
  await page.getByRole('menuitem', { name: 'Kết ca' }).click();
  const close = page.getByRole('dialog', { name: 'Kết ca hộ' });
  await expect(close).toBeVisible();
  await settings;
  await close.getByLabel(/Số tờ 100\.000/).fill('4');
  await close.getByLabel(/Số tờ 50\.000/).fill('1');
  await close.getByLabel('Tiền để lại cho ca sau').fill('450000');
  await close.getByLabel('Mã người đồng kiểm').fill(STAFF);
  await close.getByLabel('Mật khẩu', { exact: true }).fill(PASSWORD);
  await close.getByTestId('cash-close-submit').click();
  await expect(close.getByTestId('cash-close-confirm')).toContainText('450.000');
  await close.getByTestId('cash-close-submit').click();
  const result = page.getByRole('dialog', { name: 'Đã kết ca ' + sessionId });
  await expect(result).toContainText('Tiền phải có: 450.000');
  await expect(result).toContainText('Phiếu chi (ngoài bán hàng): −600.000');
  await expect(result).toContainText('Phiếu thu (ngoài bán hàng): +50.000');
  await expect(result).toContainText('Chênh lệch: Khớp');
  await result.getByRole('button', { name: 'Đóng' }).click();
  await expect(page.getByTestId('cash-chip')).toContainText('Chưa mở ca');

  // Chi tiết ca: dòng phiếu chi, phiếu thu trong tổng và các bước
  await page.goto('/cash/sessions');
  await page.getByTestId('cash-row-' + sessionId).click();
  const session = page.getByTestId('cash-detail');
  await expect(session.getByTestId('cash-petty-out')).toContainText('600.000');
  await expect(session.getByTestId('cash-petty-in')).toContainText('50.000');
  await expect(session.getByTestId('cash-steps')).toContainText(`Phiếu chi ${first} (đã huỷ)`);
  await expect(session.getByTestId('cash-steps')).toContainText('Phiếu thu PT');
  await page.keyboard.press('Escape');

  // Ca đã kết: phiếu không huỷ được nữa
  await page.goto('/cash/petty-cash');
  await page.getByTestId('petty-row-' + second).click();
  await expect(page.getByTestId('petty-detail')).toContainText('đã kết');
  await expect(page.getByTestId('petty-void').locator('button')).toBeDisabled();
  await page.keyboard.press('Escape');
  await toastsGone(page);
  await logout(page);
  // Mật khẩu người duyệt sai: máy chủ trả 422 (trình duyệt ghi lỗi tải tài nguyên), không lỗi nào khác
  expect(errors.filter((e) => !/status of 422/.test(e))).toEqual([]);
});

test('kế toán xem phiếu thu chi, không lập, không huỷ', async ({ page }) => {
  const errors = collectConsoleErrors(page);
  await login(page, ACCOUNTANT);
  await page.goto('/cash/petty-cash');
  await expect(page.getByRole('heading', { name: 'Phiếu thu chi', level: 1 })).toBeVisible();
  await expect(page.locator('tr.ob-list-row').first()).toBeVisible();
  await expect(page.getByTestId('petty-create')).toHaveCount(0);
  await page.locator('tr.ob-list-row').first().click();
  await expect(page.getByTestId('petty-detail')).toBeVisible();
  await expect(page.getByTestId('petty-detail-print')).toBeVisible();
  await page.keyboard.press('Escape');
  await logout(page);
  expect(errors).toEqual([]);
});
