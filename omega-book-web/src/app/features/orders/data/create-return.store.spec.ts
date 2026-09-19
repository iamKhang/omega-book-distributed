import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import type { ReturnQuoteDto } from '../../../core/api/model';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { CreateReturnStore, QUOTE_DELAY, serverErrors } from './create-return.store';
import { returnLine, returnOrder, returnableBill } from './test-bills';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));
const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

function quote(partial: Partial<ReturnQuoteDto> = {}): ReturnQuoteDto {
  return { returnValue: 50000, exchangeValue: 0, refund: 50000, amountDue: 0, ...partial };
}

describe('CreateReturnStore', () => {
  let http: HttpTestingController;
  let store: InstanceType<typeof CreateReturnStore>;
  let messages: MessageService;
  const printer = { print: vi.fn() };

  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary} | ${m.detail ?? ''}`);

  beforeEach(() => {
    printer.print.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        CreateReturnStore,
        { provide: PdfPrinter, useValue: printer },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    store = TestBed.inject(CreateReturnStore);
  });

  afterEach(() => http.verify());

  async function loadBill(
    bill = returnableBill(),
    full: object = { orderId: 'HD001', paymentMethod: 'CASH' },
  ) {
    const found = store.findBill(' HD001 ');
    http.expectOne('/api/bills/HD001/returnable').flush(bill);
    http.expectOne('/api/bills/HD001').flush(full);
    await found;
  }

  /** Chọn trả 1 SP1 rồi chờ tính tiền. */
  async function selectAndQuote(result = quote()) {
    store.changeQuantity(0, 1);
    expect(store.quoting()).toBe(true);
    await wait(QUOTE_DELAY + 10);
    const request = http.expectOne('/api/returns/quote');
    request.flush(result);
    await flush();
    return request.request.body;
  }

  it('tìm hoá đơn: trống thì nhắc; hết hạn thì báo lí do, không sang bước 2', async () => {
    expect(await store.findBill('  ')).toBe(false);
    expect(added()).toContain('warn: Vui lòng nhập mã hóa đơn | ');
    await loadBill(
      returnableBill(undefined, {
        returnable: false,
        notReturnableReason: 'Hoá đơn đã quá 7 ngày',
      }),
    );
    expect(store.bill()?.orderId).toBe('HD001');
    expect(added()).toContain('warn: Hoá đơn đã quá 7 ngày | ');
    expect(store.reachable()).toBe(1);
    expect(store.go(2)).toBe(false);
  });

  it('không tải được hoá đơn: hiện lỗi', async () => {
    const found = store.findBill('HD404');
    http
      .expectOne('/api/bills/HD404/returnable')
      .flush(
        { status: 404, title: 'x', code: 'BILL_NOT_FOUND', detail: 'Không tìm thấy hoá đơn HD404' },
        { status: 404, statusText: 'x' },
      );
    http.expectOne('/api/bills/HD404').flush(null, { status: 404, statusText: 'x' });
    expect(await found).toBe(false);
    expect(store.loadError()).toBe('Không tìm thấy hoá đơn HD404');
  });

  it('trả hàng: tính tiền sau khi dừng thao tác, kiểm tra lí do và tài khoản, lập đơn', async () => {
    await loadBill();
    expect(store.reachable()).toBe(2);
    expect(store.go(2)).toBe(true);
    const body = await selectAndQuote();
    expect(body).toEqual({
      orderId: 'HD001',
      type: 'REFUND',
      lines: [{ productId: 'SP1', quantity: 1, restockQuantity: 1 }],
      exchangeItems: [],
    });
    expect(store.quoteFresh()).toBe(true);
    expect(store.refunding()).toBe(true);
    expect(store.reachable()).toBe(4);
    expect(store.go(4)).toBe(true);

    expect(await store.submit()).toBeNull();
    expect(store.errors()).toEqual({
      reason: 'Vui lòng nhập lí do đổi trả',
      bankName: 'Vui lòng nhập tên ngân hàng',
      accountNumber: 'Vui lòng nhập số tài khoản',
      accountHolder: 'Vui lòng nhập tên chủ tài khoản',
    });
    store.setField('reason', 'Sách rách bìa');
    expect(store.errors().reason).toBeUndefined();
    store.setField('bankName', 'Vietcombank');
    store.setField('accountNumber', '0123 456 789');
    store.setField('accountHolder', 'NGUYEN VAN A');
    const done = store.submit();
    const create = http.expectOne('/api/returns');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toMatchObject({
      orderId: 'HD001',
      type: 'REFUND',
      reason: 'Sách rách bìa',
      bankAccount: {
        bankName: 'Vietcombank',
        accountNumber: '0123456789',
        accountHolder: 'NGUYEN VAN A',
      },
    });
    create.flush(returnOrder());
    await flush();
    // Tải lại số lượng còn lại của hoá đơn, vẫn ở màn hình kết quả
    http
      .expectOne('/api/bills/HD001/returnable')
      .flush(returnableBill([returnLine('SP1', { returnedQuantity: 1, remainingQuantity: 1 })]));
    expect((await done)?.returnOrderId).toBe('DT001');
    await flush();
    expect(store.created()?.returnOrderId).toBe('DT001');
    expect(store.bill()?.lines?.[0].remainingQuantity).toBe(1);
    expect(store.reachable()).toBe(4);
    await store.print(store.created()!);
    expect(printer.print).toHaveBeenCalledWith('/api/returns/DT001/pdf');
  });

  it('kết quả tính tiền cũ về muộn bị bỏ; chưa khớp thì không lập đơn', async () => {
    await loadBill();
    store.changeQuantity(0, 1);
    await wait(QUOTE_DELAY + 10);
    const first = http.expectOne('/api/returns/quote');
    store.changeQuantity(0, 2); // đổi trong lúc chờ
    first.flush(quote());
    await flush();
    expect(store.quote()).toBeNull();
    expect(store.quoteFresh()).toBe(false);
    store.setField('reason', 'x');
    expect(await store.submit()).toBeNull();
    expect(added().at(-1)).toBe('warn: Đang tính tiền, vui lòng chờ | ');
    await wait(QUOTE_DELAY + 10);
    http.expectOne('/api/returns/quote').flush(quote({ refund: 100000, returnValue: 100000 }));
    await flush();
    expect(store.quoteFresh()).toBe(true);
    expect(store.quote()?.refund).toBe(100000);
  });

  it('đổi hàng sang sách đắt hơn: thêm hàng khách nhận, khách trả thêm, không cần tài khoản', async () => {
    await loadBill();
    await selectAndQuote();
    store.changeType('EXCHANGE');
    expect(store.type()).toBe('EXCHANGE');
    expect(store.quote()).toBeNull(); // chưa có hàng nhận: chưa tính được
    const adding = store.addExchange(' 8935 ', 1);
    const lookup = http.expectOne((r) => r.url === '/api/products/lookup');
    expect(lookup.request.params.get('code')).toBe('8935');
    lookup.flush({ productId: 'SP11020001', name: 'Sách có khuyến mãi' });
    await flush();
    const priced = http.expectOne('/api/returns/quote');
    expect(priced.request.body.exchangeItems).toEqual([{ productId: 'SP11020001', quantity: 1 }]);
    priced.flush(
      quote({ type: 'EXCHANGE', exchangeValue: 85000, refund: 0, amountDue: 35000 } as never),
    );
    expect(await adding).toBe(true);
    expect([...store.draft()!.exchange()]).toEqual([['SP11020001', 1]]);
    expect(store.quoteFresh()).toBe(true);
    expect(store.refunding()).toBe(false);
    store.setField('reason', 'Đổi sang sách khác');
    const done = store.submit();
    const create = http.expectOne('/api/returns');
    expect(create.request.body.bankAccount).toBeUndefined();
    expect(create.request.body.type).toBe('EXCHANGE');
    create.flush(returnOrder({ type: 'EXCHANGE', refund: 0, amountDue: 35000 }));
    await flush();
    http.expectOne('/api/bills/HD001/returnable').flush(returnableBill());
    expect((await done)?.amountDue).toBe(35000);
  });

  it('hoá đơn trả ví MoMo: không nhập tài khoản thì máy chủ hoàn về ví', async () => {
    await loadBill(returnableBill(), { orderId: 'HD001', paymentMethod: 'MOMO' });
    await selectAndQuote();
    expect(store.refundsToWallet()).toBe(true);
    store.setField('reason', 'Khách đổi ý');
    const done = store.submit();
    const create = http.expectOne('/api/returns');
    expect(create.request.body.bankAccount).toBeUndefined();
    create.flush(returnOrder());
    await flush();
    http.expectOne('/api/bills/HD001/returnable').flush(returnableBill());
    await done;
  });

  it('quầy khác vừa lập đơn trên hoá đơn: tải lại hoá đơn, xoá lựa chọn', async () => {
    await loadBill();
    await selectAndQuote();
    store.setField('reason', 'x');
    store.setField('bankName', 'VCB');
    store.setField('accountNumber', '123456');
    store.setField('accountHolder', 'A');
    const done = store.submit();
    http.expectOne('/api/returns').flush(
      {
        status: 409,
        title: 'x',
        code: 'RETURN_QUANTITY_EXCEEDED',
        detail: 'Vượt số lượng còn lại',
      },
      { status: 409, statusText: 'x' },
    );
    expect(await done).toBeNull();
    http.expectOne('/api/bills/HD001/returnable').flush(returnableBill());
    http.expectOne('/api/bills/HD001').flush({ orderId: 'HD001' });
    await flush();
    expect(added()).toContain('info: Đã tải lại hoá đơn HD001, vui lòng chọn lại hàng trả | ');
    expect(store.draft()?.selectedLines()).toEqual([]);
    expect(store.step()).toBe(1);
  });

  it('lỗi kiểm tra của máy chủ theo ô', () => {
    expect(
      serverErrors({
        fieldErrors: { reason: 'Quá dài', 'bankAccount.accountNumber': 'Sai số' },
      } as never),
    ).toEqual({ reason: 'Quá dài', accountNumber: 'Sai số' });
  });
});
