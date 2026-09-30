import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type {
  ProductKind,
  StockLevelDto,
  StockLevelsParams,
  StockMovementDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { TableExporter } from '../../../shared/utils/table-export';
import { stockLevelTable } from './stock-excel';
import { StoresList } from '../../../shared/utils/stores-list';

export interface StockLevelFilters {
  readonly storeId: string | null;
  readonly kind: ProductKind | null;
  readonly lowOnly: boolean;
}

/** Số dòng thẻ kho gần nhất trong chi tiết. */
export const RECENT = 10;

export function levelParams(
  text: string | null,
  filters: StockLevelFilters,
  page: number,
  size: number,
): StockLevelsParams {
  const params: StockLevelsParams = { page, size };
  if (filters.storeId) params.storeId = filters.storeId;
  if (text) params.q = text;
  if (filters.kind) params.kind = filters.kind;
  if (filters.lowOnly) params.lowOnly = true;
  return params;
}

/** Lỗi của ô tồn tối thiểu (StockLevelsView.minError), `null` nếu được. */
export function minError(text: string | null | undefined): string | null {
  const value = (text ?? '').trim();
  if (value === '') {
    return 'Vui lòng nhập Tồn tối thiểu';
  }
  if (!/^[+-]?\d+$/.test(value)) {
    return 'Tồn tối thiểu phải là số nguyên';
  }
  const min = Number(value);
  return min < 0 || min > 100_000 ? 'Tồn tối thiểu từ 0 đến 100.000' : null;
}

interface StockLevelsState {
  selected: StockLevelDto | null;
  detailOpen: boolean;
  recent: StockMovementDto[] | null;
  recentError: string | null;
  /** Sản phẩm của hộp thoại tồn tối thiểu đang mở. */
  editingMin: StockLevelDto | null;
  savingMin: boolean;
  exporting: boolean;
}

/**
 * Tồn kho (StockLevelsView của máy quầy): tồn bán được, hàng lỗi, đang về, tồn tối thiểu của từng
 * sản phẩm ở một cửa hàng; dòng đỏ cần nhập thêm. Chi tiết có thẻ kho gần nhất; đặt tồn tối thiểu ở
 * cửa hàng mình (STOCK_LEVEL_EDIT); xuất Excel TonKho.xlsx.
 */
export const StockLevelsStore = signalStore(
  withState<StockLevelsState>({
    selected: null,
    detailOpen: false,
    recent: null,
    recentError: null,
    editingMin: null,
    savingMin: false,
    exporting: false,
  }),
  withProps(() => {
    const api = inject(StockControllerService);
    const scope = inject(StoreScope);
    const notifier = inject(Notifier);
    const defaults: StockLevelFilters = {
      storeId: scope.defaultStore('STOCK_VIEW'),
      kind: null,
      lowOnly: false,
    };
    const home = scope.home();
    const homeName = scope.homeName();
    return {
      _api: api,
      _scope: scope,
      _notifier: notifier,
      _exporter: inject(TableExporter),
      chooseStore: scope.canChoose('STOCK_VIEW'),
      stores: new StoresList(api, notifier, new Map(home && homeName ? [[home, homeName]] : [])),
      list: new PagedList<StockLevelDto, StockLevelFilters>(
        async (query, page, size) =>
          toPage(
            await firstValueFrom(
              api.stockLevels(levelParams(query.text, query.filters, page, size), {
                context: silentErrors(),
              }),
            ),
          ),
        defaults,
      ),
    };
  }),
  withComputed((store) => ({
    /** Lựa chọn cửa hàng: cửa hàng mặc định trước, rồi các cửa hàng xem được. */
    storeOptions: computed(() => {
      const first = store.list.filters().storeId;
      const choices = store._scope.choices('STOCK_VIEW', store.stores.stores());
      const sorted = [
        ...choices.filter((c) => c.value === first),
        ...choices.filter((c) => c.value !== first),
      ];
      return sorted.length > 0 ? sorted : [{ label: store.stores.name(first), value: first ?? '' }];
    }),
  })),
  withMethods((store) => {
    let request = 0;
    return {
      init(): void {
        if (store.chooseStore) {
          void store.stores.loadQuietly();
        }
        void store.list.searchNow();
      },

      async open(level: StockLevelDto): Promise<void> {
        const current = ++request;
        patchState(store, { selected: level, detailOpen: true, recent: null, recentError: null });
        try {
          const page = await firstValueFrom(
            store._api.stockMovements(
              { storeId: level.storeId, productId: level.productId, page: 0, size: RECENT },
              { context: silentErrors() },
            ),
          );
          if (current === request) {
            patchState(store, { recent: page.content ?? [] });
          }
        } catch (error) {
          if (current === request) {
            patchState(store, { recentError: describe(toProblem(error)) });
          }
        }
      },

      close(): void {
        patchState(store, { detailOpen: false });
      },

      /** Chỉ đặt được tồn tối thiểu ở cửa hàng của mình. */
      canEditMin(level: StockLevelDto): boolean {
        return store._scope.isHome(level.storeId);
      },

      startMin(level: StockLevelDto): void {
        if (store._scope.isHome(level.storeId)) {
          patchState(store, { editingMin: level });
        }
      },

      closeMin(): void {
        patchState(store, { editingMin: null });
      },

      async saveMin(min: number): Promise<void> {
        const level = store.editingMin();
        if (!level?.productId || store.savingMin()) {
          return;
        }
        patchState(store, { savingMin: true });
        try {
          const saved = await firstValueFrom(
            store._api.stockSetMinQuantity(
              level.productId,
              { minQuantity: min },
              { context: silentErrors() },
            ),
          );
          patchState(store, { editingMin: null });
          store._notifier.success(`Đã đặt tồn tối thiểu ${min} cho ${level.productId}`);
          if (store.selected()?.productId === saved.productId) {
            patchState(store, { selected: saved });
          }
          void store.list.reload();
        } catch (error) {
          store._notifier.error('Không đặt được tồn tối thiểu', toProblem(error).message);
        } finally {
          patchState(store, { savingMin: false });
        }
      },

      async exportExcel(): Promise<void> {
        if ((store.list.result()?.totalElements ?? 0) === 0) {
          store._notifier.warn('Danh sách tồn kho đang trống, không có gì để xuất');
          return;
        }
        if (store.exporting()) {
          return;
        }
        patchState(store, { exporting: true });
        const query = store.list.query();
        try {
          const all = await collectPages<StockLevelDto>(async (page) =>
            toPage(
              await firstValueFrom(
                store._api.stockLevels(
                  levelParams(query.text, query.filters, page, MAX_PAGE_SIZE),
                  {
                    context: silentErrors(),
                  },
                ),
              ),
            ),
          );
          await store._exporter.save(
            stockLevelTable(store.stores.name(query.filters.storeId), all),
            'TonKho.xlsx',
          );
          store._notifier.success(`Đã xuất ${formatNumber(all.length)} sản phẩm ra file`);
        } catch (error) {
          store._notifier.error('Không thể xuất file Excel', toProblem(error).message);
        } finally {
          patchState(store, { exporting: false });
        }
      },
    };
  }),
);
