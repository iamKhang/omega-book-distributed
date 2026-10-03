import { computed } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';

import type { ReportGrouping, SalesReportDto, Sheet } from '../../../core/api/model';
import { excelTable, sortRows, SortState, visibleColumns } from './report-columns';
import { groupingName, suggestedGrouping } from './report-format';
import { ReportKit } from './report-kit';
import {
  PAYMENT_COLUMNS,
  PERIOD_COLUMNS,
  STORE_COLUMNS,
  VAT_COLUMNS,
  averageTile,
  billsTile,
  chartSeries,
  emptyMessage,
  paymentLines,
  paymentSeries,
  periodLines,
  profitTile,
  quantityTile,
  returnsTile,
  revenueTile,
  storeLines,
  storeTotal,
  summarySheet,
  totalLine,
  totalsOf,
  uncostedWarning,
  vatLines,
  vatTotal,
} from './sales-data';

interface SalesState {
  grouping: ReportGrouping;
  /** Khoảng ngày lần gần nhất tự chọn cách nhóm (đổi kỳ thì chọn lại cách nhóm hợp với độ dài kỳ). */
  groupedRange: string | null;
  periodSort: SortState | null;
  storeSort: SortState | null;
}

/**
 * Thống kê doanh thu (SalesReportView của máy quầy): ô số kèm so sánh, biểu đồ cột doanh thu thuần
 * theo ngày/tuần/tháng (cột kỳ so sánh bên cạnh), bảng theo thời gian, theo cửa hàng, theo thuế
 * suất, phần thanh toán. Bấm cột biểu đồ hoặc mở một dòng theo thời gian để xem chứng từ.
 */
export const SalesReportStore = signalStore(
  withState<SalesState>({ grouping: 'DAY', groupedRange: null, periodSort: null, storeSort: null }),
  withProps((store) => ({
    kit: new ReportKit<SalesReportDto>({
      title: 'Thống kê doanh thu',
      fileName: 'ThongKeDoanhThu',
      withCompare: true,
      fetch: (api, filter, context) =>
        api.reportSales(
          {
            ...(filter.storeId ? { storeId: filter.storeId } : {}),
            from: filter.from,
            to: filter.to,
            compare: filter.compare,
            grouping: store.grouping(),
          },
          { context },
        ),
      header: (data) => data.header,
    }),
  })),
  withComputed(({ kit, periodSort, storeSort }) => {
    const data = kit.data;
    const profit = computed(() => !!data()?.header?.profitVisible);
    const comparing = computed(() => !!data()?.compareTotals);
    const periodRows = computed(() => {
      const d = data();
      return d ? periodLines(d) : [];
    });
    const storeRows = computed(() => {
      const d = data();
      return d ? storeLines(d) : [];
    });
    return {
      profit,
      comparing,
      tiles: computed(() => {
        const d = data();
        if (!d) {
          return null;
        }
        const now = totalsOf(d);
        const before = d.compareTotals ?? null;
        return {
          revenue: revenueTile(now, before),
          bills: billsTile(now, before),
          average: averageTile(now, before),
          quantity: quantityTile(now, before),
          returns: returnsTile(now, before),
          profit: profit() ? profitTile(now, before) : null,
        };
      }),
      warning: computed(() => {
        const d = data();
        return d ? uncostedWarning(totalsOf(d), profit()) : null;
      }),
      empty: computed(() => {
        const d = data();
        return d ? emptyMessage(d) : null;
      }),
      chartTitle: computed(() => {
        const d = data();
        return d
          ? 'Doanh thu thuần theo ' + groupingName(d.grouping).toLowerCase()
          : 'Doanh thu thuần';
      }),
      chart: computed(() => {
        const d = data();
        return d ? chartSeries(d, kit.query.loaded()?.compare ?? null) : [];
      }),
      periodRows: computed(() => sortRows(periodRows(), PERIOD_COLUMNS, periodSort())),
      periodTotal: computed(() => {
        const d = data();
        return d ? totalLine(d) : null;
      }),
      storeRows: computed(() => sortRows(storeRows(), STORE_COLUMNS, storeSort())),
      storeTotal: computed(() => {
        const d = data();
        return d && storeRows().length > 0 ? storeTotal(d) : null;
      }),
      vatRows: computed(() => {
        const d = data();
        return d ? vatLines(d) : [];
      }),
      vatTotal: computed(() => {
        const d = data();
        return d ? vatTotal(d) : null;
      }),
      paymentRows: computed(() => {
        const d = data();
        return d ? paymentLines(d) : [];
      }),
      paymentChart: computed(() => {
        const d = data();
        return d ? paymentSeries(d) : [];
      }),
    };
  }),
  withMethods((store) => {
    const kit = store.kit;
    /** Đổi kỳ thì chọn lại cách nhóm hợp với độ dài kỳ (người dùng vẫn đổi được sau đó). */
    function reload(): Promise<boolean> {
      const range = kit.filters.range();
      const key = range ? `${range.from}/${range.to}` : null;
      if (range && key !== store.groupedRange()) {
        patchState(store, { groupedRange: key, grouping: suggestedGrouping(range.from, range.to) });
      }
      return kit.reload();
    }
    function sheets(): Sheet[] {
      const data = kit.data();
      if (!data) {
        return [];
      }
      const profit = store.profit();
      const comparing = store.comparing();
      const result: Sheet[] = [
        summarySheet(data),
        {
          name: 'Theo thời gian',
          tables: [
            excelTable(
              'Theo ' + groupingName(data.grouping).toLowerCase(),
              visibleColumns(PERIOD_COLUMNS, profit, comparing),
              store.periodRows(),
              store.periodTotal(),
            ),
          ],
        },
      ];
      if (store.storeRows().length > 0) {
        result.push({
          name: 'Theo cửa hàng',
          tables: [
            excelTable(
              null,
              visibleColumns(STORE_COLUMNS, profit, false),
              store.storeRows(),
              store.storeTotal(),
            ),
          ],
        });
      }
      result.push({
        name: 'Thuế GTGT',
        tables: [excelTable(null, VAT_COLUMNS, store.vatRows(), store.vatTotal())],
      });
      result.push({
        name: 'Thanh toán',
        tables: [excelTable(null, PAYMENT_COLUMNS, store.paymentRows(), null)],
      });
      return result;
    }
    return {
      reload,
      refresh(): Promise<boolean> {
        kit.filters.applyPeriod();
        return reload();
      },
      setGrouping(grouping: ReportGrouping): Promise<boolean> {
        patchState(store, { grouping });
        return kit.reload();
      },
      setPeriodSort(periodSort: SortState | null): void {
        patchState(store, { periodSort });
      },
      setStoreSort(storeSort: SortState | null): void {
        patchState(store, { storeSort });
      },
      /** Các trang tính: tổng quan, theo thời gian, theo cửa hàng (nếu có), thuế GTGT, thanh toán. */
      sheets,
      export(): Promise<void> {
        return kit.export(kit.request(sheets()));
      },
    };
  }),
);
