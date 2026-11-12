import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import type { BillDto, CheckoutRequest, PaymentAttemptDto } from '../../../core/api/model';
import {
  CHECKOUT_CLOCK,
  CheckoutListener,
  CheckoutStore,
  PAYMENT_POLL_MS,
  countdownText,
  gatewayStatusText,
} from './checkout.store';

const REQUEST: CheckoutRequest = {
  customerId: 'KH000000000',
  items: [{ productId: 'SP21010001', quantity: 2 }],
  paymentMethod: 'PAYOS',
};

function attempt(partial: Partial<PaymentAttemptDto> = {}): PaymentAttemptDto {
  return {
    attemptId: 'TT0001',
    provider: 'PAYOS',
    status: 'PENDING',
    amount: 40000,
    description: 'OB TT0001',
    qrCode: '000201010212',
    secondsLeft: 300,
    sandbox: true,
    ...partial,
  } as PaymentAttemptDto;
}

describe('CheckoutStore', () => {
  let http: HttpTestingController;
  let now: number;
  let listener: { [K in keyof CheckoutListener]: ReturnType<typeof vi.fn> };
  let store: InstanceType<typeof CheckoutStore>;

  beforeEach(() => {
    vi.useFakeTimers();
    now = 1_000_000;
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        CheckoutStore,
        { provide: PAYMENT_POLL_MS, useValue: 100 },
        { provide: CHECKOUT_CLOCK, useValue: () => now },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    store = TestBed.inject(CheckoutStore);
    listener = { confirm: vi.fn(), paid: vi.fn(), failed: vi.fn(), attemptChanged: vi.fn() };
    store.connect(listener as unknown as CheckoutListener);
    store.setProviders([
      { method: 'PAYOS', enabled: true },
      { method: 'MOMO', enabled: false },
    ] as never);
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.useRealTimers();
  });

  it('tiền mặt: đếm tờ, tiền thối và cách thối; thiếu tiền thì báo như máy quầy', () => {
    store.openPanel(135000, 1, []);
    store.submit();
    expect(store.problem()).toBe('Vui lòng nhập số tiền khách đã đưa');
    expect(listener.confirm).not.toHaveBeenCalled();

    store.addNote(1, 1); // 200.000
    expect(store.given()).toBe(200000);
    expect(store.changeText().replace(/\u00a0/g, ' ')).toBe('65.000 ₫');
    expect(store.changeNotes()).toBe('Thối: 1 × 50.000, 1 × 10.000, 1 × 5.000');
    store.addNote(1, -1);
    store.addNote(2, 1); // 100.000
    expect(store.changeLabel()).toBe('Khách còn thiếu');
    store.submit();
    expect(store.problem()).toContain('Tiền khách đưa ít hơn số tiền cần thanh toán');
    store.addNote(3, 1); // + 50.000
    store.submit();
    expect(listener.confirm).toHaveBeenCalledWith('CASH', 150000);
    expect(store.submitting()).toBe(true);
  });

  it('ẩn cổng đang tắt; chọn MoMo khi tắt thì bỏ qua', () => {
    expect(store.offers()).toEqual({ CASH: true, ATM: true, PAYOS: true, MOMO: false });
    store.openPanel(40000, 1, []);
    store.select('MOMO');
    expect(store.method()).toBe('CASH');
    store.select('PAYOS');
    expect(store.method()).toBe('PAYOS');
    expect(store.confirmText()).toBe('Tạo mã QR');
  });

  it('số tiền phải trả đổi khi bảng mở: xoá tờ tiền, báo kiểm tra lại', () => {
    store.openPanel(40000, 1, []);
    store.addNote(2, 1);
    store.update(40000, 2, []);
    expect(store.given()).toBe(100000);
    store.update(60000, 3, []);
    expect(store.given()).toBeNull();
    expect(store.problem()).toBe(
      'Số tiền phải trả vừa thay đổi, kiểm tra lại với khách trước khi thanh toán',
    );
  });

  it('PayOS: tạo mã, đếm ngược theo secondsLeft, hỏi trạng thái mỗi kì, trả xong thì báo paid', async () => {
    store.openPanel(40000, 1, []);
    store.select('PAYOS');
    store.submit();
    expect(listener.confirm).toHaveBeenCalledWith('PAYOS', null);
    const created = store.create(REQUEST);
    http.expectOne({ method: 'POST', url: '/api/payment-attempts' }).flush(attempt());
    await created;
    expect(store.pending()).toBe(true);
    expect(store.locked()).toBe(true);
    expect(store.countdown()).toBe('Mã hết hạn sau 05:00');
    expect(listener.attemptChanged).toHaveBeenCalledWith('TT0001');

    now += 61_000;
    vi.advanceTimersByTime(1000);
    expect(store.countdown()).toBe('Mã hết hạn sau 03:59');

    // mỗi kì hỏi một lần; đang chờ thì giữ nguyên
    http.match('/api/payment-attempts/TT0001').forEach((r) => r.flush(attempt()));
    await Promise.resolve();
    vi.advanceTimersByTime(100);
    const bill = { orderId: 'HD0001', totalDue: 40000 } as BillDto;
    http.expectOne('/api/payment-attempts/TT0001').flush(attempt({ status: 'PAID', bill }));
    await Promise.resolve();
    await Promise.resolve();
    expect(listener.paid).toHaveBeenCalledWith(bill, false);
    expect(listener.attemptChanged).toHaveBeenLastCalledWith(null);
    vi.advanceTimersByTime(500);
    http.expectNone('/api/payment-attempts/TT0001');
  });

  it('mất kết nối khi hỏi trạng thái: báo đang thử lại, không thu tiền khác', async () => {
    store.openPanel(40000, 1, []);
    store.select('PAYOS');
    const created = store.create(REQUEST);
    http.expectOne('/api/payment-attempts').flush(attempt());
    await created;
    vi.advanceTimersByTime(100);
    http.expectOne('/api/payment-attempts/TT0001').error(new ProgressEvent('error'), { status: 0 });
    await Promise.resolve();
    await Promise.resolve();
    expect(store.statusText()).toContain('Mất kết nối, đang thử lại');
  });

  it('cổng lỗi khi tạo mã: báo trên bảng, không gọi failed', async () => {
    store.openPanel(40000, 1, []);
    store.select('PAYOS');
    const created = store.create(REQUEST);
    http.expectOne('/api/payment-attempts').flush(
      {
        status: 502,
        code: 'PAYMENT_GATEWAY_ERROR',
        title: 'Lỗi cổng',
        detail: 'PayOS không trả lời',
      },
      { status: 502, statusText: 'Bad Gateway' },
    );
    await created;
    expect(store.problem()).toContain('Không tạo được mã thanh toán');
    expect(listener.failed).not.toHaveBeenCalled();
    expect(store.submitting()).toBe(false);
  });

  it('huỷ mã khi đóng bảng; khách đã trả đúng lúc đó vẫn hoàn tất đơn', async () => {
    store.openPanel(40000, 1, []);
    store.select('PAYOS');
    const created = store.create(REQUEST);
    http.expectOne('/api/payment-attempts').flush(attempt());
    await created;
    const closing = store.close();
    const cancel = http.expectOne('/api/payment-attempts/TT0001/cancel');
    expect(cancel.request.body).toEqual({ reason: 'Thu ngân huỷ mã' });
    const bill = { orderId: 'HD0002' } as BillDto;
    cancel.flush(attempt({ status: 'PAID', bill }));
    await closing;
    expect(listener.paid).toHaveBeenCalledWith(bill, false);
  });

  it('tạo lại mã: huỷ mã cũ rồi tạo mã mới cho cùng đơn', async () => {
    store.openPanel(40000, 1, []);
    store.select('PAYOS');
    const created = store.create(REQUEST);
    http.expectOne('/api/payment-attempts').flush(attempt());
    await created;
    const again = store.regenerate();
    http
      .expectOne('/api/payment-attempts/TT0001/cancel')
      .flush(attempt({ status: 'CANCELLED', secondsLeft: 0 }));
    await Promise.resolve();
    await Promise.resolve();
    const start = http.expectOne({ method: 'POST', url: '/api/payment-attempts' });
    expect(start.request.body).toEqual(REQUEST);
    start.flush(attempt({ attemptId: 'TT0002' }));
    await again;
    expect(store.attempt()?.attemptId).toBe('TT0002');
  });

  it('xác nhận tay: dừng hỏi trạng thái khi hộp thoại mở, trả lỗi để hộp thoại hiện', async () => {
    store.openPanel(40000, 1, []);
    store.select('PAYOS');
    const created = store.create(REQUEST);
    http.expectOne('/api/payment-attempts').flush(attempt());
    await created;
    store.openManual();
    expect(store.manualOpen()).toBe(true);
    vi.advanceTimersByTime(500);
    http.expectNone('/api/payment-attempts/TT0001');
    const confirming = store.manualConfirm({ note: 'đã thấy tiền' });
    http.expectOne('/api/payment-attempts/TT0001/manual-confirm').flush(
      {
        status: 403,
        code: 'ACCESS_DENIED',
        title: 'Không có quyền',
        detail: 'Cần quản lí xác nhận',
      },
      { status: 403, statusText: 'Forbidden' },
    );
    const problem = await confirming;
    expect(problem?.status).toBe(403);
    expect(store.manualOpen()).toBe(true);
  });

  it('chữ trạng thái và đếm ngược như GatewayPane', () => {
    expect(countdownText(65)).toBe('Mã hết hạn sau 01:05');
    expect(countdownText(0)).toBe('Mã sắp hết hạn, đang kiểm tra lần cuối…');
    expect(gatewayStatusText(attempt({ status: 'EXPIRED' }), 'PAYOS')).toContain('Alt+R');
    expect(gatewayStatusText(attempt({ status: 'PAID', bill: undefined }), 'PAYOS')).toContain(
      'Đối soát thanh toán (mã TT0001)',
    );
  });
});
