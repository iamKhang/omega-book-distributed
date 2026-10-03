import { computed } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import type {
  ProductKind,
  ProductReportDto,
  ReportExportRequest,
  SlowMoversDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { formatDate } from '../../../shared/pipes/format';
import { BOOK_CATEGORIES, STATIONERY_TYPES, labelOf } from '../../../shared/utils/catalog-labels';
import { SortState, excelTable, sortRows, visibleColumns } from './report-columns';
import { money, number, percent, share } from './report-format';
import { ReportKit } from './report-kit';
import {
  GROUP_COLUMNS,
  GROUP_CHART_LIMIT,
  Grouping,
  Measure,
  NO_PRODUCT_FILTER,
  PRODUCT_COLUMNS,
  ProductFilter,
  SLOW_COLUMNS,
  group,
  groupNote,
  groupSeries,
  groupTotal,
  groupingInfo,
  kindName,
  makers,
  matches,
  measures,
  netQuantity,
  slowTotals,
  totalsText,
} from './product-data';

export type ProductTab = 'sales' | 'slow';
export type SalesView = 'products' | 'groups';

interface ProductState {
  filter: ProductFilter;
  grouping: Grouping;
  measure: Measure;
  tab: ProductTab;
  view: SalesView;
  productSort: SortState | null;
  groupSort: SortState | null;
  slowSort: SortState | null;
  days: number;
  slow: SlowMoversDto | null;
  slowLoading: boolean;
  slowError: string | null;
  /** Bộ lọc đổi khi đang xem thẻ khác: tải lại hàng chậm bán khi mở thẻ. */
  slowStale: boolean;
}

/**
 * Thống kê hàng hoá (ProductReportView của máy quầy): bảng sản phẩm bán trong kỳ (lọc thêm trên
 * máy), số liệu theo nhóm với biểu đồ thanh ngang, hàng chậm bán (còn tồn, không bán trong N ngày;
 * không phụ thuộc kỳ, tải riêng khi mở thẻ). Báo cáo này không có kỳ so sánh.
 */
export const ProductReportStore = signalStore(
  withState<ProductState>({
    filter: NO_PRODUCT_FILTER,
    grouping: 'BOOK_CATEGORY',
    measure: 'NET_REVENUE',
    tab: 'sales',
    view: 'products',
    productSort: { column: 'SL thực bán', order: 'desc' },
    groupSort: null,
    slowSort: { column: 'Bán gần nhất', order: 'asc' },
    days: 90,
    slow: null,
    slowLoading: false,
    slowError: null,
    slowStale: true,
  }),
  withProps(() => ({
    kit: new ReportKit<ProductReportDto>({
      title: 'Thống kê hàng hoá',
      fileName: 'ThongKeHangHoa',
      withCompare: false,
      fetch: (api, filter, context) =>
        api.reportProducts(
          {
            ...(filter.storeId ? { storeId: filter.storeId } : {}),
            from: filter.from,
            to: filter.to,
          },
          { context },
        ),
      header: (data) => data.header,
    }),
    _slowRequest: { n: 0 },
  })),
  withComputed((store) => {
    const all = computed(() => store.kit.data()?.rows ?? []);
    const profit = computed(() => !!store.kit.data()?.header?.profitVisible);
    const rows = computed(() => all().filter((row) => matches(row, store.filter())));
    /** Chỉ số đang dùng: lợi nhuận gộp chỉ khi có quyền. */
    const measure = computed<Measure>(() =>
      measures(profit()).some((m) => m.value === store.measure()) ? store.measure() : 'NET_REVENUE',
    );
    const groups = computed(() => group(rows(), store.grouping(), measure(), profit()));
    return {
      profit,
      allRows: all,
      rows,
      measureNow: measure,
      measureChoices: computed(() => measures(profit())),
      publishers: computed(() => makers(all(), 'BOOK')),
      brands: computed(() => makers(all(), 'STATIONERY')),
      empty: computed(() =>
        store.kit.data() && all().length === 0 ? 'Không có sản phẩm nào bán trong kỳ này' : null,
      ),
      productRows: computed(() => sortRows(rows(), PRODUCT_COLUMNS, store.productSort())),
      totals: computed(() => (store.kit.data() ? totalsText(rows(), all().length, profit()) : '')),
      tiles: computed(() => {
        if (!store.kit.data()) {
          return null;
        }
        const list = rows();
        const net = list.reduce((s, r) => s + netQuantity(r), 0);
        const sold = list.reduce((s, r) => s + r.soldQuantity, 0);
        const returned = list.reduce((s, r) => s + r.returnedQuantity, 0);
        const revenue = list.reduce((s, r) => s + r.netRevenue, 0);
        let detail = '';
        if (profit()) {
          const grossProfit = list.reduce((s, r) => s + (r.grossProfit ?? 0), 0);
          const costed = list.reduce((s, r) => s + (r.costedRevenue ?? 0), 0);
          const margin = share(grossProfit, costed);
          detail =
            'Lợi nhuận gộp: ' +
            money(grossProfit) +
            (margin === null ? '' : ` (${percent(margin)})`);
        }
        return {
          products: {
            value: number(list.length),
            detail:
              list.length === all().length
                ? 'Tất cả sản phẩm có bán trong kỳ'
                : 'Theo bộ lọc, trên tổng ' + number(all().length) + ' sản phẩm',
            delta: null,
          },
          quantity: {
            value: number(net),
            detail: `Bán ${number(sold)} · trả ${number(returned)}`,
            delta: null,
          },
          revenue: { value: money(revenue), detail, delta: null },
        };
      }),
      groupRows: computed(() => sortRows(groups(), GROUP_COLUMNS, store.groupSort())),
      groupTotal: computed(() => groupTotal(rows(), store.grouping(), profit())),
      groupChart: computed(() => groupSeries(groups(), measure())),
      groupTitle: computed(() => 'Theo ' + groupingInfo(store.grouping()).label.toLowerCase()),
      groupEmpty: computed(
        () =>
          `Không có ${kindName(groupingInfo(store.grouping()).kind).toLowerCase()} nào bán trong kỳ` +
          (rows().length !== all().length ? ' (theo bộ lọc)' : ''),
      ),
      groupNote: computed(() => {
        if (!store.kit.data()) {
          return '';
        }
        let note = groupNote(store.grouping(), measure());
        if (groups().length > GROUP_CHART_LIMIT) {
          note += ` Biểu đồ hiện ${GROUP_CHART_LIMIT} nhóm đầu trên ${groups().length} nhóm; đủ danh sách ở bảng bên dưới.`;
        }
        return note;
      }),
      slowRows: computed(() => sortRows(store.slow()?.rows ?? [], SLOW_COLUMNS, store.slowSort())),
      slowStatus: computed(() => {
        if (store.slowLoading()) {
          return 'Đang tải...';
        }
        const error = store.slowError();
        if (error) {
          return 'Không tải được hàng chậm bán: ' + error;
        }
        const slow = store.slow();
        return slow
          ? `Cửa hàng: ${slow.storeName ?? ''}  ·  không bán từ ${formatDate(slow.since)}`
          : '';
      }),
      slowTotals: computed(() => {
        const slow = store.slow();
        return slow ? slowTotals(slow) : '';
      }),
      /** Thẻ đang mở có số liệu để xuất. */
      canExport: computed(() =>
        store.tab() === 'slow'
          ? store.slow() !== null && !store.slowLoading() && !store.kit.exporting()
          : store.kit.canExport(),
      ),
    };
  }),
  withMethods((store) => {
    const kit = store.kit;

    async function loadSlow(): Promise<void> {
      const request = ++store._slowRequest.n;
      const storeId = kit.filters.storeId();
      patchState(store, {
        slowStale: false,
        slowLoading: true,
        slow: null,
        slowError: null,
      });
      try {
        const slow = await firstValueFrom(
          kit.api.reportSlowMovers(
            { ...(storeId ? { storeId } : {}), days: store.days() },
            { context: silentErrors() },
          ),
        );
        if (request === store._slowRequest.n) {
          patchState(store, { slow, slowLoading: false });
        }
      } catch (error) {
        if (request === store._slowRequest.n) {
          const message = toProblem(error).message;
          patchState(store, { slowLoading: false, slowStale: true, slowError: message });
          kit.notifier.error('Không tải được hàng chậm bán', message);
        }
      }
    }

    /** Bộ lọc đổi (hoặc Làm mới): tải lại bán hàng; hàng chậm bán tải lại ngay nếu đang xem. */
    function reload(): Promise<boolean> {
      patchState(store, { slowStale: true });
      if (store.tab() === 'slow') {
        void loadSlow();
      }
      return kit.reload();
    }

    function filterLines(): string[] {
      const f = store.filter();
      const applied: string[] = [];
      if (f.search.trim()) {
        applied.push(`tìm "${f.search.trim()}"`);
      }
      if (f.kind) {
        applied.push('loại ' + kindName(f.kind));
      }
      if (f.category) {
        applied.push('thể loại ' + labelOf(BOOK_CATEGORIES, f.category));
      }
      if (f.stationeryType) {
        applied.push('loại VPP ' + labelOf(STATIONERY_TYPES, f.stationeryType));
      }
      if (f.publisher) {
        applied.push(
          'NXB ' + (store.publishers().find((p) => p.value === f.publisher)?.label ?? f.publisher),
        );
      }
      if (f.brand) {
        applied.push(
          'thương hiệu ' + (store.brands().find((b) => b.value === f.brand)?.label ?? f.brand),
        );
      }
      const lines = applied.length > 0 ? ['Lọc sản phẩm: ' + applied.join(', ')] : [];
      return [...lines, store.totals().trim()];
    }

    function excel(): ReportExportRequest | null {
      if (store.tab() === 'slow') {
        const slow = store.slow();
        if (!slow) {
          return null;
        }
        return {
          title: 'Hàng chậm bán',
          filterLines: [
            'Cửa hàng: ' + (slow.storeName ?? ''),
            `Còn tồn, không bán và không nhập thêm trong ${slow.days} ngày (từ ${formatDate(slow.since)})`,
            store.slowTotals().trim(),
          ],
          sheets: [
            {
              name: 'Hàng chậm bán',
              tables: [
                excelTable(
                  null,
                  visibleColumns(SLOW_COLUMNS, slow.profitVisible, false),
                  store.slowRows(),
                  null,
                ),
              ],
            },
          ],
          fileName: `HangChamBan_${slow.days}ngay_${slow.since ?? ''}.xlsx`,
        };
      }
      const profit = store.profit();
      return kit.request(
        [
          {
            name: 'Theo sản phẩm',
            tables: [
              excelTable(
                null,
                visibleColumns(PRODUCT_COLUMNS, profit, false),
                store.productRows(),
                null,
              ),
            ],
          },
          {
            name: 'Theo nhóm',
            tables: [
              excelTable(
                store.groupTitle(),
                visibleColumns(GROUP_COLUMNS, profit, false),
                store.groupRows(),
                store.groupTotal(),
              ),
            ],
          },
        ],
        filterLines(),
      );
    }

    return {
      reload,
      loadSlow,
      excel,
      refresh(): Promise<boolean> {
        kit.filters.applyPeriod();
        return reload();
      },
      setTab(tab: ProductTab): void {
        patchState(store, { tab });
        if (tab === 'slow' && store.slowStale()) {
          void loadSlow();
        }
      },
      setView(view: SalesView): void {
        patchState(store, { view });
      },
      setDays(days: number): void {
        patchState(store, { days });
        void loadSlow();
      },
      setSearch(search: string): void {
        patchState(store, { filter: { ...store.filter(), search } });
      },
      /** Chọn sách thì bỏ các ô lọc chỉ có ở văn phòng phẩm và ngược lại. */
      setKind(kind: ProductKind | null): void {
        const f = store.filter();
        patchState(store, {
          filter: {
            ...f,
            kind,
            category: kind === 'STATIONERY' ? null : f.category,
            publisher: kind === 'STATIONERY' ? null : f.publisher,
            stationeryType: kind === 'BOOK' ? null : f.stationeryType,
            brand: kind === 'BOOK' ? null : f.brand,
          },
        });
      },
      setFilter(patch: Partial<Omit<ProductFilter, 'kind' | 'search'>>): void {
        patchState(store, { filter: { ...store.filter(), ...patch } });
      },
      clearFilters(): void {
        patchState(store, { filter: NO_PRODUCT_FILTER });
      },
      setGrouping(grouping: Grouping): void {
        patchState(store, { grouping });
      },
      setMeasure(measure: Measure): void {
        patchState(store, { measure });
      },
      setProductSort(productSort: SortState | null): void {
        patchState(store, { productSort });
      },
      setGroupSort(groupSort: SortState | null): void {
        patchState(store, { groupSort });
      },
      setSlowSort(slowSort: SortState | null): void {
        patchState(store, { slowSort });
      },
      export(): Promise<void> {
        return kit.export(excel());
      },
    };
  }),
);
