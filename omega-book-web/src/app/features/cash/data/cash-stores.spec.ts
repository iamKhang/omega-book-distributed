import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';

import type { Permission } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { accessOf, loginResponse } from '../../../core/testing';
import { NO_DOC_FILTERS } from '../../../shared/utils/doc-query';
import { CashSessionsStore, PENDING_REVIEW, sessionParams } from './cash-sessions.store';
import { DayCloseStore } from './day-close.store';
import { PaymentsStore, paymentParams } from './payments.store';

const flush = async () => {
  for (let i = 0; i < 5; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length > 0 ? 1 : 0,
});

describe('Ca, kết toán, đối soát (stores)', () => {
  let http: HttpTestingController;
  let messages: MessageService;
  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary}${m.detail ? ' | ' + m.detail : ''}`);

  function setup(stores: Record<string, Permission[]>) {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        CashSessionsStore,
        DayCloseStore,
        PaymentsStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores)));
  }

  afterEach(() => http?.verify());

  it('lọc ca: "Chờ quản lý xác nhận" là pendingReview, không phải trạng thái', () => {
    expect(sessionParams({ ...NO_DOC_FILTERS, status: PENDING_REVIEW }, 0, 50)).toEqual({
      page: 0,
      size: 50,
      pendingReview: true,
    });
    expect(sessionParams({ ...NO_DOC_FILTERS, status: 'OPEN', storeId: 'ST001' }, 1, 20)).toEqual({
      page: 1,
      size: 20,
      status: 'OPEN',
      storeId: 'ST001',
    });
    expect(
      paymentParams(
        { ...NO_DOC_FILTERS, provider: 'MOMO', issuesOnly: true, status: 'PAID' },
        0,
        50,
      ),
    ).toEqual({ page: 0, size: 50, provider: 'MOMO', issuesOnly: true, status: 'PAID' });
  });

  it('kết ca hộ: đọc lại ca; đã kết ở máy khác thì báo, không mở hộp thoại', async () => {
    setup({ ST001: ['CASH_VIEW', 'CASH_MANAGE'] });
    const store = TestBed.inject(CashSessionsStore);
    const cash = TestBed.inject(CashRegisterStore);
    const open = { sessionId: 'CA0007', storeId: 'ST001', status: 'OPEN' } as never;
    expect(store.canClose(open)).toBe(true);
    const done = store.startClose(open);
    http
      .expectOne('/api/cash-sessions/CA0007')
      .flush({ sessionId: 'CA0007', storeId: 'ST001', status: 'CLOSED' });
    await flush();
    http.expectOne((r) => r.url === '/api/cash-sessions').flush(page([]));
    await done;
    expect(cash.dialog()).toBeNull();
    expect(added()).toContain('info: Ca CA0007 đã được kết');
  });

  it('kết ca hộ ca đang mở: mở hộp thoại kết ca của khung cho đúng ca đó', async () => {
    setup({ ST001: ['CASH_VIEW', 'CASH_MANAGE'] });
    const store = TestBed.inject(CashSessionsStore);
    const cash = TestBed.inject(CashRegisterStore);
    const open = { sessionId: 'CA0007', storeId: 'ST001', status: 'OPEN' };
    const done = store.startClose(open as never);
    http.expectOne('/api/cash-sessions/CA0007').flush(open);
    await flush();
    http.expectOne('/api/cash-settings/ST001').flush({ openingFloat: 500000 });
    await done;
    expect(cash.dialog()).toBe('close');
    expect(cash.closing()?.sessionId).toBe('CA0007');
    expect(cash.closingMine()).toBe(false);
  });

  it('không có quyền quản lý: không kết hộ, không xác nhận', () => {
    setup({ ST001: ['CASH_VIEW'] });
    const store = TestBed.inject(CashSessionsStore);
    const s = {
      sessionId: 'CA1',
      storeId: 'ST001',
      status: 'CLOSED',
      variance: -10000,
      needsReview: true,
      explanation: 'x',
      openedById: 'NV1',
    } as never;
    expect(store.canReview(s)).toBe(false);
    expect(store.canExplain(s)).toBe(false);
    expect(store.canClose({ ...(s as object), status: 'OPEN' } as never)).toBe(false);
  });

  it('chốt sổ ngày: báo phiếu vừa lập, mở chi tiết; lỗi thì đọc lại số liệu', async () => {
    setup({ ST001: ['CASH_VIEW', 'CASH_MANAGE'] });
    const store = TestBed.inject(DayCloseStore);
    const done = store.create({ storeId: 'ST001', businessDate: '2026-12-21', atmSettlement: 0 });
    http
      .expectOne({ method: 'POST', url: '/api/day-closes' })
      .flush({ dayCloseId: 'KT0001', businessDate: '2026-12-21', storeId: 'ST001' });
    const saved = (await done)!;
    expect(saved.dayCloseId).toBe('KT0001');
    expect(added()).toContain('success: Đã kết toán ngày 21/12/2026 (KT0001)');
    const shown = store.showCreated(saved);
    http.expectOne((r) => r.url === '/api/day-closes' && r.method === 'GET').flush(page([]));
    await shown;
    expect(store.detail.selectedId()).toBe('KT0001');

    const again = store.create({ storeId: 'ST001', businessDate: '2026-12-21', atmSettlement: 0 });
    http.expectOne({ method: 'POST', url: '/api/day-closes' }).flush(
      {
        status: 409,
        title: 'Conflict',
        code: 'DAY_ALREADY_CLOSED',
        detail: 'Ngày 21/12/2026 đã kết toán',
      },
      { status: 409, statusText: 'Conflict' },
    );
    expect(await again).toBeNull();
    expect(added()).toContain('error: Không kết toán được | Ngày 21/12/2026 đã kết toán');
  });

  it('đánh dấu đã xử lí giao dịch', async () => {
    setup({ ST001: ['PAYMENT_RECONCILE'] });
    const store = TestBed.inject(PaymentsStore);
    const done = store.resolve('TT0001', 'Đã kiểm sao kê');
    const request = http.expectOne({
      method: 'POST',
      url: '/api/payment-transactions/TT0001/resolve',
    });
    expect(request.request.body).toEqual({ note: 'Đã kiểm sao kê' });
    request.flush({ transaction: { attemptId: 'TT0001', resolvedAt: '2026-12-22T10:00:00' } });
    await flush();
    http.match((r) => r.url === '/api/payment-transactions').forEach((r) => r.flush(page([])));
    await done;
    expect(added()).toContain('success: Đã đánh dấu đã xử lí giao dịch TT0001');
  });
});
