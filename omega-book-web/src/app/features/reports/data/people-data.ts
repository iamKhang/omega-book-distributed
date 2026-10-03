import type {
  AgeGroup,
  CashierRow,
  CustomerFigures,
  DemographicRow,
  Gender,
  RankRow,
  SellerRow,
  TopCustomerRow,
} from '../../../core/api/model';
import { AGE_GROUPS, GENDERS, labelOf } from '../../../shared/utils/catalog-labels';
import { ChartSeries, point, uniqueCategories } from './chart-data';
import {
  ReportColumn,
  dateTime,
  decimalColumn,
  integer,
  moneyColumn,
  percentColumn,
  profitOnly,
  text,
} from './report-columns';
import {
  Tile,
  UNKNOWN,
  countDelta,
  money,
  moneyDelta,
  number,
  percent,
  rankName,
  rateDelta,
  share,
  tile,
} from './report-format';

/**
 * Số liệu thống kê khách hàng và nhân viên (CustomerData, EmployeeReportView của máy quầy): ô số có
 * so sánh (tỉ lệ so bằng điểm %), bảng theo hạng, theo giới tính × nhóm tuổi, khách mua nhiều
 * nhất, người bán, ca thu ngân. Hàm thuần, kiểm thử được.
 */

// ---------------------------------------------------------------- khách hàng

export const memberBillShare = (f: CustomerFigures) =>
  f.billCount === 0 ? 0 : (f.memberBillCount * 100) / f.billCount;
export const repeatRate = (f: CustomerFigures) =>
  f.customers === 0 ? 0 : (f.repeatCustomers * 100) / f.customers;
export const revenuePerCustomer = (f: CustomerFigures) =>
  f.customers === 0 ? 0 : f.memberNetRevenue / f.customers;

type Before = CustomerFigures | null | undefined;

function shareText(part: number, whole: number): string {
  const s = share(part, whole);
  return s === null ? '' : percent(s) + ' khách mua  ·  ';
}

export function customerTiles(now: CustomerFigures, before: Before): Record<string, Tile> {
  const revenueShare = share(now.memberNetRevenue, now.netRevenue);
  return {
    memberShare: tile(
      percent(memberBillShare(now)),
      `${number(now.memberBillCount)} / ${number(now.billCount)} hoá đơn` +
        (revenueShare === null ? '' : '  ·  ' + percent(revenueShare) + ' doanh thu'),
      rateDelta(memberBillShare(now), before ? memberBillShare(before) : null, true),
    ),
    customers: tile(
      number(now.customers),
      'Khách thành viên có hoá đơn trong kỳ',
      countDelta(now.customers, before?.customers, true),
    ),
    newCustomers: tile(
      number(now.newCustomers),
      shareText(now.newCustomers, now.customers) + 'Mua lần đầu',
      countDelta(now.newCustomers, before?.newCustomers, true),
    ),
    returning: tile(
      number(now.returningCustomers),
      shareText(now.returningCustomers, now.customers) + 'Đã mua trước kỳ',
      countDelta(now.returningCustomers, before?.returningCustomers, true),
    ),
    repeat: tile(
      percent(repeatRate(now)),
      number(now.repeatCustomers) + ' khách mua từ 2 hoá đơn',
      rateDelta(repeatRate(now), before ? repeatRate(before) : null, true),
    ),
    revenuePerCustomer: tile(
      money(revenuePerCustomer(now)),
      'Khách thành viên: ' + money(now.memberNetRevenue),
      moneyDelta(revenuePerCustomer(now), before ? revenuePerCustomer(before) : null, true),
    ),
  };
}

export interface RankLine {
  readonly label: string;
  readonly customers: number;
  readonly bills: number;
  readonly revenue: number;
  readonly share: number | null;
}

export interface GroupLine {
  readonly gender: string;
  readonly ageGroup: string;
  readonly customers: number;
  readonly customerShare: number | null;
  readonly revenue: number;
}

export interface TopLine {
  readonly no: number;
  readonly row: TopCustomerRow;
}

export interface Lines<T> {
  readonly rows: T[];
  readonly total: T | null;
}

const RANK_ORDER = ['NOTHING', 'SILVER', 'GOLD', 'DIAMOND'] as const;

/** Theo thứ tự hạng (không hạng, bạc, vàng, kim cương), hạng không rõ ở cuối. */
export function rankLines(rows: readonly RankRow[]): Lines<RankLine> {
  const customers = rows.reduce((s, r) => s + r.customers, 0);
  const bills = rows.reduce((s, r) => s + r.billCount, 0);
  const revenue = rows.reduce((s, r) => s + r.netRevenue, 0);
  const line = (label: string, row: RankRow): RankLine => ({
    label,
    customers: row.customers,
    bills: row.billCount,
    revenue: row.netRevenue,
    share: share(row.netRevenue, revenue),
  });
  const lines: RankLine[] = [];
  for (const rank of RANK_ORDER) {
    rows.filter((r) => r.rank === rank).forEach((r) => lines.push(line(rankName(rank), r)));
  }
  rows.filter((r) => !r.rank).forEach((r) => lines.push(line(UNKNOWN, r)));
  return {
    rows: lines,
    total:
      rows.length === 0
        ? null
        : { label: 'Tổng', customers, bills, revenue, share: revenue === 0 ? null : 100 },
  };
}

export const rankAverage = (l: RankLine) => (l.bills === 0 ? null : l.revenue / l.bills);

/** Giới tính của bảng, biểu đồ: Nam, Nữ, thêm "Không rõ" nếu có khách chưa ghi giới tính. */
function genders(rows: readonly DemographicRow[]): (Gender | null)[] {
  const list: (Gender | null)[] = GENDERS.map((g) => g.value);
  if (rows.some((r) => !r.gender)) {
    list.push(null);
  }
  return list;
}

const AGES: (AgeGroup | null)[] = [...AGE_GROUPS.map((a) => a.value), null];

const genderName = (g: Gender | null) => (g ? labelOf(GENDERS, g) : UNKNOWN);
const ageName = (a: AgeGroup | null) => (a ? labelOf(AGE_GROUPS, a) : UNKNOWN);

/** Đủ mọi nhóm giới tính × tuổi (kể cả nhóm không có khách); thêm nhóm "Không rõ". */
export function groupLines(rows: readonly DemographicRow[]): Lines<GroupLine> {
  const customers = rows.reduce((s, r) => s + r.customers, 0);
  const revenue = rows.reduce((s, r) => s + r.netRevenue, 0);
  const lines: GroupLine[] = [];
  for (const gender of genders(rows)) {
    for (const age of AGES) {
      let count = 0;
      let amount = 0;
      for (const row of rows) {
        if ((row.gender ?? null) === gender && (row.ageGroup ?? null) === age) {
          count += row.customers;
          amount += row.netRevenue;
        }
      }
      lines.push({
        gender: genderName(gender),
        ageGroup: ageName(age),
        customers: count,
        customerShare: share(count, customers),
        revenue: amount,
      });
    }
  }
  return {
    rows: lines,
    total:
      rows.length === 0
        ? null
        : {
            gender: 'Tổng',
            ageGroup: '',
            customers,
            customerShare: customers === 0 ? null : 100,
            revenue,
          },
  };
}

export const perCustomer = (l: GroupLine) => (l.customers === 0 ? null : l.revenue / l.customers);

export function topLines(rows: readonly TopCustomerRow[]): TopLine[] {
  return rows.map((row, i) => ({ no: i + 1, row }));
}

/** Tỉ trọng doanh thu thuần theo hạng (biểu đồ tròn). */
export function rankPie(lines: readonly RankLine[]): ChartSeries[] {
  const points = lines.map((l) =>
    point(
      l.label,
      l.revenue,
      `${l.label}: ${money(l.revenue)}` +
        (l.share === null ? '' : ` (${percent(l.share)})`) +
        `\n${number(l.customers)} khách · ${number(l.bills)} hoá đơn`,
    ),
  );
  return [{ name: 'Doanh thu thuần', points: uniqueCategories(points) }];
}

/** Thanh xếp chồng: mỗi nhóm tuổi một thanh, mỗi giới tính một phần. Không có khách nào thì rỗng. */
export function demographicSeries(
  lines: readonly GroupLine[],
  rows: readonly DemographicRow[],
  byRevenue: boolean,
): ChartSeries[] {
  if (rows.length === 0) {
    return [];
  }
  return genders(rows).map((gender) => {
    const name = genderName(gender);
    return {
      name,
      points: lines
        .filter((l) => l.gender === name)
        .map((l) =>
          point(
            l.ageGroup,
            byRevenue ? l.revenue : l.customers,
            `${l.gender} · ${l.ageGroup}: ${number(l.customers)} khách, ${money(l.revenue)}`,
          ),
        ),
    };
  });
}

export const RANK_COLUMNS: ReportColumn<RankLine>[] = [
  text('Hạng thành viên (hiện tại)', (l) => l.label),
  integer('Số khách mua', (l) => l.customers),
  integer('Số hoá đơn', (l) => l.bills),
  moneyColumn('Doanh thu thuần', (l) => l.revenue),
  percentColumn('Tỉ trọng doanh thu', (l) => l.share),
  moneyColumn('Trung bình / hoá đơn', rankAverage),
];

export const GROUP_COLUMNS: ReportColumn<GroupLine>[] = [
  text('Giới tính', (l) => l.gender),
  text('Nhóm tuổi', (l) => l.ageGroup),
  integer('Số khách mua', (l) => l.customers),
  percentColumn('Tỉ lệ khách', (l) => l.customerShare),
  moneyColumn('Doanh thu thuần', (l) => l.revenue),
  moneyColumn('Doanh thu / khách', perCustomer),
];

export const TOP_COLUMNS: ReportColumn<TopLine>[] = [
  integer('STT', (l) => l.no),
  text('Tên khách hàng', (l) => l.row.name),
  text('Số điện thoại', (l) => l.row.maskedPhone),
  text('Hạng', (l) => (l.row.rank ? rankName(l.row.rank) : null)),
  integer('Số hoá đơn', (l) => l.row.billCount),
  moneyColumn('Doanh thu thuần', (l) => l.row.netRevenue),
  dateTime('Lần mua gần nhất', (l) => l.row.lastPurchaseAt),
];

// ---------------------------------------------------------------- nhân viên

export const sellerAverageBill = (r: SellerRow) =>
  r.billCount === 0 ? 0 : r.salesAmount / r.billCount;
export const sellerAverageQuantity = (r: SellerRow) =>
  r.billCount === 0 ? 0 : r.quantitySold / r.billCount;

/** Người bán theo tên (không xếp hạng), cùng tên thì theo cửa hàng. */
export function sellersByName(rows: readonly SellerRow[]): SellerRow[] {
  const cmp = (a?: string, b?: string) =>
    (a ?? '').localeCompare(b ?? '', 'vi', { sensitivity: 'base' });
  return [...rows].sort((a, b) => cmp(a.name, b.name) || cmp(a.storeName, b.storeName));
}

/** Cột doanh thu thuần theo người bán, theo tên; xem nhiều cửa hàng thì ghi kèm cửa hàng. */
export function sellerSeries(rows: readonly SellerRow[], allStores: boolean): ChartSeries[] {
  const points = sellersByName(rows).map((r) => {
    const name = r.name ?? '';
    const label = allStores && r.storeName ? `${name} · ${r.storeName}` : name;
    return point(
      label,
      r.netRevenue,
      `${label}\nDoanh thu thuần: ${money(r.netRevenue)}\n${number(r.billCount)} hoá đơn`,
    );
  });
  return [{ name: 'Doanh thu thuần', points: uniqueCategories(points) }];
}

export function sellerTotals(rows: readonly SellerRow[], profit: boolean): string {
  const bills = rows.reduce((s, r) => s + r.billCount, 0);
  const revenue = rows.reduce((s, r) => s + r.netRevenue, 0);
  let line = `${number(rows.length)} dòng  ·  Số hoá đơn: ${number(bills)}  ·  Doanh thu thuần: ${money(revenue)}`;
  if (profit) {
    line += '  ·  Lợi nhuận gộp: ' + money(rows.reduce((s, r) => s + (r.grossProfit ?? 0), 0));
  }
  return line;
}

export function employeeTiles(rows: readonly SellerRow[], profit: boolean): Record<string, Tile> {
  const people = new Set(rows.map((r) => r.employeeId).filter((id) => !!id)).size;
  const bills = rows.reduce((s, r) => s + r.billCount, 0);
  const sales = rows.reduce((s, r) => s + r.salesAmount, 0);
  const revenue = rows.reduce((s, r) => s + r.netRevenue, 0);
  const gross = rows.reduce((s, r) => s + (r.grossProfit ?? 0), 0);
  return {
    sellers: tile(number(people), number(rows.length) + ' dòng người bán × cửa hàng'),
    bills: tile(number(bills), 'Doanh số bán: ' + money(sales)),
    revenue: tile(money(revenue), profit ? 'Lợi nhuận gộp: ' + money(gross) : ''),
  };
}

export const SELLER_COLUMNS: ReportColumn<SellerRow>[] = [
  text('Mã nhân viên', (r) => r.employeeId),
  text('Nhân viên', (r) => r.name),
  text('Cửa hàng', (r) => r.storeName),
  integer('Số ngày có bán', (r) => r.activeDays),
  integer('Số hoá đơn', (r) => r.billCount),
  moneyColumn('Doanh số bán (gồm VAT)', (r) => r.salesAmount),
  moneyColumn('Trung bình / hoá đơn', sellerAverageBill),
  decimalColumn('SL / hoá đơn', sellerAverageQuantity),
  moneyColumn('Giảm giá đã cho', (r) => r.discountAmount),
  moneyColumn('Hàng trả (gồm VAT)', (r) => r.returnAmount),
  moneyColumn('Doanh thu thuần', (r) => r.netRevenue),
  profitOnly(moneyColumn('Lợi nhuận gộp', (r) => r.grossProfit)),
];

export const CASHIER_COLUMNS: ReportColumn<CashierRow>[] = [
  text('Mã nhân viên', (r) => r.employeeId),
  text('Nhân viên', (r) => r.name),
  text('Cửa hàng', (r) => r.storeName),
  integer('Số ca đã mở', (r) => r.sessions),
  integer('Số ca đã kết', (r) => r.closedSessions),
  moneyColumn('Tổng tiền thừa', (r) => r.overage),
  moneyColumn('Tổng tiền thiếu', (r) => r.shortage),
  integer('Số ca lệch quá ngưỡng', (r) => r.overThreshold),
];
