import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ConfirmationService, MessageService } from 'primeng/api';

import type { CustomerDto, QuoteResponse } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { DeviceService } from '../../../core/device/device.service';
import { accessOf, loginResponse } from '../../../core/testing';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { withCheckChar } from '../../../shared/utils/voucher-codes';
import { CheckoutStore } from './checkout.store';
import { snapshotKey } from './order-snapshot';
import { SalesStore } from './sales.store';

const CUSTOMER: CustomerDto = {
  customerId: 'KH199200001',
  name: 'Nguyễn Văn An',
  phoneNumber: '0901111111',
  defaultCustomer: false,
  score: 0,
};

function quote(quantity: number, extra: Partial<QuoteResponse> = {}): QuoteResponse {
  return {
    subTotal: 20000 * quantity,
    orderDiscount: 0,
    totalDue: 20000 * quantity,
    lines: [
      {
        productId: 'SP21010001',
        productName: 'Bút bi',
        quantity,
        unitPrice: 20000,
        unitDiscount: 0,
        lineTotal: 20000 * quantity,
      },
    ],
    availablePromotions: [],
    ...extra,
  } as QuoteResponse;
}

const settle = async () => {
  for (let i = 0; i < 6; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};

describe('SalesStore', () => {
  let http: HttpTestingController;
  let messages: ReturnType<typeof vi.fn>;
  let print: ReturnType<typeof vi.fn>;
  let sales: InstanceType<typeof SalesStore>;
  let checkout: InstanceType<typeof CheckoutStore>;

  beforeEach(async () => {
    sessionStorage.clear();
    print = vi.fn().mockResolvedValue(undefined);
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        ConfirmationService,
        SalesStore,
        CheckoutStore,
        { provide: PdfPrinter, useValue: { print } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = vi.spyOn(TestBed.inject(MessageService), 'add') as never;
    const auth = TestBed.inject(AuthService);
    auth.login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf({ ST001: ['SALE_CREATE'] })));
    const devices = TestBed.inject(DeviceService);
    const refreshed = devices.refresh();
    http.expectOne('/api/devices/current').flush({
      status: 'ACTIVE',
      openSessionId: 'CATEST0001',
      device: { deviceId: 'MQ1', registerId: 'ST001-Q1', registerName: 'Quầy 1', storeId: 'ST001' },
    });
    await refreshed;
    sales = TestBed.inject(SalesStore);
    checkout = TestBed.inject(CheckoutStore);
  });

  afterEach(() => {
    checkout.stopTimers();
    TestBed.resetTestingModule();
  });

  const texts = () => messages.mock.calls.map(([m]) => `${m.summary ?? ''} ${m.detail ?? ''}`);

  async function withCustomerAndPen(quantity = 1): Promise<void> {
    sales.lookupCustomer('0901111111');
    await settle();
    http
      .expectOne((r) => r.url === '/api/customers' && r.params.get('phone') === '0901111111')
      .flush(CUSTOMER);
    await settle();
    for (let i = 0; i < quantity; i++) {
      sales.addItem('sp21010001');
      await settle();
      const request = http.expectOne('/api/sales/quote');
      expect(request.request.body.items).toEqual([{ productId: 'SP21010001', quantity: i + 1 }]);
      request.flush(quote(i + 1));
      await settle();
    }
  }

  it('chưa có khách: không thêm sản phẩm, nhắc thêm khách như máy quầy', () => {
    sales.addItem('SP21010001');
    expect(texts().join()).toContain('Bạn phải thêm thông tin khách hàng trước tiên');
    expect(sales.focusRequest().target).toBe('phone');
    http.expectNone('/api/sales/quote');
  });

  it('thêm khách theo số điện thoại, quét mã hai lần thì tăng số lượng', async () => {
    await withCustomerAndPen(2);
    expect(sales.customer()?.customerId).toBe('KH199200001');
    expect(sales.itemCount()).toBe(2);
    expect(sales.totalDue()).toBe(40000);
    expect(texts().join()).toContain('Đã thêm khách hàng Nguyễn Văn An');
  });

  it('máy chủ từ chối số lượng (hết hàng): giữ giỏ cũ, báo lỗi', async () => {
    await withCustomerAndPen(1);
    const version = sales.quoteVersion();
    void sales.changeQuantity('SP21010001', 1, 'Bút bi', 500);
    await settle();
    http.expectOne('/api/sales/quote').flush(
      {
        status: 409,
        code: 'INSUFFICIENT_STOCK',
        title: 'Không đủ hàng',
        detail: 'Không đủ hàng',
        productId: 'SP21010001',
        available: 100,
      },
      { status: 409, statusText: 'Conflict' },
    );
    await settle();
    expect(sales.itemCount()).toBe(1);
    expect(sales.quoteVersion()).toBe(version);
  });

  it('voucher: chặn chuỗi dạng mã sản phẩm ngay ở máy; mã bị máy chủ từ chối thì báo lí do', async () => {
    await withCustomerAndPen(1);
    sales.setVoucherText('SP11020001');
    sales.applyVoucher();
    expect(texts().join()).toContain(
      'Chuỗi bắt đầu bằng SP và chữ số là mã sản phẩm, không phải mã voucher',
    );
    http.expectNone('/api/sales/quote');

    const code = withCheckChar('TET2345678');
    sales.setVoucherText(code);
    sales.applyVoucher();
    await settle();
    const request = http.expectOne('/api/sales/quote');
    expect(request.request.body.voucherCode).toBe(code);
    request.flush(
      {
        status: 422,
        code: 'VOUCHER_NOT_APPLICABLE',
        title: 'Không áp dụng được',
        detail: 'Mã đã hết hạn',
      },
      { status: 422, statusText: 'Unprocessable' },
    );
    await settle();
    expect(sales.voucherCode()).toBeNull();
    expect(texts().join()).toContain('Không áp dụng được mã voucher');
    expect(sales.focusRequest().target).toBe('voucher');
  });

  it('mã voucher gõ mà chưa áp dụng: không mở bảng thanh toán', async () => {
    await withCustomerAndPen(1);
    sales.setVoucherText('ABCD1234');
    sales.openCheckout();
    expect(checkout.open()).toBe(false);
    expect(texts().join()).toContain('Mã voucher trong ô chưa được áp dụng');
  });

  it('tiền mặt: gửi đúng giỏ và tiền khách đưa (không gửi quầy), in hoá đơn, làm mới đơn', async () => {
    await withCustomerAndPen(2);
    sales.openCheckout();
    expect(checkout.open()).toBe(true);
    expect(checkout.totalDue()).toBe(40000);
    checkout.addNote(3, 1); // 50.000
    checkout.submit();
    await settle();
    const request = http.expectOne('/api/sales/checkout');
    expect(request.request.body).toEqual({
      customerId: 'KH199200001',
      items: [{ productId: 'SP21010001', quantity: 2 }],
      paymentMethod: 'CASH',
      moneyGiven: 50000,
    });
    request.flush({ orderId: 'HD0001', totalDue: 40000, change: 10000, paymentMethod: 'CASH' });
    await settle();
    expect(print).toHaveBeenCalledWith('/api/bills/HD0001/pdf');
    expect(sales.lastBill()?.orderId).toBe('HD0001');
    expect(sales.isEmpty()).toBe(true);
    expect(sales.customer()).toBeNull();
    expect(checkout.open()).toBe(false);
    expect(texts().join()).toContain('Đã tạo thành công đơn hàng HD0001');
  });

  it('báo giá trên bảng đã cũ: không gửi thanh toán, báo tính lại', async () => {
    await withCustomerAndPen(1);
    sales.openCheckout();
    checkout.addNote(3, 1);
    // quét thêm ngay trước khi xác nhận: báo giá mới về sau khi bảng đã hiện số tiền cũ
    sales.addItem('SP21010001');
    checkout.submit();
    await settle();
    http.expectOne('/api/sales/quote').flush(quote(2));
    await settle();
    // bảng nhận báo giá mới: xoá tờ tiền đã chọn, báo kiểm tra lại; đơn chưa được gửi
    http.expectNone('/api/sales/checkout');
    expect(checkout.totalDue()).toBe(40000);
    expect(checkout.given()).toBeNull();
    expect(checkout.problem()).toBe(
      'Số tiền phải trả vừa thay đổi, kiểm tra lại với khách trước khi thanh toán',
    );
    expect(checkout.submitting()).toBe(false);
  });

  it('chưa mở ca: đóng bảng, hỏi mở ca', async () => {
    await withCustomerAndPen(1);
    sales.openCheckout();
    checkout.select('ATM');
    checkout.submit();
    await settle();
    http
      .expectOne('/api/sales/checkout')
      .flush(
        { status: 409, code: 'CASH_SESSION_REQUIRED', title: 'Chưa mở ca', detail: 'Chưa mở ca' },
        { status: 409, statusText: 'Conflict' },
      );
    await settle();
    expect(checkout.open()).toBe(false);
    http.match(() => true).forEach((r) => r.flush(null));
  });

  it('giữ đơn đang lập trong thẻ trình duyệt; tải lại trang thì báo giá lại', async () => {
    await withCustomerAndPen(2);
    TestBed.tick();
    const raw = sessionStorage.getItem(snapshotKey('NV120032023002'));
    expect(raw).not.toBeNull();
    expect(JSON.parse(raw!).items).toEqual([{ productId: 'SP21010001', quantity: 2 }]);

    // màn hình mới (như sau khi tải lại)
    const fresh = TestBed.runInInjectionContext(() => new SalesStore());
    fresh.restore();
    await settle();
    const request = http.expectOne('/api/sales/quote');
    expect(request.request.body.items).toEqual([{ productId: 'SP21010001', quantity: 2 }]);
    request.flush(quote(2));
    await settle();
    expect(fresh.customer()?.customerId).toBe('KH199200001');
    expect(fresh.itemCount()).toBe(2);
  });
});
