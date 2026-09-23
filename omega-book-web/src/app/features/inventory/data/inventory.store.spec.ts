import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { AuthService } from '../../../core/auth/auth.service';
import type { Permission } from '../../../core/api/model';
import { accessOf, loginResponse } from '../../../core/testing';
import { StockLevelsStore } from './stock-levels.store';
import { StocktakesStore } from './stocktakes.store';
import { TransfersStore } from './transfers.store';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length > 0 ? 1 : 0,
});

describe('Kho (stores)', () => {
  let http: HttpTestingController;
  let messages: MessageService;
  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary}${m.detail ? ' | ' + m.detail : ''}`);

  function setup(stores: Record<string, Permission[]>, chain: Permission[] = []) {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        StockLevelsStore,
        StocktakesStore,
        TransfersStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores, chain)));
  }

  afterEach(() => http.verify());

  describe('StockLevelsStore', () => {
    it('xem ở một cửa hàng: lọc theo cửa hàng gốc, không tải danh sách cửa hàng', async () => {
      setup({ ST001: ['STOCK_VIEW'] });
      const store = TestBed.inject(StockLevelsStore);
      expect(store.chooseStore).toBe(false);
      store.init();
      const request = http.expectOne((r) => r.url === '/api/stock/levels');
      expect(request.request.params.get('storeId')).toBe('ST001');
      request.flush(page([]));
      await flush();
      await store.exportExcel();
      expect(added()).toContain('warn: Danh sách tồn kho đang trống, không có gì để xuất');
    });

    it('xem toàn chuỗi: có lọc cửa hàng; chỉ đặt tồn tối thiểu ở cửa hàng mình', async () => {
      setup({ ST001: ['STOCK_VIEW', 'STOCK_LEVEL_EDIT'], ST002: ['STOCK_VIEW'] });
      const store = TestBed.inject(StockLevelsStore);
      expect(store.chooseStore).toBe(true);
      store.init();
      http.expectOne('/api/stores').flush([
        { storeId: 'ST002', name: 'Lê Đức Thọ' },
        { storeId: 'ST001', name: 'Nguyễn Văn Bảo' },
      ]);
      http.expectOne((r) => r.url === '/api/stock/levels').flush(page([]));
      await flush();
      expect(store.storeOptions().map((o) => o.value)).toEqual(['ST001', 'ST002']);
      expect(store.canEditMin({ storeId: 'ST002' } as never)).toBe(false);
      expect(store.canEditMin({ storeId: 'ST001' } as never)).toBe(true);

      store.startMin({ storeId: 'ST001', productId: 'SP1' } as never);
      const saved = store.saveMin(7);
      const put = http.expectOne('/api/stock/levels/SP1/min-quantity');
      expect(put.request.method).toBe('PUT');
      expect(put.request.body).toEqual({ minQuantity: 7 });
      put.flush({ productId: 'SP1', minQuantity: 7 });
      await saved;
      http.expectOne((r) => r.url === '/api/stock/levels').flush(page([]));
      expect(store.editingMin()).toBeNull();
      expect(added()).toContain('success: Đã đặt tồn tối thiểu 7 cho SP1');
    });
  });

  describe('TransfersStore', () => {
    beforeEach(() =>
      setup({ ST001: ['TRANSFER_VIEW', 'TRANSFER_CREATE', 'TRANSFER_RECEIVE', 'TRANSFER_CANCEL'] }),
    );

    it('cửa hàng nhận: đang hoạt động và khác cửa hàng mình', async () => {
      const store = TestBed.inject(TransfersStore);
      const started = store.startCreate();
      http.expectOne('/api/stores').flush([
        { storeId: 'ST001', name: 'A', active: true },
        { storeId: 'ST002', name: 'B', active: true },
        { storeId: 'ST003', name: 'C', active: false },
      ]);
      await started;
      expect(store.targets()?.map((s) => s.storeId)).toEqual(['ST002']);
    });

    it('chỉ cửa hàng nhận nhận được; phiếu đã nhận ở máy khác thì báo', async () => {
      const store = TestBed.inject(TransfersStore);
      expect(store.canReceive({ toStoreId: 'ST001' } as never)).toBe(true);
      expect(store.canReceive({ toStoreId: 'ST002' } as never)).toBe(false);
      expect(store.canCancel({ fromStoreId: 'ST001' } as never)).toBe(true);
      expect(store.canCancel({ fromStoreId: 'ST002' } as never)).toBe(false);
      const started = store.startReceive({ transferId: 'CK1' } as never);
      http.expectOne('/api/transfers/CK1').flush({ transferId: 'CK1', status: 'RECEIVED' });
      await started;
      http.expectOne((r) => r.url === '/api/transfers').flush(page([]));
      expect(store.receiving()).toBeNull();
      expect(added()).toContain('warn: Phiếu CK1 không còn đang chuyển (Đã nhận)');
      store.received({ transferId: 'CK1', shortage: 1 } as never);
      http.expectOne((r) => r.url === '/api/transfers').flush(page([]));
      expect(added()).toContain('success: Đã nhận hàng CK1, thiếu 1 sản phẩm');
    });
  });

  describe('StocktakesStore', () => {
    beforeEach(() => setup({ ST001: ['STOCKTAKE_VIEW', 'STOCKTAKE_COUNT', 'STOCKTAKE_BALANCE'] }));

    it('cân bằng: đọc lại phiếu; dòng lệch chưa có nguyên nhân thì báo, không hỏi', async () => {
      const store = TestBed.inject(StocktakesStore);
      const prepared = store.prepareBalance({ stocktakeId: 'KK1' } as never);
      http.expectOne('/api/stocktakes/KK1').flush({
        stocktakeId: 'KK1',
        status: 'OPEN',
        countedCount: 1,
        lineCount: 1,
        lines: [{ productId: 'SP1', difference: -1, differenceValue: -1 }],
      });
      expect(await prepared).toBeNull();
      expect(added()).toContain(
        'warn: Chưa cân bằng được kho | Các sản phẩm bị lệch cần ghi nguyên nhân trước khi cân bằng: SP1',
      );
    });

    it('cân bằng phiếu đủ điều kiện; phiếu đã đóng thì báo', async () => {
      const store = TestBed.inject(StocktakesStore);
      const prepared = store.prepareBalance({ stocktakeId: 'KK1' } as never);
      const ready = {
        stocktakeId: 'KK1',
        status: 'OPEN',
        storeId: 'ST001',
        countedCount: 1,
        lineCount: 1,
        lines: [{ productId: 'SP1', difference: -1, reason: 'Mất', differenceValue: -1 }],
      };
      http.expectOne('/api/stocktakes/KK1').flush(ready);
      const fresh = await prepared;
      expect(fresh?.stocktakeId).toBe('KK1');
      expect(store.canBalance(fresh!)).toBe(true);
      expect(store.canCount({ storeId: 'ST002' } as never)).toBe(false);
      const balanced = store.balance(fresh!);
      http.expectOne('/api/stocktakes/KK1/balance').flush({ ...ready, status: 'BALANCED' });
      await balanced;
      http.expectOne((r) => r.url === '/api/stocktakes').flush(page([]));
      expect(added()).toContain('success: Đã cân bằng kho theo phiếu KK1');

      const counting = store.startCount({ stocktakeId: 'KK1' } as never);
      http.expectOne('/api/stocktakes/KK1').flush({ ...ready, status: 'BALANCED' });
      await counting;
      http.expectOne((r) => r.url === '/api/stocktakes').flush(page([]));
      expect(store.counting()).toBeNull();
      expect(added()).toContain('warn: Phiếu KK1 không còn đang kiểm (Đã cân bằng)');
    });
  });
});
