import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { AuthService } from '../../../core/auth/auth.service';
import type {
  Permission,
  PromotionDetailDto,
  VoucherBatchDetailDto,
} from '../../../core/api/model';
import { accessOf, loginResponse } from '../../../core/testing';
import { PromotionsStore } from './promotions.store';
import { VouchersStore, activateBatchMessage, savedWarnings } from './vouchers.store';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length > 0 ? 1 : 0,
});
const STORES = [
  { storeId: 'ST001', name: 'OmegaBook Nguyễn Văn Bảo', active: true },
  { storeId: 'ST002', name: 'OmegaBook Lê Đức Thọ', active: true },
];

function promotion(status: PromotionDetailDto['status'], allStores = false): PromotionDetailDto {
  return {
    promotion: {
      promotionId: 'KM0001',
      name: 'Tuần lễ sách',
      kind: 'PRODUCT',
      discountType: 'PERCENT',
      discount: 10,
      minSubtotal: 0,
      membersOnly: false,
      excludeDiscountedItems: false,
      allowReturns: false,
    },
    status,
    allStores,
    stores: allStores ? [] : [{ storeId: 'ST001', name: 'OmegaBook Nguyễn Văn Bảo' }],
  } as PromotionDetailDto;
}

function batch(
  status: VoucherBatchDetailDto['status'],
  extra: Partial<VoucherBatchDetailDto> = {},
): VoucherBatchDetailDto {
  return {
    batch: {
      batchId: 'VB0001',
      name: 'Tết 2026',
      discountType: 'PRICE',
      discount: 50_000,
      minSubtotal: 0,
      membersOnly: false,
      combineWithOrderPromotion: false,
      excludeDiscountedItems: false,
      customerBound: false,
    },
    status,
    allStores: true,
    manageable: true,
    exportable: true,
    counts: { total: 0, unissued: 0, issued: 0, used: 0, expired: 0, cancelled: 0 },
    warnings: [],
    ...extra,
  } as VoucherBatchDetailDto;
}

describe('Khuyến mãi, voucher (stores)', () => {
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
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        PromotionsStore,
        VouchersStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores)));
  }

  afterEach(() => http.verify());

  describe('PromotionsStore', () => {
    it('lọc theo loại, trạng thái, cửa hàng; gửi chữ tìm', async () => {
      setup({ ST001: ['PROMOTION_MANAGE'] });
      const store = TestBed.inject(PromotionsStore);
      store.init();
      http.expectOne((r) => r.url === '/api/promotions').flush(page([]));
      http.expectOne('/api/stores').flush(STORES);
      await flush();
      store.list.text.set(' sách ');
      void store.list.setFilters({ kind: 'ORDER', status: 'RUNNING', storeId: 'ST002' });
      const request = http.expectOne((r) => r.url === '/api/promotions');
      expect(request.request.params.get('q')).toBe('sách');
      expect(request.request.params.get('kind')).toBe('ORDER');
      expect(request.request.params.get('status')).toBe('RUNNING');
      expect(request.request.params.get('storeId')).toBe('ST002');
      request.flush(page([]));
      await flush();
    });

    it('quản lí được khi có quyền ở mọi cửa hàng của chương trình (toàn chuỗi: mọi cửa hàng)', async () => {
      setup({ ST001: ['PROMOTION_MANAGE'] });
      const store = TestBed.inject(PromotionsStore);
      store.init();
      http.expectOne((r) => r.url === '/api/promotions').flush(page([]));
      http.expectOne('/api/stores').flush(STORES);
      await flush();
      expect(store.canManage(promotion('DRAFT'))).toBe(true);
      expect(store.canManage(promotion('DRAFT', true))).toBe(false);
      expect(store.canManage(null)).toBe(false);
    });

    it('sửa chương trình đã dừng: đọc lại rồi báo không còn sửa được', async () => {
      setup({ ST001: ['PROMOTION_MANAGE'] });
      const store = TestBed.inject(PromotionsStore);
      const editing = store.startEdit(promotion('RUNNING'));
      http.expectOne('/api/promotions/KM0001').flush(promotion('STOPPED'));
      http.expectOne('/api/stores').flush(STORES);
      await editing;
      expect(store.editing()).toBeNull();
      expect(added()).toContain('warn: Chương trình KM0001 không còn sửa được (Đã dừng)');
      http.expectOne((r) => r.url === '/api/promotions').flush(page([]));
    });

    it('sửa chương trình nháp: mở hộp thoại với cửa hàng đang hoạt động', async () => {
      setup({ ST001: ['PROMOTION_MANAGE'] });
      const store = TestBed.inject(PromotionsStore);
      const editing = store.startEdit(promotion('DRAFT'));
      http.expectOne('/api/promotions/KM0001').flush(promotion('DRAFT'));
      http.expectOne('/api/stores').flush([...STORES, { storeId: 'ST003', active: false }]);
      await editing;
      expect(store.editing()?.kind).toBe('PRODUCT');
      expect(store.editing()?.stores.map((s) => s.storeId)).toEqual(['ST001', 'ST002']);
    });

    it('dừng có lí do, xoá nháp', async () => {
      setup({ ST001: ['PROMOTION_MANAGE'] });
      const store = TestBed.inject(PromotionsStore);
      const stopping = store.stop(promotion('RUNNING'), 'Hết hàng');
      const stop = http.expectOne('/api/promotions/KM0001/stop');
      expect(stop.request.body).toEqual({ reason: 'Hết hàng' });
      stop.flush(promotion('STOPPED'));
      await stopping;
      http.expectOne((r) => r.url === '/api/promotions').flush(page([]));
      expect(added()).toContain('success: Đã dừng chương trình KM0001');

      const removing = store.remove(promotion('DRAFT'));
      const del = http.expectOne('/api/promotions/KM0001');
      expect(del.request.method).toBe('DELETE');
      del.flush(null);
      await removing;
      http.expectOne((r) => r.url === '/api/promotions').flush(page([]));
      expect(added()).toContain('success: Đã xoá chương trình nháp KM0001');
    });
  });

  describe('VouchersStore', () => {
    it('lưu nháp đợt mới: báo bước tiếp theo, mở chi tiết, hiện cảnh báo', async () => {
      setup({ ST001: ['VOUCHER_MANAGE'] });
      const store = TestBed.inject(VouchersStore);
      const saving = store.saved({
        detail: batch('DRAFT', { warnings: [{ message: 'Giảm sâu hơn 50% đơn tối thiểu' }] }),
        created: true,
      });
      http.expectOne((r) => r.url === '/api/voucher-batches').flush(page([]));
      await saving;
      expect(added()).toContain(
        'success: Đã lưu nháp đợt VB0001. Sinh hoặc nhập mã, rồi bấm "Kích hoạt"',
      );
      expect(store.detail.open()).toBe(true);
      expect(store.warnings()).toEqual({
        batchId: 'VB0001',
        message: 'Đã lưu, nhưng lưu ý:\n- Giảm sâu hơn 50% đơn tối thiểu',
      });
      store.closeWarnings();
      expect(store.warnings()).toBeNull();
    });

    it('sửa đợt đã dừng: báo không còn sửa được', async () => {
      setup({ ST001: ['VOUCHER_MANAGE'] });
      const store = TestBed.inject(VouchersStore);
      const editing = store.startEdit(batch('ACTIVE'));
      http.expectOne('/api/voucher-batches/VB0001').flush(batch('STOPPED'));
      http.expectOne('/api/stores').flush(STORES);
      await editing;
      expect(store.editing()).toBeNull();
      expect(added()).toContain('warn: Đợt VB0001 không còn sửa được (Đã dừng)');
      http.expectOne((r) => r.url === '/api/voucher-batches').flush(page([]));
    });

    it('kích hoạt, dừng có lí do; thao tác trên mã thì đọc lại đợt', async () => {
      setup({ ST001: ['VOUCHER_MANAGE'] });
      const store = TestBed.inject(VouchersStore);
      const activating = store.activate(batch('DRAFT'));
      http.expectOne('/api/voucher-batches/VB0001/activate').flush(batch('ACTIVE'));
      await activating;
      http.expectOne((r) => r.url === '/api/voucher-batches').flush(page([]));
      expect(added()).toContain('success: Đã kích hoạt đợt VB0001');

      const stopping = store.stop(batch('ACTIVE'), 'Đổi chương trình');
      const stop = http.expectOne('/api/voucher-batches/VB0001/stop');
      expect(stop.request.body).toEqual({ reason: 'Đổi chương trình' });
      stop.flush(batch('STOPPED'));
      await stopping;
      http.expectOne((r) => r.url === '/api/voucher-batches').flush(page([]));

      store.changed('VB0001');
      http.expectOne('/api/voucher-batches/VB0001').flush(batch('ACTIVE'));
      http.expectOne((r) => r.url === '/api/voucher-batches').flush(page([]));
      await flush();
    });
  });

  it('câu hỏi kích hoạt đợt và cảnh báo sau khi lưu', () => {
    expect(activateBatchMessage(batch('DRAFT'))).toBe(
      'Kích hoạt đợt "Tết 2026"? Sau khi kích hoạt mới phát hành được mã; chỉ còn sửa được ' +
        'tên, mô tả và ngày kết thúc.\n\nĐợt chưa có mã nào: có thể sinh hoặc nhập mã sau khi ' +
        'kích hoạt.',
    );
    const withCodes = batch('DRAFT', {
      counts: { total: 10, unissued: 10, issued: 0, used: 0, expired: 0, cancelled: 0 },
      warnings: [{ message: 'A' }, { message: 'B' }],
    });
    expect(activateBatchMessage(withCodes)).toContain('\n\nLưu ý:\n- A\n- B');
    expect(savedWarnings(batch('DRAFT'))).toBeNull();
  });
});
