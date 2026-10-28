import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { AccessService } from '../../../core/access/access.service';
import type { Permission } from '../../../core/api/model';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { CustomerHistoryStore, HISTORY_PAGE_SIZE } from './customer-history.store';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));
const page = (content: unknown[], total = content.length) => ({
  content,
  page: 0,
  size: HISTORY_PAGE_SIZE,
  totalElements: total,
  totalPages: total === 0 ? 0 : 1,
});
const summary = (billCount: number) => ({
  customerId: 'KH199200001',
  billCount,
  totalSpent: billCount * 100_000,
  averageBill: 100_000,
  itemCount: billCount * 2,
  returnCount: 0,
  pendingReturnCount: 0,
  refunded: 0,
  netSpent: billCount * 100_000,
  topProducts: [
    { productId: 'SP21010001', name: 'Bút bi', quantity: 4, amount: 80_000, billCount: 2 },
  ],
});
const bill = { orderId: 'HD001', itemCount: 2, lineCount: 1, totalDue: 40_000, returnCount: 1 };

describe('CustomerHistoryStore', () => {
  let http: HttpTestingController;
  let store: InstanceType<typeof CustomerHistoryStore>;
  let permissions: Permission[];
  const print = vi.fn();

  function setUp(granted: Permission[]): void {
    permissions = granted;
    print.mockReset().mockResolvedValue(undefined);
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        CustomerHistoryStore,
        { provide: PdfPrinter, useValue: { print } },
        {
          provide: AccessService,
          useValue: { can: (p: Permission) => permissions.includes(p) },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    store = TestBed.inject(CustomerHistoryStore);
  }

  afterEach(() => {
    http.verify();
    TestBed.resetTestingModule();
  });

  it('tải khách, tóm tắt, hoá đơn, đổi trả; đổi khoảng ngày thì tải lại với from/to', async () => {
    setUp(['BILL_VIEW', 'RETURN_VIEW']);
    const loaded = store.load(' kh199200001 ');
    http
      .expectOne('/api/customers/KH199200001')
      .flush({ customerId: 'KH199200001', name: 'Khách Hạng Bạc', score: 1500 });
    const first = http.expectOne((r) => r.url === '/api/customers/KH199200001/history-summary');
    expect(first.request.params.keys()).toEqual([]);
    first.flush(summary(2));
    const bills = http.expectOne((r) => r.url === '/api/customers/KH199200001/bills');
    expect(bills.request.params.get('size')).toBe(String(HISTORY_PAGE_SIZE));
    expect(bills.request.params.get('from')).toBeNull();
    bills.flush(page([bill]));
    http.expectOne((r) => r.url === '/api/customers/KH199200001/returns').flush(page([]));
    await loaded;
    await flush();

    expect(store.customer()?.name).toBe('Khách Hạng Bạc');
    expect(store.tiles()[1].value).toBe('2');
    expect(store.topProducts()[0].name).toBe('Bút bi');
    expect(store.bills.items()).toHaveLength(1);
    expect(store.returns.result()?.totalElements).toBe(0);

    const ranged = store.setRange({ from: '2026-12-01', to: '2026-12-31' });
    const again = http.expectOne((r) => r.url === '/api/customers/KH199200001/history-summary');
    expect(again.request.params.get('from')).toBe('2026-12-01');
    expect(again.request.params.get('to')).toBe('2026-12-31');
    again.flush(summary(1));
    const billsAgain = http.expectOne((r) => r.url === '/api/customers/KH199200001/bills');
    expect(billsAgain.request.params.get('from')).toBe('2026-12-01');
    expect(billsAgain.request.params.get('page')).toBe('0');
    billsAgain.flush(page([]));
    const returnsAgain = http.expectOne((r) => r.url === '/api/customers/KH199200001/returns');
    expect(returnsAgain.request.params.get('to')).toBe('2026-12-31');
    returnsAgain.flush(page([]));
    await ranged;
    await flush();
    expect(store.summary()?.billCount).toBe(1);
    expect(store.bills.items()).toEqual([]);
  });

  it('chỉ có RETURN_VIEW: không gọi tóm tắt và hoá đơn', async () => {
    setUp(['RETURN_VIEW']);
    const loaded = store.load('KH199200001');
    http.expectOne('/api/customers/KH199200001').flush({ customerId: 'KH199200001' });
    http.expectOne((r) => r.url === '/api/customers/KH199200001/returns').flush(page([]));
    http.expectNone((r) => r.url.endsWith('/history-summary') || r.url.endsWith('/bills'));
    await loaded;
    expect(store.canBills()).toBe(false);
    expect(store.summary()).toBeNull();
  });

  it('mở hoá đơn trong ngăn kéo, in lại PDF; lỗi tải hoá đơn hiện trong ngăn kéo', async () => {
    setUp(['BILL_VIEW']);
    const opened = store.openBill(bill);
    expect(store.billOpen()).toBe(true);
    expect(store.bill()).toBeNull();
    http.expectOne('/api/bills/HD001').flush({ orderId: 'HD001', totalDue: 40_000 });
    await opened;
    expect(store.bill()?.orderId).toBe('HD001');
    expect(store.billRow()?.returnCount).toBe(1);

    await store.print('HD001');
    expect(print).toHaveBeenCalledWith('/api/bills/HD001/pdf');
    expect(store.printing()).toBe(false);

    const missing = store.openBill({ orderId: 'HD404', returnCount: 0 });
    http.expectOne('/api/bills/HD404').flush(
      {
        status: 404,
        code: 'BILL_NOT_FOUND',
        title: 'Không tìm thấy',
        detail: 'Không tìm thấy hóa đơn HD404',
      },
      { status: 404, statusText: 'Not Found' },
    );
    await missing;
    expect(store.bill()).toBeNull();
    expect(store.billError()).toContain('HD404');
    store.closeBill();
    expect(store.billOpen()).toBe(false);
  });
});
