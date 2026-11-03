import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';

import { countLines, emptyCounts } from '../../shared/utils/cash-notes';
import { CashRegisterStore } from './cash-register.store';

const settle = async () => {
  for (let i = 0; i < 5; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};

const DEVICE = {
  deviceId: 'MQ1',
  registerId: 'ST001-Q2',
  registerName: 'Quầy 2',
  storeId: 'ST001',
};

describe('CashRegisterStore', () => {
  let http: HttpTestingController;
  let messages: ReturnType<typeof vi.fn>;
  let cash: InstanceType<typeof CashRegisterStore>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = vi.spyOn(TestBed.inject(MessageService), 'add') as never;
    cash = TestBed.inject(CashRegisterStore);
  });

  const texts = () => messages.mock.calls.map(([m]) => `${m.summary ?? ''} ${m.detail ?? ''}`);

  async function refresh(current: object): Promise<void> {
    const done = cash.refresh();
    http.expectOne('/api/devices/current').flush(current);
    await settle();
    await done;
  }

  it('máy chưa đăng kí: không mở ca, báo nhờ quản lý đăng kí', async () => {
    await refresh({ status: 'NOT_REGISTERED' });
    expect(cash.label()).toBe('Chưa có quầy');
    cash.showActions();
    expect(cash.dialog()).toBeNull();
    expect(texts().join()).toContain('Máy này chưa được đăng kí làm quầy thu ngân');
  });

  it('thanh toán báo chưa mở ca: hỏi lại máy chủ rồi mở hộp thoại mở ca', async () => {
    const done = cash.requireOpenSession();
    http.expectOne('/api/devices/current').flush({ status: 'ACTIVE', device: DEVICE });
    await settle();
    await done;
    expect(cash.label()).toBe('Chưa mở ca');
    expect(cash.dialog()).toBe('open');
    expect(texts().join()).toContain('Quầy 2 chưa mở ca. Vui lòng mở ca trước khi thanh toán');
  });

  it('mở ca: gửi số tờ theo mệnh giá (không gửi quầy), đọc lại ca của máy', async () => {
    await refresh({ status: 'ACTIVE', device: DEVICE });
    const counts = emptyCounts();
    counts[2] = 5; // 5 × 100.000
    const opened = cash.open(countLines(counts), null);
    const request = http.expectOne({ method: 'POST', url: '/api/cash-sessions' });
    expect(request.request.body.counts).toEqual([{ denomination: 100000, quantity: 5 }]);
    expect(request.request.body.registerId).toBeUndefined();
    request.flush({
      sessionId: 'CA0002',
      registerName: 'Quầy 2',
      openingCounted: 500000,
      openingExpected: 300000,
    });
    await settle();
    http
      .expectOne('/api/devices/current')
      .flush({ status: 'ACTIVE', device: DEVICE, openSessionId: 'CA0002' });
    await opened;
    expect(cash.label()).toBe('Ca CA0002');
    const all = texts()
      .join()
      .replace(/\u00a0/g, ' ');
    expect(all).toContain('Đã mở ca CA0002 tại Quầy 2, tiền đầu ca 500.000 ₫');
    expect(all).toContain('Tiền đầu ca lệch +200.000 ₫ so với số ca trước để lại (300.000 ₫)');
  });
  it('kết ca hộ ca của quầy khác: dùng tiền lẻ mặc định của cửa hàng ca đó, không đụng ca của máy', async () => {
    await refresh({ status: 'NOT_REGISTERED' });
    const other = { sessionId: 'CA0009', storeId: 'ST002', status: 'OPEN', registerName: 'Quầy 1' };
    const showing = cash.showCloseFor(other as never);
    http.expectOne('/api/cash-settings/ST002').flush({ openingFloat: 300000 });
    await showing;
    expect(cash.dialog()).toBe('close');
    expect(cash.closing()?.sessionId).toBe('CA0009');
    expect(cash.closingMine()).toBe(false);
    const closing = cash.close({ counts: [], note: undefined } as never);
    http
      .expectOne({ method: 'POST', url: '/api/cash-sessions/CA0009/close' })
      .flush({ ...other, status: 'CLOSED', variance: 0 });
    await settle();
    http.expectOne('/api/devices/current').flush({ status: 'NOT_REGISTERED' });
    expect((await closing)?.status).toBe('CLOSED');
    expect(cash.dialog()).toBe('result');
    expect(cash.target()).toBeNull();
    cash.closeDialog();
    expect(cash.closing()).toBeNull();
  });
  it('phiếu thu / chi: cần quầy đang mở ca; lập phiếu ở quầy của máy (không gửi quầy)', async () => {
    await refresh({ status: 'ACTIVE', device: DEVICE });
    await cash.showPetty();
    expect(cash.dialog()).toBe('open');
    expect(texts().join()).toContain('Mở ca trước khi lập phiếu thu / chi');

    const current = { status: 'ACTIVE', device: DEVICE, openSessionId: 'CA0003' };
    const done = cash.refresh();
    http.expectOne('/api/devices/current').flush(current);
    await settle();
    http.expectOne('/api/cash-sessions/CA0003').flush({ sessionId: 'CA0003', status: 'OPEN' });
    await done;
    const showing = cash.showPetty('CASH_IN');
    http
      .expectOne('/api/petty-cash/policy')
      .flush({ approvalLimit: 500000, canApprove: false, categories: [] });
    await showing;
    expect(cash.dialog()).toBe('petty');
    expect(cash.pettyKind()).toBe('CASH_IN');

    const creating = cash.createPetty({
      kind: 'CASH_OUT',
      category: 'OFFICE_SUPPLIES',
      amount: 600000,
      reason: 'Mua giấy',
    });
    const request = http.expectOne({ method: 'POST', url: '/api/petty-cash' });
    expect(request.request.body.registerId).toBeUndefined();
    request.flush(
      {
        status: 422,
        title: 'x',
        code: 'PETTY_CASH_APPROVAL_REQUIRED',
        detail: 'Phiếu chi vượt hạn mức',
        approvalLimit: 500000,
      },
      { status: 422, statusText: 'Unprocessable' },
    );
    const refused = await creating;
    expect(refused.problem?.code).toBe('PETTY_CASH_APPROVAL_REQUIRED');
    expect(cash.dialog()).toBe('petty');

    const again = cash.createPetty({
      kind: 'CASH_OUT',
      category: 'OFFICE_SUPPLIES',
      amount: 600000,
      reason: 'Mua giấy',
      approver: { employeeId: 'NV1', password: 'x' },
    });
    http.expectOne({ method: 'POST', url: '/api/petty-cash' }).flush({
      pettyCashId: 'PC251220260001',
      kind: 'CASH_OUT',
      amount: 600000,
      sessionOpen: true,
    });
    expect((await again).slip?.pettyCashId).toBe('PC251220260001');
    expect(cash.pettyCreated()?.pettyCashId).toBe('PC251220260001');
    expect(cash.pettyVersion()).toBe(1);
    expect(
      texts()
        .join()
        .replace(/\u00a0/g, ' '),
    ).toContain('Đã lập phiếu chi PC251220260001: 600.000 ₫');
  });
});
