import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { ReturnsStore, approvable, deviceError } from './returns.store';
import { returnOrder } from './test-bills';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: 1,
});

describe('ReturnsStore', () => {
  let http: HttpTestingController;
  let store: InstanceType<typeof ReturnsStore>;
  let messages: MessageService;
  const printer = { print: vi.fn() };
  const cash = { refresh: vi.fn() };

  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary} | ${m.detail ?? ''}`);

  beforeEach(async () => {
    printer.print.mockReset();
    cash.refresh.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        ReturnsStore,
        { provide: PdfPrinter, useValue: printer },
        { provide: CashRegisterStore, useValue: cash },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    store = TestBed.inject(ReturnsStore);
    void store.list.searchNow();
    http
      .expectOne((r) => r.url === '/api/returns' && r.params.get('page') === '0')
      .flush(page([{ returnOrderId: 'DT001', refund: 50000, amountDue: 0, legacy: false }]));
    await flush();
  });

  afterEach(() => http.verify());

  async function openPending(partial = {}) {
    void store.open({ returnOrderId: 'DT001' } as never);
    http.expectOne('/api/returns/DT001').flush(returnOrder(partial));
    await flush();
  }

  it('lọc theo loại, trạng thái, ngày lập', async () => {
    void store.list.setFilters({ status: 'PENDING', from: '2026-12-22', to: '2026-12-22' });
    const request = http.expectOne((r) => r.url === '/api/returns');
    expect(request.request.params.get('status')).toBe('PENDING');
    expect(request.request.params.get('from')).toBe('2026-12-22');
    expect(request.request.params.get('to')).toBe('2026-12-22');
    request.flush(page([]));
    await flush();
    expect(store.list.items()).toEqual([]);
  });

  it('xác nhận đơn trả hàng: không gửi hình thức trả, tải lại danh sách', async () => {
    await openPending();
    expect(store.selected()?.returnOrderId).toBe('DT001');
    store.showApprove(store.selected()!);
    expect(cash.refresh).not.toHaveBeenCalled();
    const done = store.approve('CASH');
    const request = http.expectOne('/api/returns/DT001/approve');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({});
    request.flush(returnOrder({ status: 'APPROVED', refundStatus: 'PENDING' }));
    await flush();
    http.expectOne((r) => r.url === '/api/returns').flush(page([]));
    expect((await done)?.status).toBe('APPROVED');
    expect(store.selected()?.status).toBe('APPROVED');
    expect(store.approving()).toBeNull();
    expect(added()).toContain('success: Đã xác nhận đơn DT001 | ');
  });

  it('đơn khách trả thêm: gửi tiền mặt/ATM; quầy chưa mở ca thì báo kèm gợi ý và tải lại', async () => {
    await openPending({ type: 'EXCHANGE', refund: 0, amountDue: 35000 });
    store.showApprove(store.selected()!);
    expect(cash.refresh).toHaveBeenCalledTimes(1);
    const done = store.approve('ATM');
    const request = http.expectOne('/api/returns/DT001/approve');
    expect(request.request.body).toEqual({ paymentMethod: 'ATM' });
    request.flush(
      {
        status: 409,
        code: 'CASH_SESSION_REQUIRED',
        title: 'Chưa mở ca',
        detail: 'Quầy 1 chưa mở ca',
      },
      { status: 409, statusText: 'Conflict' },
    );
    await flush();
    http.expectOne('/api/returns/DT001').flush(returnOrder({ amountDue: 35000 }));
    await flush();
    http.expectOne((r) => r.url === '/api/returns').flush(page([]));
    expect(await done).toBeNull();
    expect(cash.refresh).toHaveBeenCalledTimes(2);
    expect(added().at(-1)).toContain('Không thể xác nhận đơn');
    expect(added().at(-1)).toContain('mở ca ở thanh ca trên cùng');
  });

  it('máy chưa đăng kí quầy: báo như thanh toán', async () => {
    await openPending({ type: 'EXCHANGE', refund: 0, amountDue: 35000 });
    store.showApprove(store.selected()!);
    const done = store.approve('CASH');
    http.expectOne('/api/returns/DT001/approve').flush(
      {
        status: 422,
        title: 'x',
        code: 'DEVICE_NOT_REGISTERED',
        detail: 'Máy này chưa được đăng kí làm máy quầy',
      },
      { status: 422, statusText: 'x' },
    );
    await flush();
    http.expectOne('/api/returns/DT001').flush(returnOrder());
    await flush();
    http.expectOne((r) => r.url === '/api/returns').flush(page([]));
    await done;
    expect(added().at(-1)).toBe(
      'warn: Máy này chưa thu tiền được | Máy này chưa được đăng kí làm máy quầy',
    );
  });

  it('từ chối, in phiếu; đơn hệ thống cũ chỉ từ chối được', async () => {
    await openPending({ legacy: true });
    expect(approvable(store.selected())).toBe(false);
    store.showApprove(store.selected()!);
    expect(store.approving()).toBeNull();
    const done = store.reject(store.selected()!);
    http.expectOne('/api/returns/DT001/reject').flush(returnOrder({ status: 'REJECTED' }));
    await flush();
    http.expectOne((r) => r.url === '/api/returns').flush(page([]));
    expect((await done)?.status).toBe('REJECTED');
    expect(added()).toContain('success: Đã từ chối đơn DT001 | ');
    await store.print(store.selected()!);
    expect(printer.print).toHaveBeenCalledWith('/api/returns/DT001/pdf');
  });

  it('nhận ra lỗi máy quầy', () => {
    expect(deviceError({ code: 'DEVICE_REVOKED' } as never)).toBe(true);
    expect(deviceError({ code: 'DEVICE_REGISTER_MISMATCH' } as never)).toBe(true);
    expect(deviceError({ code: 'RETURN_NOT_PENDING' } as never)).toBe(false);
  });
});
