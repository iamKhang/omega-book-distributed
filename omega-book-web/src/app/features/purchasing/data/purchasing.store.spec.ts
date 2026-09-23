import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { AuthService } from '../../../core/auth/auth.service';
import { accessOf, loginResponse } from '../../../core/testing';
import { GoodsReceiptsStore } from './goods-receipts.store';
import { PayablesStore } from './payables.store';
import { PurchaseOrdersStore, remaining } from './purchase-orders.store';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length > 0 ? 1 : 0,
});

const order = (extra: Record<string, unknown> = {}) => ({
  purchaseOrderId: 'PO001',
  status: 'DRAFT',
  storeId: 'ST001',
  supplierName: 'Kim Đồng',
  total: 140000,
  receivedValue: 0,
  lines: [
    {
      productId: 'A',
      quantity: 5,
      receivedQuantity: 2,
      remainingQuantity: 3,
      unitCost: 1000,
      price: 0,
      lineTotal: 0,
    },
  ],
  receipts: [],
  ...extra,
});

describe('Nhập hàng (stores)', () => {
  let http: HttpTestingController;
  let messages: MessageService;
  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary}${m.detail ? ' | ' + m.detail : ''}`);

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        PurchaseOrdersStore,
        GoodsReceiptsStore,
        PayablesStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(
      loginResponse(
        accessOf({
          ST001: ['PURCHASE_ORDER_VIEW', 'PURCHASE_ORDER_MANAGE', 'GOODS_RECEIPT_CREATE'],
        }),
      ),
    );
  });

  afterEach(() => http.verify());

  describe('PurchaseOrdersStore', () => {
    let store: InstanceType<typeof PurchaseOrdersStore>;

    beforeEach(async () => {
      store = TestBed.inject(PurchaseOrdersStore);
      void store.list.searchNow();
      http.expectOne((r) => r.url === '/api/purchase-orders').flush(page([order()]));
      await flush();
    });

    it('lọc theo trạng thái, nhà cung cấp, cửa hàng', async () => {
      void store.list.setFilters({ status: 'ORDERED', supplierId: 'NCC0001', storeId: 'ST001' });
      const request = http.expectOne((r) => r.url === '/api/purchase-orders');
      expect(request.request.params.get('status')).toBe('ORDERED');
      expect(request.request.params.get('supplierId')).toBe('NCC0001');
      expect(request.request.params.get('storeId')).toBe('ST001');
      request.flush(page([]));
      await flush();
    });

    it('đơn của cửa hàng mình mới thao tác được; huỷ khi chưa nhận lần nào', () => {
      expect(store.mine(order() as never)).toBe(true);
      expect(store.mine(order({ storeId: 'ST002' }) as never)).toBe(false);
      expect(store.cancellable(order({ status: 'ORDERED' }) as never)).toBe(true);
      expect(
        store.cancellable(order({ status: 'ORDERED', receipts: [{ receiptId: 'PN1' }] }) as never),
      ).toBe(false);
      expect(remaining(order() as never)).toEqual({ left: 3, ordered: 5 });
    });

    it('lập đơn khi chưa có nhà cung cấp: báo, không mở hộp thoại', async () => {
      const done = store.startCreate();
      http.expectOne((r) => r.url === '/api/suppliers').flush([]);
      await done;
      expect(store.editor()).toBeNull();
      expect(added()).toContain('warn: Chưa có nhà cung cấp nào, hãy thêm nhà cung cấp trước');
    });

    it('sửa nháp đã được đặt ở máy khác: báo, hiện trạng thái mới', async () => {
      void store.detail.show('PO001');
      http.expectOne('/api/purchase-orders/PO001').flush(order());
      await flush();
      const done = store.startEdit(store.detail.selected()!);
      http.expectOne((r) => r.url === '/api/suppliers').flush([{ supplierId: 'NCC0001' }]);
      http.expectOne('/api/purchase-orders/PO001').flush(order({ status: 'ORDERED' }));
      await done;
      http.expectOne((r) => r.url === '/api/purchase-orders').flush(page([]));
      expect(store.editor()).toBeNull();
      expect(store.detail.selected()?.status).toBe('ORDERED');
      expect(added()).toContain('warn: Đơn PO001 không còn là nháp (Đã đặt), không sửa được nữa');
    });

    it('đặt hàng: báo, hiện đơn mới, tải lại danh sách; lỗi thì báo kèm tiền tố', async () => {
      void store.detail.show('PO001');
      http.expectOne('/api/purchase-orders/PO001').flush(order());
      await flush();
      const placed = store.place(store.detail.selected()! as never);
      const request = http.expectOne('/api/purchase-orders/PO001/place');
      expect(request.request.method).toBe('POST');
      request.flush(order({ status: 'ORDERED' }));
      await placed;
      http.expectOne((r) => r.url === '/api/purchase-orders').flush(page([]));
      expect(store.detail.selected()?.status).toBe('ORDERED');
      expect(added()).toContain('success: Đã đặt hàng PO001');

      const closed = store.close(store.detail.selected()! as never, 'NCC hết hàng');
      const close = http.expectOne('/api/purchase-orders/PO001/close');
      expect(close.request.body).toEqual({ reason: 'NCC hết hàng' });
      close.flush(
        { status: 409, title: 'Conflict', detail: 'Đơn chưa nhận hàng', code: 'INVALID_STATE' },
        { status: 409, statusText: 'Conflict' },
      );
      await closed;
      http.expectOne('/api/purchase-orders/PO001').flush(order({ status: 'ORDERED' }));
      http.expectOne((r) => r.url === '/api/purchase-orders').flush(page([]));
      expect(added()).toContain('error: Không đóng được đơn | Đơn chưa nhận hàng');
    });

    it('nhận hàng: đơn đã nhận đủ thì báo, không mở bảng', async () => {
      const started = store.startReceive(order({ status: 'RECEIVING' }) as never);
      http.expectOne('/api/purchase-orders/PO001').flush(
        order({
          status: 'RECEIVING',
          lines: [{ productId: 'A', quantity: 2, receivedQuantity: 2, remainingQuantity: 0 }],
        }),
      );
      await started;
      expect(store.receive.order()).toBeNull();
      expect(added()).toContain('warn: Nhận hàng | Đơn PO001 đã nhận đủ hàng');
    });
  });

  describe('GoodsReceiptsStore', () => {
    it('chọn đơn chờ giao của cửa hàng mình, đặt sớm nhất ở trên', async () => {
      const store = TestBed.inject(GoodsReceiptsStore);
      const chosen = store.chooseOrder();
      const ordered = http.expectOne(
        (r) => r.url === '/api/purchase-orders' && r.params.get('status') === 'ORDERED',
      );
      expect(ordered.request.params.get('storeId')).toBe('ST001');
      ordered.flush(page([order({ purchaseOrderId: 'PO2', orderedAt: '2026-12-05T08:00:00' })]));
      http
        .expectOne(
          (r) => r.url === '/api/purchase-orders' && r.params.get('status') === 'RECEIVING',
        )
        .flush(page([order({ purchaseOrderId: 'PO1', orderedAt: '2026-12-01T08:00:00' })]));
      await chosen;
      expect(store.waiting()?.map((o) => o.purchaseOrderId)).toEqual(['PO1', 'PO2']);
    });

    it('không có đơn chờ giao: báo', async () => {
      const store = TestBed.inject(GoodsReceiptsStore);
      const chosen = store.chooseOrder();
      http.expectOne((r) => r.params.get('status') === 'ORDERED').flush(page([]));
      http.expectOne((r) => r.params.get('status') === 'RECEIVING').flush(page([]));
      await chosen;
      expect(store.waiting()).toBeNull();
      expect(added()).toContain('info: Cửa hàng không có đơn đặt hàng nào đang chờ giao');
    });
  });

  describe('PayablesStore', () => {
    it('chỉ NCC còn nợ (mặc định), ô tổng hợp; thanh toán báo số tiền và số còn nợ', async () => {
      const store = TestBed.inject(PayablesStore);
      void store.list.searchNow();
      const request = http.expectOne((r) => r.url === '/api/payables');
      expect(request.request.params.get('outstandingOnly')).toBe('true');
      request.flush([
        {
          supplierId: 'NCC0001',
          supplierName: 'Kim Đồng',
          balance: 300000,
          overdueAmount: 100000,
          paymentTermDays: 30,
        },
        {
          supplierId: 'NCC0002',
          supplierName: 'Nhã Nam',
          balance: 50000,
          overdueAmount: 0,
          paymentTermDays: 45,
        },
      ]);
      await flush();
      expect(store.totalBalance()).toBe(350000);
      expect(store.totalOverdue()).toBe(100000);
      expect(store.owing()).toBe(2);
      expect(store.list.items()).toHaveLength(2);

      const balance = store.list.items()[0];
      store.startPay(balance);
      expect(store.paying()).toBe(balance);
      void store.detail.show('NCC0001');
      http.expectOne('/api/payables/NCC0001').flush(balance);
      await flush();
      const paid = store.paid(balance, { id: 1, amount: -100000, balanceAfter: 200000 });
      http
        .expectOne('/api/payables/NCC0001')
        .flush({ ...balance, balance: 200000, overdueAmount: 0 });
      await paid;
      http.expectOne((r) => r.url === '/api/payables').flush([]);
      expect(store.paying()).toBeNull();
      expect(store.ledgerVersion()).toBe(1);
      expect(store.detail.selected()?.balance).toBe(200000);
      expect(added().map((m) => m.replace(/\u00a0/g, ' '))).toContain(
        'success: Đã ghi nhận thanh toán 100.000 ₫ cho Kim Đồng, còn nợ 200.000 ₫',
      );
    });
  });
});
