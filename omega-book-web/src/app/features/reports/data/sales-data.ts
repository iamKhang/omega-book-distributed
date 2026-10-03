import type {
  ReportCompare,
  SalesFigures,
  SalesPoint,
  SalesReportDto,
  Sheet,
} from '../../../core/api/model';
import { ChartPoint, ChartSeries, point, uniqueCategories } from './chart-data';
import {
  ReportColumn,
  compareOnly,
  integer,
  moneyColumn,
  percentColumn,
  profitOnly,
  text,
  whenEmpty,
} from './report-columns';
import {
  Tile,
  change,
  chartLabel,
  compareName,
  countDelta,
  decimal,
  decimalDelta,
  money,
  moneyDelta,
  nonZero,
  number,
  percent,
  range,
  salesVatRate,
  sameYear,
  share,
  tableLabel,
  tile,
} from './report-format';
import { SummarySheet } from './summary-sheet';

/**
 * Số liệu doanh thu máy chủ trả về thành dòng bảng, điểm biểu đồ, ô số (SalesData của máy quầy,
 * không dính giao diện để test riêng).
 */

/** Trung bình một hoá đơn (gồm VAT), như SalesFigures.averageBill. */
export const averageBill = (f: SalesFigures) =>
  f.billCount === 0 ? 0 : f.salesAmount / f.billCount;
/** Số lượng trung bình một hoá đơn. */
export const averageQuantity = (f: SalesFigures) =>
  f.billCount === 0 ? 0 : f.quantitySold / f.billCount;
/** % lợi nhuận gộp trên doanh thu có giá vốn; `null` khi không có quyền hoặc chưa có doanh thu. */
export function grossMargin(f: { grossProfit?: number; costedRevenue?: number }): number | null {
  return f.grossProfit === undefined ||
    f.grossProfit === null ||
    !f.costedRevenue ||
    f.costedRevenue === 0
    ? null
    : (f.grossProfit * 100) / f.costedRevenue;
}

/** Một dòng của bảng theo thời gian hoặc theo cửa hàng. */
export interface Line {
  readonly label: string;
  /** Khoảng ngày (dòng theo thời gian), `null` với dòng cửa hàng, dòng tổng. */
  readonly point: SalesPoint | null;
  readonly figures: SalesFigures;
  readonly compareLabel: string | null;
  readonly compare: SalesFigures | null;
}

export function revenueChange(line: Line): number | null {
  return line.compare === null ? null : change(line.figures.netRevenue, line.compare.netRevenue);
}

export interface VatLine {
  readonly label: string;
  readonly netSalesAmount: number;
  readonly netRevenue: number;
  readonly vat: number;
}

export interface PaymentLine {
  readonly label: string;
  readonly count: number | null;
  readonly amount: number | null;
}

const EMPTY: SalesFigures = {
  billCount: 0,
  exchangeAmount: 0,
  grossAmount: 0,
  netRevenue: 0,
  netSalesAmount: 0,
  orderDiscount: 0,
  productDiscount: 0,
  quantityExchanged: 0,
  quantityReturned: 0,
  quantitySold: 0,
  returnAmount: 0,
  returnCount: 0,
  salesAmount: 0,
  vat: 0,
  voucherDiscount: 0,
};

export const totalsOf = (data: SalesReportDto): SalesFigures => data.totals ?? EMPTY;

/** Các cột của chuỗi số liệu (tài liệu thống kê mục 3.1). */
export function figureColumns(labelName: string, withCompare: boolean): ReportColumn<Line>[] {
  const f = (pick: (figures: SalesFigures) => unknown) => (line: Line) => pick(line.figures);
  const columns: ReportColumn<Line>[] = [
    text(labelName, (l) => l.label),
    integer(
      'Số hoá đơn',
      f((x) => x.billCount),
    ),
    moneyColumn(
      'Tiền hàng',
      f((x) => x.grossAmount),
    ),
    moneyColumn(
      'Giảm giá sản phẩm',
      f((x) => x.productDiscount),
    ),
    moneyColumn(
      'Giảm giá hoá đơn',
      f((x) => x.orderDiscount),
    ),
    moneyColumn(
      'Giảm voucher',
      f((x) => x.voucherDiscount),
    ),
    moneyColumn(
      'Doanh số bán',
      f((x) => x.salesAmount),
    ),
    moneyColumn(
      'Hàng trả',
      f((x) => x.returnAmount),
    ),
    moneyColumn(
      'Hàng giao khi đổi',
      f((x) => x.exchangeAmount),
    ),
    moneyColumn(
      'Doanh số thuần',
      f((x) => x.netSalesAmount),
    ),
    moneyColumn(
      'Thuế GTGT',
      f((x) => x.vat),
    ),
    moneyColumn(
      'Doanh thu thuần',
      f((x) => x.netRevenue),
    ),
    profitOnly(
      moneyColumn(
        'Giá vốn',
        f((x) => x.cost),
      ),
    ),
    profitOnly(
      moneyColumn(
        'Lợi nhuận gộp',
        f((x) => x.grossProfit),
      ),
    ),
    profitOnly(
      percentColumn(
        '% lợi nhuận gộp',
        f((x) => grossMargin(x)),
      ),
    ),
    profitOnly(
      moneyColumn(
        'Doanh thu chưa có giá vốn',
        f((x) => x.uncostedRevenue),
      ),
    ),
  ];
  if (withCompare) {
    columns.push(
      compareOnly(
        whenEmpty(
          text('Kỳ so sánh', (l) => l.compareLabel),
          'Không có ngày tương ứng',
        ),
      ),
      compareOnly(moneyColumn('Doanh thu thuần kỳ so sánh', (l) => l.compare?.netRevenue)),
      compareOnly(percentColumn('Thay đổi doanh thu thuần', revenueChange)),
    );
  }
  return columns;
}

export const PERIOD_COLUMNS = figureColumns('Thời gian', true);
export const STORE_COLUMNS = figureColumns('Cửa hàng', false);

export const VAT_COLUMNS: ReportColumn<VatLine>[] = [
  text('Thuế suất', (l) => l.label),
  moneyColumn('Doanh số thuần (gồm VAT)', (l) => l.netSalesAmount),
  moneyColumn('Doanh thu chưa thuế', (l) => l.netRevenue),
  moneyColumn('Tiền thuế GTGT', (l) => l.vat),
];

export const PAYMENT_COLUMNS: ReportColumn<PaymentLine>[] = [
  text('Khoản', (l) => l.label),
  integer('Số chứng từ', (l) => l.count),
  moneyColumn('Số tiền (gồm VAT)', (l) => l.amount),
];

/** Dòng bảng theo thời gian; cột kỳ so sánh lấy đúng nhóm cùng vị trí. */
export function periodLines(data: SalesReportDto): Line[] {
  const series = data.series ?? [];
  const compareSeries = data.compareSeries ?? [];
  return series.map((p, i) => {
    const other = i < compareSeries.length ? compareSeries[i] : null;
    return {
      label: tableLabel(data.grouping, p),
      point: p,
      figures: p.figures ?? EMPTY,
      compareLabel: other ? range(other.from, other.to) : null,
      compare: other ? (other.figures ?? EMPTY) : null,
    };
  });
}

export function totalLine(data: SalesReportDto): Line {
  const comparing = !!data.compareTotals;
  return {
    label: 'Tổng',
    point: null,
    figures: totalsOf(data),
    compareLabel: comparing ? range(data.header?.compareFrom, data.header?.compareTo) : null,
    compare: data.compareTotals ?? null,
  };
}

/** Bảng theo cửa hàng: chỉ khi xem nhiều hơn một cửa hàng. */
export function storeLines(data: SalesReportDto): Line[] {
  const stores = data.byStore ?? [];
  if (stores.length <= 1) {
    return [];
  }
  return stores.map((s) => ({
    label: s.storeName ?? 'Không rõ cửa hàng',
    point: null,
    figures: s.figures ?? EMPTY,
    compareLabel: null,
    compare: null,
  }));
}

export function storeTotal(data: SalesReportDto): Line {
  return { label: 'Tổng', point: null, figures: totalsOf(data), compareLabel: null, compare: null };
}

export function vatLines(data: SalesReportDto): VatLine[] {
  return (data.byVatRate ?? []).map((l) => ({
    label: salesVatRate(l.rate),
    netSalesAmount: l.netSalesAmount,
    netRevenue: l.netRevenue,
    vat: l.vat,
  }));
}

export function vatTotal(data: SalesReportDto): VatLine {
  const t = totalsOf(data);
  return { label: 'Tổng', netSalesAmount: t.netSalesAmount, netRevenue: t.netRevenue, vat: t.vat };
}

export function paymentLines(data: SalesReportDto): PaymentLine[] {
  const p = data.payments;
  if (!p) {
    return [];
  }
  return [
    { label: 'Hoá đơn thanh toán tiền mặt', count: p.cashBills, amount: p.cashSales },
    { label: 'Hoá đơn thanh toán ATM', count: p.atmBills, amount: p.atmSales },
    { label: 'Hoá đơn chuyển khoản PayOS', count: p.payosBills, amount: p.payosSales },
    { label: 'Hoá đơn ví MoMo', count: p.momoBills, amount: p.momoSales },
    { label: 'Khách trả thêm khi đổi hàng bằng tiền mặt', count: null, amount: p.exchangeCash },
    { label: 'Khách trả thêm khi đổi hàng bằng ATM', count: null, amount: p.exchangeAtm },
    {
      label: 'Hoàn tiền đã chuyển khoản cho khách trong kỳ',
      count: null,
      amount: p.refundsTransferred,
    },
    { label: 'Hoàn tiền qua ví MoMo trong kỳ', count: null, amount: p.refundsGateway },
    {
      label: 'Đơn đổi trả đang chờ duyệt (hiện tại, chưa tính vào doanh thu)',
      count: p.pendingReturns,
      amount: null,
    },
  ];
}

/**
 * Hai chuỗi của biểu đồ doanh thu thuần: kỳ này và (khi so sánh) kỳ so sánh, cùng nhóm trên trục.
 * Điểm kỳ so sánh không có nhóm tương ứng (29–31/3 so với tháng 2) vẽ 0 và ghi rõ trong chú thích.
 * Chỉ số điểm là vị trí trong chuỗi kỳ này (bấm để xem chứng từ).
 */
export function chartSeries(data: SalesReportDto, compare: ReportCompare | null): ChartSeries[] {
  const series = data.series ?? [];
  const compareSeries = data.compareSeries ?? [];
  const same = sameYear(series);
  const comparing = !!data.compareTotals;
  const now: ChartPoint[] = [];
  const before: ChartPoint[] = [];
  series.forEach((p, i) => {
    const category = chartLabel(data.grouping, p, same);
    const value = p.figures?.netRevenue ?? 0;
    now.push(
      point(
        category,
        value,
        `${range(p.from, p.to)}\nDoanh thu thuần: ${money(value)}\n` +
          `${number(p.figures?.billCount ?? 0)} hoá đơn · bấm để xem chứng từ`,
        i,
      ),
    );
    if (comparing) {
      const other = i < compareSeries.length ? compareSeries[i] : null;
      const previous = other?.figures?.netRevenue ?? 0;
      before.push(
        point(
          category,
          previous,
          other
            ? `${range(other.from, other.to)}\nDoanh thu thuần: ${money(previous)}`
            : 'Không có ngày tương ứng',
          i,
        ),
      );
    }
  });
  const unique = uniqueCategories(now);
  const result: ChartSeries[] = [{ name: 'Kỳ này', points: unique }];
  if (comparing) {
    result.push({
      name: compare ? compareName(compare) : 'Kỳ so sánh',
      points: before.map((p, i) => ({ ...p, category: unique[i].category })),
    });
  }
  return result;
}

function pie(name: string, amount: number, count: number, total: number): ChartPoint {
  const part = share(amount, total);
  return point(
    name,
    amount,
    `${name}: ${money(amount)} · ${number(count)} hoá đơn` +
      (part === null ? '' : ` · ${percent(part)}`),
  );
}

/** Tỉ trọng tiền mặt / ATM / PayOS / MoMo của hoá đơn (cổng chỉ hiện khi có). */
export function paymentSeries(data: SalesReportDto): ChartSeries[] {
  const p = data.payments;
  if (!p) {
    return [];
  }
  const total = p.cashSales + p.atmSales + p.payosSales + p.momoSales;
  const points = [
    pie('Tiền mặt', p.cashSales, p.cashBills, total),
    pie('ATM', p.atmSales, p.atmBills, total),
  ];
  if (p.payosBills > 0) {
    points.push(pie('PayOS', p.payosSales, p.payosBills, total));
  }
  if (p.momoBills > 0) {
    points.push(pie('MoMo', p.momoSales, p.momoBills, total));
  }
  return [{ name: 'Thanh toán', points }];
}

// ---------------------------------------------------------------- ô số

type Figures = SalesFigures | null | undefined;

export function revenueTile(now: SalesFigures, before: Figures): Tile {
  return tile(
    money(now.netRevenue),
    'Gồm VAT: ' + money(now.netSalesAmount),
    moneyDelta(now.netRevenue, before?.netRevenue, true),
  );
}

export function billsTile(now: SalesFigures, before: Figures): Tile {
  return tile(
    number(now.billCount),
    number(now.returnCount) + ' đơn đổi trả đã duyệt',
    countDelta(now.billCount, before?.billCount, true),
  );
}

export function averageTile(now: SalesFigures, before: Figures): Tile {
  return tile(
    money(averageBill(now)),
    'Doanh số bán gồm VAT',
    moneyDelta(averageBill(now), before ? averageBill(before) : null, true),
  );
}

export function quantityTile(now: SalesFigures, before: Figures): Tile {
  return tile(
    decimal(averageQuantity(now), 2),
    'Tổng: ' + number(now.quantitySold) + ' sản phẩm',
    decimalDelta(averageQuantity(now), before ? averageQuantity(before) : null, 2, true),
  );
}

export function returnsTile(now: SalesFigures, before: Figures): Tile {
  const part = share(now.returnAmount, now.salesAmount);
  return tile(
    money(now.returnAmount),
    part === null ? '' : percent(part) + ' doanh số bán',
    moneyDelta(now.returnAmount, before?.returnAmount, false),
  );
}

/** Lợi nhuận gộp; `null` khi không có quyền xem. */
export function profitTile(now: SalesFigures, before: Figures): Tile | null {
  if (now.grossProfit === undefined || now.grossProfit === null) {
    return null;
  }
  const margin = grossMargin(now);
  return tile(
    money(now.grossProfit),
    margin === null ? '' : 'Tỉ suất ' + percent(margin),
    moneyDelta(now.grossProfit, before?.grossProfit, true),
  );
}

/** Cảnh báo doanh thu chưa có giá vốn, `null` nếu không cần. */
export function uncostedWarning(totals: SalesFigures, profit: boolean): string | null {
  if (!profit || !nonZero(totals.uncostedRevenue)) {
    return null;
  }
  return (
    'Doanh thu chưa có giá vốn: ' +
    money(totals.uncostedRevenue) +
    ' (hoá đơn trước khi có thẻ kho, sản phẩm chưa từng nhập): không tính vào giá vốn, lợi nhuận gộp' +
    ' và tỉ suất lợi nhuận'
  );
}

export function emptyMessage(data: SalesReportDto): string | null {
  const t = totalsOf(data);
  return t.billCount === 0 && t.returnCount === 0
    ? 'Không có hoá đơn hay đơn đổi trả nào trong kỳ này'
    : null;
}

/** Trang "Tổng quan" của file Excel: kỳ này, kỳ so sánh và % thay đổi (khi có so sánh). */
export function summarySheet(data: SalesReportDto): Sheet {
  const now = totalsOf(data);
  const before = data.compareTotals ?? null;
  const prev = <V>(pick: (f: SalesFigures) => V) => (before ? pick(before) : null);
  const sheet = new SummarySheet(before !== null)
    .add(
      'Doanh thu thuần (chưa VAT)',
      now.netRevenue,
      prev((f) => f.netRevenue),
      'MONEY',
    )
    .add(
      'Doanh số thuần (gồm VAT)',
      now.netSalesAmount,
      prev((f) => f.netSalesAmount),
      'MONEY',
    )
    .add(
      'Doanh số bán (gồm VAT)',
      now.salesAmount,
      prev((f) => f.salesAmount),
      'MONEY',
    )
    .add(
      'Số hoá đơn',
      now.billCount,
      prev((f) => f.billCount),
      'INTEGER',
    )
    .add('Trung bình một hoá đơn (gồm VAT)', averageBill(now), prev(averageBill), 'MONEY')
    .add('Số lượng trung bình một hoá đơn', averageQuantity(now), prev(averageQuantity), 'DECIMAL')
    .add(
      'Hàng bán bị trả lại (gồm VAT)',
      now.returnAmount,
      prev((f) => f.returnAmount),
      'MONEY',
    )
    .add(
      'Hàng trả trên doanh số bán (%)',
      share(now.returnAmount, now.salesAmount),
      prev((f) => share(f.returnAmount, f.salesAmount)),
      'PERCENT',
    );
  if (data.header?.profitVisible) {
    sheet
      .add(
        'Giá vốn',
        now.cost ?? null,
        prev((f) => f.cost ?? null),
        'MONEY',
      )
      .add(
        'Lợi nhuận gộp',
        now.grossProfit ?? null,
        prev((f) => f.grossProfit ?? null),
        'MONEY',
      )
      .add('Tỉ suất lợi nhuận gộp (%)', grossMargin(now), prev(grossMargin), 'PERCENT')
      .add(
        'Doanh thu chưa có giá vốn',
        now.uncostedRevenue ?? null,
        prev((f) => f.uncostedRevenue ?? null),
        'MONEY',
      );
  }
  return sheet.sheet();
}
