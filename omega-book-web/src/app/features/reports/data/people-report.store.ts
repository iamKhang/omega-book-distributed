import { computed } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';

import type { CustomerReportDto, EmployeeReportDto } from '../../../core/api/model';
import {
  CASHIER_COLUMNS,
  GROUP_COLUMNS,
  RANK_COLUMNS,
  SELLER_COLUMNS,
  TOP_COLUMNS,
  customerTiles,
  demographicSeries,
  employeeTiles,
  groupLines,
  memberBillShare,
  rankLines,
  rankPie,
  repeatRate,
  revenuePerCustomer,
  sellerSeries,
  sellerTotals,
  sellersByName,
  topLines,
} from './people-data';
import { SortState, excelTable, sortRows, visibleColumns } from './report-columns';
import { ReportKit } from './report-kit';
import { SummarySheet } from './summary-sheet';

export type CustomerTab = 'rank' | 'demographic' | 'top';

interface CustomerState {
  tab: CustomerTab;
  /** Biểu đồ giới tính, tuổi theo doanh thu thuần (không thì theo số khách mua). */
  byRevenue: boolean;
}

/**
 * Thống kê khách hàng (CustomerReportView của máy quầy): ô số có so sánh, theo hạng, theo giới
 * tính × nhóm tuổi, khách mua nhiều nhất (số điện thoại đã che).
 */
export const CustomerReportStore = signalStore(
  withState<CustomerState>({ tab: 'rank', byRevenue: false }),
  withProps(() => ({
    kit: new ReportKit<CustomerReportDto>({
      title: 'Thống kê khách hàng',
      fileName: 'ThongKeKhachHang',
      withCompare: true,
      fetch: (api, filter, context) =>
        api.reportCustomers(
          {
            ...(filter.storeId ? { storeId: filter.storeId } : {}),
            from: filter.from,
            to: filter.to,
            compare: filter.compare,
          },
          { context },
        ),
      header: (data) => data.header,
    }),
  })),
  withComputed(({ kit, byRevenue }) => {
    const data = kit.data;
    const ranks = computed(() => rankLines(data()?.byRank ?? []));
    const groups = computed(() => groupLines(data()?.byDemographic ?? []));
    return {
      ranks,
      groups,
      empty: computed(() => {
        const t = data()?.totals;
        return data() && (!t || t.billCount === 0) ? 'Không có hoá đơn nào trong kỳ này' : null;
      }),
      tiles: computed(() => {
        const d = data();
        return d?.totals ? customerTiles(d.totals, d.compareTotals ?? null) : null;
      }),
      rankPie: computed(() => rankPie(ranks().rows)),
      demographicChart: computed(() =>
        demographicSeries(groups().rows, data()?.byDemographic ?? [], byRevenue()),
      ),
      top: computed(() => topLines(data()?.topCustomers ?? [])),
    };
  }),
  withMethods((store) => ({
    reload: () => store.kit.reload(),
    refresh: () => store.kit.refresh(),
    setTab(tab: CustomerTab): void {
      patchState(store, { tab });
    },
    setByRevenue(byRevenue: boolean): void {
      patchState(store, { byRevenue });
    },
    export(): Promise<void> {
      const d = store.kit.data();
      if (!d?.totals) {
        return store.kit.export(null);
      }
      const now = d.totals;
      const before = d.compareTotals ?? null;
      const prev = (pick: (f: typeof now) => number) => (before ? pick(before) : null);
      const summary = new SummarySheet(before !== null)
        .add(
          'Số hoá đơn',
          now.billCount,
          prev((f) => f.billCount),
          'INTEGER',
        )
        .add(
          'Hoá đơn có khách thành viên',
          now.memberBillCount,
          prev((f) => f.memberBillCount),
          'INTEGER',
        )
        .add(
          'Tỉ lệ hoá đơn có khách thành viên (%)',
          memberBillShare(now),
          prev(memberBillShare),
          'PERCENT',
        )
        .add(
          'Doanh thu thuần',
          now.netRevenue,
          prev((f) => f.netRevenue),
          'MONEY',
        )
        .add(
          'Doanh thu thuần của khách thành viên',
          now.memberNetRevenue,
          prev((f) => f.memberNetRevenue),
          'MONEY',
        )
        .add(
          'Khách thành viên mua hàng',
          now.customers,
          prev((f) => f.customers),
          'INTEGER',
        )
        .add(
          'Khách mới (mua lần đầu)',
          now.newCustomers,
          prev((f) => f.newCustomers),
          'INTEGER',
        )
        .add(
          'Khách quay lại (đã mua trước kỳ)',
          now.returningCustomers,
          prev((f) => f.returningCustomers),
          'INTEGER',
        )
        .add(
          'Khách mua từ 2 hoá đơn',
          now.repeatCustomers,
          prev((f) => f.repeatCustomers),
          'INTEGER',
        )
        .add('Tỉ lệ mua lại (%)', repeatRate(now), prev(repeatRate), 'PERCENT')
        .add('Doanh thu thuần / khách', revenuePerCustomer(now), prev(revenuePerCustomer), 'MONEY');
      const ranks = store.ranks();
      const groups = store.groups();
      return store.kit.export(
        store.kit.request([
          summary.sheet(),
          {
            name: 'Theo hạng',
            tables: [
              excelTable('Theo hạng thành viên hiện tại', RANK_COLUMNS, ranks.rows, ranks.total),
            ],
          },
          {
            name: 'Theo giới tính, tuổi',
            tables: [
              excelTable(
                'Theo giới tính, nhóm tuổi (tuổi tại ngày cuối kỳ)',
                GROUP_COLUMNS,
                groups.rows,
                groups.total,
              ),
            ],
          },
          {
            name: 'Khách mua nhiều nhất',
            tables: [
              excelTable(
                'Khách mua nhiều nhất (số điện thoại đã che)',
                TOP_COLUMNS,
                store.top(),
                null,
              ),
            ],
          },
        ]),
      );
    },
  })),
);

export type EmployeeTab = 'sellers' | 'cashiers';

interface EmployeeState {
  tab: EmployeeTab;
  sellerSort: SortState | null;
  cashierSort: SortState | null;
}

/**
 * Thống kê nhân viên (EmployeeReportView của máy quầy): bán hàng theo người bán (sắp theo tên,
 * không xếp hạng) và ca thu ngân (cần quyền xem quỹ tiền mặt, máy chủ trả `cashiers = null` nếu
 * không có).
 */
export const EmployeeReportStore = signalStore(
  withState<EmployeeState>({ tab: 'sellers', sellerSort: null, cashierSort: null }),
  withProps(() => ({
    kit: new ReportKit<EmployeeReportDto>({
      title: 'Thống kê nhân viên',
      fileName: 'ThongKeNhanVien',
      withCompare: false,
      fetch: (api, filter, context) =>
        api.reportEmployees(
          {
            ...(filter.storeId ? { storeId: filter.storeId } : {}),
            from: filter.from,
            to: filter.to,
          },
          { context },
        ),
      header: (data) => data.header,
    }),
  })),
  withComputed(({ kit, sellerSort, cashierSort }) => {
    const data = kit.data;
    const profit = computed(() => !!data()?.header?.profitVisible);
    const sellers = computed(() => sellersByName(data()?.sellers ?? []));
    return {
      profit,
      hasCashiers: computed(
        () => !!data() && data()!.cashiers !== undefined && data()!.cashiers !== null,
      ),
      empty: computed(() =>
        data() && sellers().length === 0 ? 'Không có nhân viên nào bán hàng trong kỳ này' : null,
      ),
      tiles: computed(() => (data() ? employeeTiles(sellers(), profit()) : null)),
      chart: computed(() => sellerSeries(sellers(), !!data()?.header?.allStores)),
      sellers: computed(() => sortRows(sellers(), SELLER_COLUMNS, sellerSort())),
      sellerTotals: computed(() => (data() ? sellerTotals(sellers(), profit()) : '')),
      cashiers: computed(() => sortRows(data()?.cashiers ?? [], CASHIER_COLUMNS, cashierSort())),
    };
  }),
  withMethods((store) => ({
    reload: () => store.kit.reload(),
    refresh: () => store.kit.refresh(),
    setTab(tab: EmployeeTab): void {
      patchState(store, { tab });
    },
    setSellerSort(sellerSort: SortState | null): void {
      patchState(store, { sellerSort });
    },
    setCashierSort(cashierSort: SortState | null): void {
      patchState(store, { cashierSort });
    },
    export(): Promise<void> {
      const d = store.kit.data();
      if (!d) {
        return store.kit.export(null);
      }
      const sheets = [
        {
          name: 'Người bán',
          tables: [
            excelTable(
              null,
              visibleColumns(SELLER_COLUMNS, store.profit(), false),
              store.sellers(),
              null,
            ),
          ],
        },
      ];
      const lines = [store.sellerTotals()];
      if (store.hasCashiers()) {
        sheets.push({
          name: 'Ca thu ngân',
          tables: [excelTable(null, CASHIER_COLUMNS, store.cashiers(), null)],
        });
      } else {
        lines.push('Không có số liệu ca thu ngân (cần quyền xem quỹ tiền mặt)');
      }
      return store.kit.export(store.kit.request(sheets, lines));
    },
  })),
);
