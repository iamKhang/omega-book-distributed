import type {
  BookCategory,
  ProductKind,
  ProductSalesRow,
  SlowMoverRow,
  SlowMoversDto,
  StationeryType,
} from '../../../core/api/model';
import {
  BOOK_CATEGORIES,
  PRODUCT_KINDS,
  STATIONERY_TYPES,
  labelOf,
} from '../../../shared/utils/catalog-labels';
import { ChartSeries, point, top, uniqueCategories } from './chart-data';
import {
  ReportColumn,
  dateTime,
  integer,
  moneyColumn,
  percentColumn,
  profitOnly,
  text,
  whenEmpty,
} from './report-columns';
import { UNKNOWN, money, number, percent, share } from './report-format';

/**
 * Phần tính của Thống kê hàng hoá (ProductGroups của máy quầy): lọc dòng sản phẩm trên máy, gộp
 * nhóm (thể loại, nhà xuất bản, loại văn phòng phẩm, thương hiệu), sắp nhóm theo chỉ số, dòng tổng
 * và câu tổng. Hàm thuần, kiểm thử được.
 */

export const netQuantity = (row: ProductSalesRow) => row.soldQuantity - row.returnedQuantity;
/** Giá bán trung bình thực tế (gồm VAT) của một sản phẩm thực bán. */
export const averagePrice = (row: ProductSalesRow) =>
  netQuantity(row) === 0 ? 0 : row.netSalesAmount / netQuantity(row);
export function rowMargin(row: { grossProfit?: number | null; costedRevenue?: number | null }) {
  return row.grossProfit === undefined || row.grossProfit === null || !row.costedRevenue
    ? null
    : (row.grossProfit * 100) / row.costedRevenue;
}

export const kindName = (kind: ProductKind | null | undefined) => labelOf(PRODUCT_KINDS, kind);

/** Cách gộp nhóm. Thể loại, nhà xuất bản chỉ có ở sách; loại, thương hiệu chỉ có ở văn phòng phẩm. */
export type Grouping = 'BOOK_CATEGORY' | 'PUBLISHER' | 'STATIONERY_TYPE' | 'BRAND';

export const GROUPINGS: readonly { value: Grouping; label: string; kind: ProductKind }[] = [
  { value: 'BOOK_CATEGORY', label: 'Thể loại sách', kind: 'BOOK' },
  { value: 'PUBLISHER', label: 'Nhà xuất bản', kind: 'BOOK' },
  { value: 'STATIONERY_TYPE', label: 'Loại văn phòng phẩm', kind: 'STATIONERY' },
  { value: 'BRAND', label: 'Thương hiệu', kind: 'STATIONERY' },
];

export const groupingInfo = (g: Grouping) => GROUPINGS.find((x) => x.value === g)!;

/** Chỉ số dùng để vẽ, sắp xếp các nhóm. */
export type Measure = 'NET_REVENUE' | 'NET_QUANTITY' | 'GROSS_PROFIT';

export const MEASURES: readonly { value: Measure; label: string; money: boolean }[] = [
  { value: 'NET_REVENUE', label: 'Doanh thu thuần', money: true },
  { value: 'NET_QUANTITY', label: 'Số lượng thực bán', money: false },
  { value: 'GROSS_PROFIT', label: 'Lợi nhuận gộp', money: true },
];

/** Các chỉ số được chọn: lợi nhuận gộp chỉ khi người xem có quyền. */
export function measures(profit: boolean) {
  return MEASURES.filter((m) => profit || m.value !== 'GROSS_PROFIT');
}

/** Số liệu một nhóm (hoặc dòng tổng). Giá vốn, lợi nhuận `null` khi không có quyền. */
export interface GroupRow {
  readonly label: string;
  readonly products: number;
  readonly soldQuantity: number;
  readonly returnedQuantity: number;
  readonly netSalesAmount: number;
  readonly netRevenue: number;
  readonly costedRevenue: number | null;
  readonly cost: number | null;
  readonly grossProfit: number | null;
  readonly share: number | null;
}

export const groupNet = (row: GroupRow) => row.soldQuantity - row.returnedQuantity;

export function measureValue(measure: Measure, row: GroupRow): number {
  switch (measure) {
    case 'NET_REVENUE':
      return row.netRevenue;
    case 'NET_QUANTITY':
      return groupNet(row);
    case 'GROSS_PROFIT':
      return row.grossProfit ?? 0;
  }
}

export function measureFormat(measure: Measure, value: number): string {
  return MEASURES.find((m) => m.value === measure)!.money
    ? money(value)
    : number(Math.round(value));
}

/** Bỏ khoảng trắng thừa: "  NXB   Trẻ " thành "NXB Trẻ". */
export function tidy(value: string | null | undefined): string {
  return (value ?? '').trim().replace(/\s+/g, ' ');
}

/** Khoá so sánh nhà xuất bản, thương hiệu (chữ tự do): bỏ khoảng trắng thừa, không phân biệt hoa thường. */
export function normalize(value: string | null | undefined): string {
  return tidy(value).toLowerCase();
}

/** Bộ lọc trên máy; ô bỏ trống là không lọc. */
export interface ProductFilter {
  readonly search: string;
  readonly kind: ProductKind | null;
  readonly category: BookCategory | null;
  readonly stationeryType: StationeryType | null;
  readonly publisher: string | null;
  readonly brand: string | null;
}

export const NO_PRODUCT_FILTER: ProductFilter = {
  search: '',
  kind: null,
  category: null,
  stationeryType: null,
  publisher: null,
  brand: null,
};

export function filterActive(filter: ProductFilter): boolean {
  return (
    filter.search.trim() !== '' ||
    filter.kind !== null ||
    filter.category !== null ||
    filter.stationeryType !== null ||
    filter.publisher !== null ||
    filter.brand !== null
  );
}

export function matches(row: ProductSalesRow, filter: ProductFilter): boolean {
  const search = filter.search.trim().toLowerCase();
  const contains = (value: string | undefined) => !!value && value.toLowerCase().includes(search);
  return (
    (search === '' || contains(row.productId) || contains(row.name)) &&
    (filter.kind === null || row.kind === filter.kind) &&
    (filter.category === null || row.bookCategory === filter.category) &&
    (filter.stationeryType === null || row.stationeryType === filter.stationeryType) &&
    (filter.publisher === null ||
      (row.kind === 'BOOK' && filter.publisher === normalize(row.publisher))) &&
    (filter.brand === null ||
      (row.kind === 'STATIONERY' && filter.brand === normalize(row.brandName)))
  );
}

function groupKey(grouping: Grouping, row: ProductSalesRow): [string, string] {
  const enumKey = (value: string | undefined, label: string): [string, string] =>
    value ? [value, label] : ['', UNKNOWN];
  const textKey = (value: string | undefined): [string, string] => {
    const display = tidy(value);
    return display ? [normalize(value), display] : ['', UNKNOWN];
  };
  switch (grouping) {
    case 'BOOK_CATEGORY':
      return enumKey(row.bookCategory, labelOf(BOOK_CATEGORIES, row.bookCategory));
    case 'STATIONERY_TYPE':
      return enumKey(row.stationeryType, labelOf(STATIONERY_TYPES, row.stationeryType));
    case 'PUBLISHER':
      return textKey(row.publisher);
    case 'BRAND':
      return textKey(row.brandName);
  }
}

function members(rows: readonly ProductSalesRow[], grouping: Grouping): ProductSalesRow[] {
  const kind = groupingInfo(grouping).kind;
  return rows.filter((row) => row.kind === kind);
}

function sum(
  label: string,
  rows: readonly ProductSalesRow[],
  totalRevenue: number,
  profit: boolean,
): GroupRow {
  let sold = 0;
  let returned = 0;
  let netSales = 0;
  let revenue = 0;
  let costed = 0;
  let cost = 0;
  let grossProfit = 0;
  for (const row of rows) {
    sold += row.soldQuantity;
    returned += row.returnedQuantity;
    netSales += row.netSalesAmount;
    revenue += row.netRevenue;
    costed += row.costedRevenue ?? 0;
    cost += row.cost ?? 0;
    grossProfit += row.grossProfit ?? 0;
  }
  const products = new Set(rows.map((r) => r.productId).filter((id) => !!id)).size;
  return {
    label,
    products,
    soldQuantity: sold,
    returnedQuantity: returned,
    netSalesAmount: netSales,
    netRevenue: revenue,
    costedRevenue: profit ? costed : null,
    cost: profit ? cost : null,
    grossProfit: profit ? grossProfit : null,
    share: share(revenue, totalRevenue),
  };
}

/** Gộp theo nhóm (chỉ sản phẩm thuộc loại của cách gộp), giảm dần theo chỉ số, cùng giá trị thì theo tên. */
export function group(
  rows: readonly ProductSalesRow[],
  grouping: Grouping,
  measure: Measure,
  profit: boolean,
): GroupRow[] {
  const list = members(rows, grouping);
  const totalRevenue = list.reduce((s, r) => s + r.netRevenue, 0);
  const byKey = new Map<string, ProductSalesRow[]>();
  const names = new Map<string, string>();
  for (const row of list) {
    const [key, name] = groupKey(grouping, row);
    byKey.set(key, [...(byKey.get(key) ?? []), row]);
    if (!names.has(key)) {
      names.set(key, name);
    }
  }
  const groups = [...byKey.entries()].map(([key, items]) =>
    sum(names.get(key)!, items, totalRevenue, profit),
  );
  return groups.sort(
    (a, b) =>
      measureValue(measure, b) - measureValue(measure, a) ||
      a.label.localeCompare(b.label, 'vi', { sensitivity: 'base' }),
  );
}

/** Dòng tổng của các sản phẩm thuộc loại của cách gộp; `null` nếu không có sản phẩm nào. */
export function groupTotal(
  rows: readonly ProductSalesRow[],
  grouping: Grouping,
  profit: boolean,
): GroupRow | null {
  const list = members(rows, grouping);
  const totalRevenue = list.reduce((s, r) => s + r.netRevenue, 0);
  return list.length === 0 ? null : sum('Tổng', list, totalRevenue, profit);
}

/** Lựa chọn nhà xuất bản (sách) hoặc thương hiệu (văn phòng phẩm): khoá chuẩn hoá → tên (lần gặp đầu). */
export function makers(
  rows: readonly ProductSalesRow[],
  kind: ProductKind,
): { label: string; value: string }[] {
  const unique = new Map<string, string>();
  for (const row of rows) {
    if (row.kind !== kind) {
      continue;
    }
    const name = kind === 'BOOK' ? row.publisher : row.brandName;
    const display = tidy(name);
    if (display && !unique.has(normalize(name))) {
      unique.set(normalize(name), display);
    }
  }
  return [...unique.entries()]
    .map(([value, label]) => ({ label, value }))
    .sort((a, b) => a.label.localeCompare(b.label, 'vi', { sensitivity: 'base' }));
}

/** Nhóm của sản phẩm: thể loại sách hoặc loại văn phòng phẩm. */
export function groupName(row: ProductSalesRow): string {
  return row.kind === 'STATIONERY'
    ? labelOf(STATIONERY_TYPES, row.stationeryType)
    : labelOf(BOOK_CATEGORIES, row.bookCategory);
}

/** Nhà xuất bản (sách) hoặc thương hiệu (văn phòng phẩm). */
export function makerName(row: ProductSalesRow): string {
  return tidy(row.kind === 'STATIONERY' ? row.brandName : row.publisher);
}

/** Câu tổng dưới bảng sản phẩm: "12 sản phẩm (lọc từ 40)  ·  SL thực bán: 30  ·  Doanh thu thuần: …". */
export function totalsText(rows: readonly ProductSalesRow[], all: number, profit: boolean): string {
  let net = 0;
  let revenue = 0;
  let costed = 0;
  let grossProfit = 0;
  for (const row of rows) {
    net += netQuantity(row);
    revenue += row.netRevenue;
    costed += row.costedRevenue ?? 0;
    grossProfit += row.grossProfit ?? 0;
  }
  let result = number(rows.length) + ' sản phẩm';
  if (rows.length !== all) {
    result += ` (lọc từ ${number(all)})`;
  }
  result += '  ·  SL thực bán: ' + number(net);
  result += '  ·  Doanh thu thuần: ' + money(revenue);
  if (profit) {
    result += '  ·  Lợi nhuận gộp: ' + money(grossProfit);
    const margin = share(grossProfit, costed);
    if (margin !== null) {
      result += ` (${percent(margin)})`;
    }
  }
  return result;
}

/** Ghi chú dưới biểu đồ nhóm (như bản Swing). */
export function groupNote(grouping: Grouping, measure: Measure): string {
  const info = groupingInfo(grouping);
  return (
    'Chỉ tính ' +
    kindName(info.kind).toLowerCase() +
    (grouping === 'PUBLISHER'
      ? '; tên nhà xuất bản gộp không phân biệt hoa thường, khoảng trắng'
      : '') +
    (measure === 'GROSS_PROFIT' ? '; lợi nhuận gộp chỉ tính phần doanh thu đã có giá vốn' : '') +
    '.'
  );
}

/** Số nhóm nhiều nhất trên biểu đồ (đủ danh sách ở bảng). */
export const GROUP_CHART_LIMIT = 15;

/** Điểm biểu đồ nhóm: 15 nhóm đầu theo chỉ số đang chọn (đã sắp giảm dần). */
export function groupSeries(groups: readonly GroupRow[], measure: Measure): ChartSeries[] {
  const points = groups.map((g) => {
    const value = measureValue(measure, g);
    return point(
      g.label,
      value,
      `${g.label}: ${measureFormat(measure, value)} · ${number(g.products)} sản phẩm`,
    );
  });
  return [
    {
      name: MEASURES.find((m) => m.value === measure)!.label,
      points: top(uniqueCategories(points), GROUP_CHART_LIMIT),
    },
  ];
}

/** Câu tổng hàng chậm bán. */
export function slowTotals(result: SlowMoversDto): string {
  const rows = result.rows ?? [];
  const onHand = rows.reduce((s, r) => s + r.onHand, 0);
  let line = `${number(rows.length)} dòng  ·  Tồn: ${number(onHand)}`;
  if (result.profitVisible) {
    line += '  ·  Giá trị tồn: ' + money(rows.reduce((s, r) => s + (r.stockValue ?? 0), 0));
  }
  return line;
}

export const SLOW_DAYS = [30, 60, 90, 180, 365];

export const PRODUCT_COLUMNS: ReportColumn<ProductSalesRow>[] = [
  text('Mã sản phẩm', (r) => r.productId),
  text('Tên sản phẩm', (r) => r.name),
  text('Loại', (r) => kindName(r.kind)),
  text('Nhóm', groupName),
  text('Nhà xuất bản / thương hiệu', makerName),
  integer('SL bán', (r) => r.soldQuantity),
  integer('SL trả', (r) => r.returnedQuantity),
  integer('SL thực bán', netQuantity),
  moneyColumn('Doanh thu thuần', (r) => r.netRevenue),
  moneyColumn('Giá bán TB (gồm VAT)', averagePrice),
  profitOnly(
    whenEmpty(
      moneyColumn('Giá vốn', (r) => r.cost),
      'Chưa có',
    ),
  ),
  profitOnly(
    whenEmpty(
      moneyColumn('Lợi nhuận gộp', (r) => r.grossProfit),
      'Chưa có',
    ),
  ),
  profitOnly(percentColumn('% lợi nhuận gộp', rowMargin)),
  integer('Tồn hiện tại', (r) => r.onHand),
];

export const GROUP_COLUMNS: ReportColumn<GroupRow>[] = [
  text('Nhóm', (r) => r.label),
  integer('Số sản phẩm', (r) => r.products),
  integer('SL bán', (r) => r.soldQuantity),
  integer('SL trả', (r) => r.returnedQuantity),
  integer('SL thực bán', groupNet),
  moneyColumn('Doanh số thuần (gồm VAT)', (r) => r.netSalesAmount),
  moneyColumn('Doanh thu thuần', (r) => r.netRevenue),
  percentColumn('Tỉ trọng doanh thu', (r) => r.share),
  profitOnly(moneyColumn('Giá vốn', (r) => r.cost)),
  profitOnly(moneyColumn('Lợi nhuận gộp', (r) => r.grossProfit)),
  profitOnly(percentColumn('% lợi nhuận gộp', rowMargin)),
];

export const SLOW_COLUMNS: ReportColumn<SlowMoverRow>[] = [
  text('Cửa hàng', (r) => r.storeName),
  text('Mã sản phẩm', (r) => r.productId),
  text('Tên sản phẩm', (r) => r.name),
  text('Loại', (r) => kindName(r.kind)),
  integer('Tồn', (r) => r.onHand),
  whenEmpty(
    dateTime('Bán gần nhất', (r) => r.lastSoldAt),
    'Chưa bán',
  ),
  whenEmpty(
    dateTime('Nhập gần nhất', (r) => r.lastReceivedAt),
    'Không rõ',
  ),
  profitOnly(moneyColumn('Giá trị tồn (giá vốn)', (r) => r.stockValue)),
];
