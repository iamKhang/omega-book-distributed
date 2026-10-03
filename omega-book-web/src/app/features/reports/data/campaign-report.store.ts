import { computed } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';

import type { PromotionReportDto, VoucherReportDto } from '../../../core/api/model';
import {
  BATCH_COLUMNS,
  BILL_COLUMNS,
  PROMOTION_COLUMNS,
  VAT_COLUMNS,
  billPie,
  limitNote,
  promotionChart,
  promotionDiscount,
  promotionGroups,
  voucherChart,
  voucherGroups,
  vatRows,
} from './campaign-data';
import { SortState, excelTable, sortRows } from './report-columns';
import { money, number, percent, share } from './report-format';
import { ReportKit } from './report-kit';

const scope = (filter: { storeId: string | null; from: string; to: string }) => ({
  ...(filter.storeId ? { storeId: filter.storeId } : {}),
  from: filter.from,
  to: filter.to,
});

/**
 * Thống kê khuyến mãi (PromotionReportView của máy quầy): hoá đơn có / không có khuyến mãi, các
 * chương trình giảm nhiều nhất, bảng từng chương trình. Không có kỳ so sánh.
 */
export const PromotionReportStore = signalStore(
  withState<{ sort: SortState | null }>({ sort: { column: 'Tiền giảm', order: 'desc' } }),
  withProps(() => ({
    kit: new ReportKit<PromotionReportDto>({
      title: 'Thống kê khuyến mãi',
      fileName: 'ThongKeKhuyenMai',
      withCompare: false,
      fetch: (api, filter, context) => api.reportPromotions(scope(filter), { context }),
      header: (data) => data.header,
    }),
  })),
  withComputed(({ kit, sort }) => {
    const data = kit.data;
    const groups = computed(() => {
      const d = data();
      return d ? promotionGroups(d) : null;
    });
    const discount = computed(() => {
      const d = data();
      return d ? promotionDiscount(d) : 0;
    });
    const programs = computed(
      () => (data()?.rows ?? []).filter((r) => r.discountAmount > 0).length,
    );
    return {
      groups,
      billRows: computed(() => groups()?.slice(0, 2) ?? []),
      billTotal: computed(() => groups()?.[2] ?? null),
      empty: computed(() => {
        const g = groups();
        return g && g[2].bills === 0 ? 'Không có hoá đơn nào trong kỳ này' : null;
      }),
      tiles: computed(() => {
        const d = data();
        const g = groups();
        if (!d || !g) {
          return null;
        }
        const withShare = g[0].billShare;
        const average = g[0].bills === 0 ? null : g[0].sales / g[0].bills;
        return {
          bills: {
            value: number(d.billsWithPromotion),
            detail: withShare === null ? '' : percent(withShare) + ' số hoá đơn trong kỳ',
            delta: null,
          },
          discount: {
            value: money(discount()),
            detail: 'Doanh số hoá đơn có khuyến mãi: ' + money(d.salesWithPromotion),
            delta: null,
          },
          programs: {
            value: number((d.rows ?? []).length),
            detail: average === null ? '' : 'Trung bình hoá đơn có khuyến mãi: ' + money(average),
            delta: null,
          },
        };
      }),
      pie: computed(() => {
        const g = groups();
        return g ? billPie(g) : [];
      }),
      chart: computed(() => {
        const d = data();
        return d ? promotionChart(d) : [];
      }),
      chartNote: computed(() => limitNote(programs(), 'chương trình')),
      rows: computed(() => sortRows(data()?.rows ?? [], PROMOTION_COLUMNS, sort())),
      tableTitle: computed(() => {
        const d = data();
        return d
          ? `Các chương trình khuyến mãi: ${number((d.rows ?? []).length)} chương trình  ·  tổng tiền giảm ${money(discount())}`
          : 'Các chương trình khuyến mãi';
      }),
    };
  }),
  withMethods((store) => ({
    reload: () => store.kit.reload(),
    refresh: () => store.kit.refresh(),
    setSort(sort: SortState | null): void {
      patchState(store, { sort });
    },
    export(): Promise<void> {
      const g = store.groups();
      const request = g
        ? store.kit.request(
            [
              {
                name: 'Khuyến mãi',
                tables: [
                  excelTable(
                    'Hoá đơn có và không có khuyến mãi',
                    BILL_COLUMNS,
                    g.slice(0, 2),
                    g[2],
                  ),
                  excelTable('Các chương trình khuyến mãi', PROMOTION_COLUMNS, store.rows(), null),
                ],
              },
            ],
            ['Theo ngày thanh toán, chưa trừ hàng trả; chỉ có số liệu từ giai đoạn 6'],
          )
        : null;
      return store.kit.export(request);
    },
  })),
);

/**
 * Thống kê voucher (VoucherReportView của máy quầy): hoá đơn có / không có mã, tiền voucher đã
 * giảm theo thuế suất, các đợt giảm nhiều nhất, bảng từng đợt phát hành. Không có kỳ so sánh.
 */
export const VoucherReportStore = signalStore(
  withState<{ sort: SortState | null }>({ sort: { column: 'Tiền giảm', order: 'desc' } }),
  withProps(() => ({
    kit: new ReportKit<VoucherReportDto>({
      title: 'Thống kê voucher',
      fileName: 'ThongKeVoucher',
      withCompare: false,
      fetch: (api, filter, context) => api.reportVouchers(scope(filter), { context }),
      header: (data) => data.header,
    }),
  })),
  withComputed(({ kit, sort }) => {
    const data = kit.data;
    const groups = computed(() => {
      const d = data();
      return d ? voucherGroups(d) : null;
    });
    const batches = computed(() => (data()?.rows ?? []).filter((r) => r.discountAmount > 0).length);
    return {
      groups,
      billRows: computed(() => groups()?.slice(0, 2) ?? []),
      billTotal: computed(() => groups()?.[2] ?? null),
      empty: computed(() => {
        const d = data();
        const g = groups();
        return d && g && g[2].bills === 0 && (d.rows ?? []).length === 0
          ? 'Không có hoá đơn hay mã voucher nào trong kỳ này'
          : null;
      }),
      tiles: computed(() => {
        const d = data();
        const g = groups();
        if (!d || !g) {
          return null;
        }
        const rows = d.rows ?? [];
        const issued = rows.reduce((s, r) => s + r.issued, 0);
        const used = rows.reduce((s, r) => s + r.used, 0);
        const rate = share(used, issued);
        const average = d.billsWithVoucher === 0 ? null : d.salesWithVoucher / d.billsWithVoucher;
        return {
          bills: {
            value: number(d.billsWithVoucher),
            detail: g[0].billShare === null ? '' : percent(g[0].billShare) + ' số hoá đơn trong kỳ',
            delta: null,
          },
          discount: {
            value: money(d.voucherDiscount),
            detail: average === null ? '' : 'Trung bình hoá đơn có mã: ' + money(average),
            delta: null,
          },
          codes: {
            value: `${number(used)} / ${number(issued)}`,
            detail:
              rate === null ? 'Không có mã phát hành trong kỳ' : 'Tỉ lệ dùng ' + percent(rate),
            delta: null,
          },
        };
      }),
      pie: computed(() => {
        const g = groups();
        return g ? billPie(g) : [];
      }),
      vatRows: computed(() => {
        const d = data();
        return d ? vatRows(d) : [];
      }),
      vatTotal: computed(() => {
        const d = data();
        return d ? { label: 'Tổng', amount: d.voucherDiscount } : null;
      }),
      chart: computed(() => {
        const d = data();
        return d ? voucherChart(d) : [];
      }),
      chartNote: computed(() => limitNote(batches(), 'đợt')),
      rows: computed(() => sortRows(data()?.rows ?? [], BATCH_COLUMNS, sort())),
      tableTitle: computed(() => {
        const d = data();
        return d
          ? `Các đợt phát hành voucher: ${number((d.rows ?? []).length)} đợt  ·  tổng tiền voucher đã giảm ${money(d.voucherDiscount)}`
          : 'Các đợt phát hành voucher';
      }),
    };
  }),
  withMethods((store) => ({
    reload: () => store.kit.reload(),
    refresh: () => store.kit.refresh(),
    setSort(sort: SortState | null): void {
      patchState(store, { sort });
    },
    export(): Promise<void> {
      const g = store.groups();
      const request = g
        ? store.kit.request(
            [
              {
                name: 'Voucher',
                tables: [
                  excelTable(
                    'Hoá đơn có và không có mã voucher',
                    BILL_COLUMNS,
                    g.slice(0, 2),
                    g[2],
                  ),
                  excelTable(
                    'Tiền voucher đã giảm theo thuế suất',
                    VAT_COLUMNS,
                    store.vatRows(),
                    store.vatTotal(),
                  ),
                  excelTable('Các đợt phát hành voucher', BATCH_COLUMNS, store.rows(), null),
                ],
              },
            ],
            ['Hoá đơn theo ngày thanh toán, chưa trừ hàng trả; chỉ có số liệu từ giai đoạn 10'],
          )
        : null;
      return store.kit.export(request);
    },
  })),
);
