import type {
  PromotionKind,
  PromotionReportDto,
  PromotionReportRow,
  VoucherBatchStatus,
  VoucherReportDto,
  VoucherReportRow,
} from '../../../core/api/model';
import { ChartSeries, point, top, uniqueCategories } from './chart-data';
import { ReportColumn, integer, moneyColumn, percentColumn, text } from './report-columns';
import { money, number, percent, share, voucherVatRate } from './report-format';

/**
 * Số liệu của thống kê khuyến mãi và voucher (CampaignData của máy quầy): so sánh hoá đơn có / không
 * có, tiền giảm theo thuế suất, điểm biểu đồ. Hàm thuần, kiểm thử được.
 */

/** Số chương trình / đợt nhiều nhất trên biểu đồ tiền giảm (đủ danh sách ở bảng). */
export const CHART_LIMIT = 10;

/** Một dòng so sánh hoá đơn có / không có khuyến mãi (voucher). */
export interface BillGroup {
  readonly label: string;
  readonly bills: number;
  readonly billShare: number | null;
  readonly sales: number;
}

export const groupAverage = (g: BillGroup) => (g.bills === 0 ? null : g.sales / g.bills);

export interface VatRow {
  readonly label: string;
  readonly amount: number;
}

/** Hai dòng có / không có và dòng tổng (thứ ba). */
export function billGroups(
  withLabel: string,
  withBills: number,
  withSales: number,
  withoutLabel: string,
  withoutBills: number,
  withoutSales: number,
): [BillGroup, BillGroup, BillGroup] {
  const bills = withBills + withoutBills;
  return [
    { label: withLabel, bills: withBills, billShare: share(withBills, bills), sales: withSales },
    {
      label: withoutLabel,
      bills: withoutBills,
      billShare: share(withoutBills, bills),
      sales: withoutSales,
    },
    { label: 'Tổng', bills, billShare: bills === 0 ? null : 100, sales: withSales + withoutSales },
  ];
}

export function promotionGroups(data: PromotionReportDto) {
  return billGroups(
    'Có khuyến mãi',
    data.billsWithPromotion,
    data.salesWithPromotion,
    'Không có khuyến mãi',
    data.billsWithoutPromotion,
    data.salesWithoutPromotion,
  );
}

export function voucherGroups(data: VoucherReportDto) {
  return billGroups(
    'Có dùng mã voucher',
    data.billsWithVoucher,
    data.salesWithVoucher,
    'Không dùng mã voucher',
    data.billsWithoutVoucher,
    data.salesWithoutVoucher,
  );
}

/** Biểu đồ tròn số hoá đơn có / không có (hai dòng đầu). */
export function billPie(groups: readonly BillGroup[]): ChartSeries[] {
  return [
    {
      name: 'Số hoá đơn',
      points: groups
        .slice(0, 2)
        .map((g) =>
          point(
            g.label,
            g.bills,
            `${g.label}: ${number(g.bills)} hoá đơn` +
              (g.billShare === null ? '' : ` (${percent(g.billShare)})`) +
              `\nDoanh số: ${money(g.sales)}`,
          ),
        ),
    },
  ];
}

export function vatRows(data: VoucherReportDto): VatRow[] {
  return (data.discountByVat ?? []).map((l) => ({
    label: voucherVatRate(l.rate),
    amount: l.discountAmount,
  }));
}

export function promotionDiscount(data: PromotionReportDto): number {
  return (data.rows ?? []).reduce((s, r) => s + r.discountAmount, 0);
}

/** Các dòng tiền giảm nhiều nhất, lớn nhất trước (dòng giảm 0 bỏ qua). */
function topDiscount<T>(
  rows: readonly T[],
  discount: (row: T) => number,
  name: (row: T) => string,
  detail: (row: T) => string,
): ChartSeries[] {
  const sorted = rows.filter((r) => discount(r) > 0).sort((a, b) => discount(b) - discount(a));
  const points = sorted.map((r) =>
    point(name(r), discount(r), `${name(r)}\nTiền giảm: ${money(discount(r))}\n${detail(r)}`),
  );
  return [{ name: 'Tiền giảm', points: top(uniqueCategories(points), CHART_LIMIT) }];
}

export function promotionChart(data: PromotionReportDto): ChartSeries[] {
  return topDiscount(
    data.rows ?? [],
    (r) => r.discountAmount,
    (r) => r.name ?? r.promotionId ?? '',
    (r) => `${r.promotionId} · ${number(r.billCount)} hoá đơn`,
  );
}

export function voucherChart(data: VoucherReportDto): ChartSeries[] {
  return topDiscount(
    data.rows ?? [],
    (r) => r.discountAmount,
    (r) => r.name ?? r.batchId ?? '',
    (r) => `${r.batchId} · đã dùng ${number(r.used)} mã`,
  );
}

/** Ghi chú dưới biểu đồ khi bị cắt bớt, rỗng nếu đủ. */
export function limitNote(total: number, unit: string): string {
  return total > CHART_LIMIT
    ? `Biểu đồ hiện ${CHART_LIMIT} ${unit} giảm nhiều nhất trên tổng số ${total}; đủ danh sách ở bảng bên dưới`
    : '';
}

const PROMOTION_KINDS: Record<PromotionKind, string> = {
  PRODUCT: 'Khuyến mãi sản phẩm',
  ORDER: 'Khuyến mãi hoá đơn',
};

const BATCH_STATUSES: Record<VoucherBatchStatus, string> = {
  DRAFT: 'Nháp',
  ACTIVE: 'Đang chạy',
  ENDED: 'Hết hạn',
  STOPPED: 'Đã dừng',
};

export const useRate = (r: VoucherReportRow) => (r.issued === 0 ? null : (r.used * 100) / r.issued);

export const BILL_COLUMNS: ReportColumn<BillGroup>[] = [
  text('Hoá đơn', (g) => g.label),
  integer('Số hoá đơn', (g) => g.bills),
  percentColumn('Tỉ lệ hoá đơn', (g) => g.billShare),
  moneyColumn('Doanh số (gồm VAT)', (g) => g.sales),
  moneyColumn('Trung bình / hoá đơn', groupAverage),
];

export const PROMOTION_COLUMNS: ReportColumn<PromotionReportRow>[] = [
  text('Mã chương trình', (r) => r.promotionId),
  text('Tên chương trình', (r) => r.name),
  text('Loại', (r) => (r.kind ? PROMOTION_KINDS[r.kind] : null)),
  integer('Số hoá đơn', (r) => r.billCount),
  integer('Số lượng hàng', (r) => (r.kind === 'ORDER' ? null : r.quantity)),
  moneyColumn('Tiền giảm', (r) => r.discountAmount),
  moneyColumn('Doanh số được giảm (gồm VAT)', (r) => r.salesAmount),
  moneyColumn('Trung bình / hoá đơn', (r) => (r.billCount === 0 ? 0 : r.salesAmount / r.billCount)),
];

export const VAT_COLUMNS: ReportColumn<VatRow>[] = [
  text('Thuế suất', (r) => r.label),
  moneyColumn('Tiền voucher đã giảm (gồm VAT)', (r) => r.amount),
];

export const BATCH_COLUMNS: ReportColumn<VoucherReportRow>[] = [
  text('Mã đợt', (r) => r.batchId),
  text('Tên đợt', (r) => r.name),
  text('Trạng thái', (r) => (r.status ? BATCH_STATUSES[r.status] : null)),
  integer('Mã tạo', (r) => r.created),
  integer('Phát hành', (r) => r.issued),
  integer('Đã dùng', (r) => r.used),
  percentColumn('Tỉ lệ dùng', useRate),
  integer('Hết hạn chưa dùng', (r) => r.expiredUnused),
  integer('Đã huỷ', (r) => r.cancelled),
  moneyColumn('Tiền giảm', (r) => r.discountAmount),
  moneyColumn('Doanh số hoá đơn có mã (gồm VAT)', (r) => r.salesAmount),
  moneyColumn('Trung bình / hoá đơn', (r) =>
    r.billCount === 0 ? null : r.salesAmount / r.billCount,
  ),
];
