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
  MovementType,
  StockBucket,
  StockMovementDto,
  StockMovementsParams,
  StockSummaryDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { isoDate } from '../../../shared/utils/date-range';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { TableExporter } from '../../../shared/utils/table-export';
import { movementTable, summaryTable } from './stock-excel';
import { StoresList } from '../../../shared/utils/stores-list';

/** Giá trị lọc "Tất cả cửa hàng" (khác `null` là cửa hàng mặc định). */
export const ALL_STORES = '*';

export interface CardFilters {
  readonly storeId: string | null;
  readonly type: MovementType | null;
  readonly bucket: StockBucket | null;
  readonly referenceId: string | null;
  readonly from: string | null;
  readonly to: string | null;
}

export function movementParams(
  text: string | null,
  filters: CardFilters,
  initialStore: string | null,
  page: number,
  size: number,
): StockMovementsParams {
  const params: StockMovementsParams = { page, size };
  const store = filters.storeId ?? initialStore;
  if (store && store !== ALL_STORES) params.storeId = store;
  if (text) params.productId = text;
  if (filters.type) params.type = filters.type;
  if (filters.bucket) params.bucket = filters.bucket;
  if (filters.referenceId) params.referenceId = filters.referenceId;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}

/** Lỗi của khoảng ngày báo cáo (câu như bản Swing), `null` nếu được. */
export function rangeError(from: string | null, to: string | null): string | null {
  if (!from || !to) {
    return 'Chọn khoảng ngày báo cáo';
  }
  return from > to ? 'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc' : null;
}

interface SummaryQuery {
  readonly storeId: string;
  readonly bucket: StockBucket;
  readonly from: string;
  readonly to: string;
}

interface StockCardState {
  /** Cửa hàng xem lúc mở (tham số `store` hoặc cửa hàng mặc định). */
  initialStore: string | null;
  exporting: boolean;
  summaryStore: string | null;
  summaryBucket: StockBucket;
  summaryFrom: string | null;
  summaryTo: string | null;
  report: StockSummaryDto[] | null;
  reportQuery: SummaryQuery | null;
  reportLoading: boolean;
}

function firstOfMonth(today: Date): string {
  return isoDate(new Date(today.getFullYear(), today.getMonth(), 1));
}

/**
 * Thẻ kho và báo cáo nhập – xuất – tồn (StockCardView của máy quầy). Thẻ kho là sổ cái: mỗi dòng
 * một lần tồn thay đổi, số nhập/xuất có dấu và tồn sau đó. Báo cáo tính tồn đầu kỳ, nhập, xuất, tồn
 * cuối kỳ theo cửa hàng và loại hàng.
 */
export const StockCardStore = signalStore(
  withState<StockCardState>(() => {
    const today = new Date();
    return {
      initialStore: null,
      exporting: false,
      summaryStore: null,
      summaryBucket: 'SELLABLE',
      summaryFrom: firstOfMonth(today),
      summaryTo: isoDate(today),
      report: null,
      reportQuery: null,
      reportLoading: false,
    };
  }),
  withProps(() => {
    const api = inject(StockControllerService);
    const scope = inject(StoreScope);
    const notifier = inject(Notifier);
    const home = scope.home();
    const homeName = scope.homeName();
    return {
      _api: api,
      _scope: scope,
      _notifier: notifier,
      _exporter: inject(TableExporter),
      chooseStore: scope.canChoose('STOCK_VIEW'),
      stores: new StoresList(api, notifier, new Map(home && homeName ? [[home, homeName]] : [])),
    };
  }),
  withProps((store) => ({
    list: new PagedList<StockMovementDto, CardFilters>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            store._api.stockMovements(
              movementParams(query.text, query.filters, store.initialStore(), page, size),
              { context: silentErrors() },
            ),
          ),
        ),
      { storeId: null, type: null, bucket: null, referenceId: null, from: null, to: null },
    ),
  })),
  withComputed((store) => ({
    /** Cửa hàng của bộ lọc thẻ kho: cửa hàng lúc mở, "Tất cả cửa hàng", rồi các cửa hàng xem được. */
    cardStores: computed(() => {
      const initial = store.initialStore();
      const others = store._scope
        .choices('STOCK_VIEW', store.stores.stores())
        .filter((c) => c.value !== initial);
      return [
        { label: store.stores.name(initial), value: null as string | null },
        { label: 'Tất cả cửa hàng', value: ALL_STORES },
        ...others,
      ];
    }),
    /** Cửa hàng của báo cáo: cửa hàng lúc mở rồi các cửa hàng xem được. */
    reportStores: computed(() => {
      const initial = store.initialStore();
      const others = store._scope
        .choices('STOCK_VIEW', store.stores.stores())
        .filter((c) => c.value !== initial);
      return [{ label: store.stores.name(initial), value: initial }, ...others];
    }),
    reportTotal: computed(() => {
      const rows = store.report() ?? [];
      if (rows.length === 0) {
        return '';
      }
      const received = rows.reduce((s, r) => s + r.received, 0);
      const issued = rows.reduce((s, r) => s + r.issued, 0);
      const closing = rows.reduce((s, r) => s + r.closing, 0);
      const value = rows.reduce((s, r) => s + r.closingValue, 0);
      return `${rows.length} sản phẩm · nhập ${formatNumber(received)} · xuất ${formatNumber(issued)} · tồn cuối ${formatNumber(closing)} · giá trị ${formatMoney(value)}`;
    }),
  })),
  withMethods((store) => ({
    /** Mở thẻ kho (tham số `?store=&product=` từ màn hình Tồn kho). */
    init(storeId: string | null, productId: string | null): void {
      const initial = storeId ?? store._scope.defaultStore('STOCK_VIEW');
      patchState(store, { initialStore: initial, summaryStore: initial });
      if (productId) {
        store.list.text.set(productId);
      }
      void store.stores.loadQuietly();
      void store.list.searchNow();
    },

    storeName(storeId: string | null | undefined): string {
      return store.stores.name(storeId);
    },

    async exportCard(): Promise<void> {
      if ((store.list.result()?.totalElements ?? 0) === 0) {
        store._notifier.warn('Thẻ kho đang trống, không có gì để xuất');
        return;
      }
      if (store.exporting()) {
        return;
      }
      patchState(store, { exporting: true });
      const query = store.list.query();
      try {
        const all = await collectPages<StockMovementDto>(async (page) =>
          toPage(
            await firstValueFrom(
              store._api.stockMovements(
                movementParams(
                  query.text,
                  query.filters,
                  store.initialStore(),
                  page,
                  MAX_PAGE_SIZE,
                ),
                { context: silentErrors() },
              ),
            ),
          ),
        );
        await store._exporter.save(
          movementTable(all, (id) => store.stores.name(id)),
          'TheKho.xlsx',
        );
        store._notifier.success(`Đã xuất ${formatNumber(all.length)} dòng ra file`);
      } catch (error) {
        store._notifier.error('Không thể xuất file Excel', toProblem(error).message);
      } finally {
        patchState(store, { exporting: false });
      }
    },

    setSummary(
      patch: Partial<
        Pick<StockCardState, 'summaryStore' | 'summaryBucket' | 'summaryFrom' | 'summaryTo'>
      >,
    ): void {
      patchState(store, patch);
    },

    async runSummary(): Promise<void> {
      const from = store.summaryFrom();
      const to = store.summaryTo();
      const problem = rangeError(from, to);
      if (problem) {
        store._notifier.warn(problem);
        return;
      }
      const storeId = store.summaryStore() ?? store.initialStore();
      if (!storeId || store.reportLoading()) {
        return;
      }
      const query: SummaryQuery = { storeId, bucket: store.summaryBucket(), from: from!, to: to! };
      patchState(store, { reportLoading: true });
      try {
        const rows = await firstValueFrom(
          store._api.stockSummary(query, { context: silentErrors() }),
        );
        patchState(store, { report: rows, reportQuery: query });
        if (rows.length === 0) {
          store._notifier.info('Không có phát sinh hay tồn kho trong kỳ');
        }
      } catch (error) {
        store._notifier.error('Không tải được báo cáo', toProblem(error).message);
      } finally {
        patchState(store, { reportLoading: false });
      }
    },

    async exportSummary(): Promise<void> {
      const query = store.reportQuery();
      const rows = store.report();
      if (!query || !rows) {
        store._notifier.info('Bấm "Xem báo cáo" trước khi xuất');
        return;
      }
      if (store.exporting()) {
        return;
      }
      patchState(store, { exporting: true });
      try {
        await store._exporter.save(
          summaryTable(store.stores.name(query.storeId), query.bucket, query.from, query.to, rows),
          'NhapXuatTon.xlsx',
        );
        store._notifier.success(`Đã xuất ${formatNumber(rows.length)} sản phẩm ra file`);
      } catch (error) {
        store._notifier.error('Không thể xuất file Excel', toProblem(error).message);
      } finally {
        patchState(store, { exporting: false });
      }
    },
  })),
);
