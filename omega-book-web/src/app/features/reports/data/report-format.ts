import type {
  CustomerRank,
  ReportCompare,
  ReportGrouping,
  ReportHeader,
  SalesPoint,
} from '../../../core/api/model';
import { formatDate, formatMoney, parseLocal } from '../../../shared/pipes/format';
import { CUSTOMER_RANKS, labelOf } from '../../../shared/utils/catalog-labels';

/**
 * Định dạng, câu chữ chung của các màn hình Thống kê (ReportFormat, ReportDelta, ReportText,
 * ReportPeriod của máy quầy). Tiền là số đồng chưa làm tròn: chỉ làm tròn khi hiển thị, mọi tổng
 * cộng tính từ số chưa làm tròn. Hàm thuần, kiểm thử được.
 */

const MINUS = '−';
const INTEGER = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 });
const decimals = new Map<number, Intl.NumberFormat>();

/** Tên nhóm không rõ (khách chưa có ngày sinh, sản phẩm chưa có nhóm...). */
export const UNKNOWN = 'Không rõ';

// ---------------------------------------------------------------- số

/** "1.250.000 ₫"; `null` (không có quyền, chưa có số liệu) thành chuỗi rỗng, không phải 0. */
export function money(amount: number | null | undefined): string {
  return formatMoney(amount);
}

/** Số nguyên có dấu chấm ngăn cách hàng nghìn: "1.234". */
export function number(value: number | null | undefined): string {
  return value === null || value === undefined ? '' : INTEGER.format(Math.round(value));
}

/** Số thập phân tối đa `digits` chữ số sau dấu phẩy: "2,5". */
export function decimal(value: number, digits: number): string {
  let format = decimals.get(digits);
  if (!format) {
    format = new Intl.NumberFormat('vi-VN', {
      maximumFractionDigits: digits,
      minimumFractionDigits: 0,
    });
    decimals.set(digits, format);
  }
  return format.format(value);
}

/** "12,5%"; `null` thành chuỗi rỗng. */
export function percent(value: number | null | undefined): string {
  return value === null || value === undefined ? '' : decimal(value, 1) + '%';
}

/** Tỉ lệ phần trăm `part / whole`, `null` khi `whole = 0`. */
export function share(part: number, whole: number): number | null {
  return whole === 0 ? null : (part * 100) / whole;
}

/** % thay đổi so với kỳ trước; `null` khi kỳ trước bằng 0 (không tính được). */
export function change(current: number, previous: number): number | null {
  return previous === 0 ? null : ((current - previous) * 100) / Math.abs(previous);
}

/** Làm tròn tới 0,1 (như máy quầy, trước khi xét tăng hay giảm). */
function tenth(value: number): number {
  return Math.round(value * 10) / 10;
}

/** "▲ 12,5%", "▼ 3%", "0%"; `null` thành chuỗi rỗng (ô số của trang chủ). */
export function changeText(value: number | null): string {
  if (value === null) {
    return '';
  }
  const rounded = tenth(value);
  if (rounded === 0) {
    return '0%';
  }
  return (rounded > 0 ? '▲ ' : '▼ ') + decimal(Math.abs(rounded), 1) + '%';
}

/** Tiền rút gọn cho trục biểu đồ: "1,2 tỷ", "350 tr", "12 N". */
export function compactMoney(amount: number): string {
  const abs = Math.abs(amount);
  const sign = amount < 0 ? MINUS : '';
  if (abs >= 1_000_000_000) {
    return sign + decimal(abs / 1_000_000_000, 2) + ' tỷ';
  }
  if (abs >= 1_000_000) {
    return sign + decimal(abs / 1_000_000, 1) + ' tr';
  }
  if (abs >= 1_000) {
    return sign + decimal(abs / 1_000, 1) + ' N';
  }
  return sign + decimal(abs, 0);
}

/** "01/12/2026 – 14/12/2026", hoặc một ngày nếu hai đầu trùng nhau. */
export function range(from: string | null | undefined, to: string | null | undefined): string {
  if (!from || !to) {
    return '';
  }
  return from === to ? formatDate(from) : `${formatDate(from)} – ${formatDate(to)}`;
}

/** Khác 0 khi làm tròn tới đồng (bỏ qua sai số dấu phẩy động). */
export function nonZero(amount: number | null | undefined): boolean {
  return amount !== null && amount !== undefined && Math.round(amount) !== 0;
}

// ---------------------------------------------------------------- so sánh (ô số)

export type Direction = 'UP' | 'DOWN' | 'FLAT';

/**
 * So sánh một chỉ số với kỳ so sánh (ReportDelta): giá trị kỳ so sánh đã định dạng, chữ thay đổi
 * ("+12,5%", "−3 điểm %", "0%"; rỗng khi kỳ trước bằng 0), chiều và tốt lên / xấu đi.
 */
export interface Delta {
  readonly previousText: string;
  readonly changeText: string;
  readonly direction: Direction | null;
  /** `true` tốt lên, `false` xấu đi, `null` không đổi hoặc không tính được. */
  readonly better: boolean | null;
}

function direction(rounded: number): Direction {
  return rounded === 0 ? 'FLAT' : rounded > 0 ? 'UP' : 'DOWN';
}

function better(rounded: number, higherIsBetter: boolean): boolean | null {
  return rounded === 0 ? null : rounded > 0 === higherIsBetter;
}

/** % thay đổi đã tính sẵn (`null` khi kỳ trước bằng 0). */
export function percentDelta(
  previousText: string,
  value: number | null,
  higherIsBetter: boolean,
): Delta {
  if (value === null) {
    return { previousText, changeText: '', direction: null, better: null };
  }
  const rounded = tenth(value);
  const text =
    rounded === 0 ? '0%' : (rounded > 0 ? '+' : MINUS) + decimal(Math.abs(rounded), 1) + '%';
  return {
    previousText,
    changeText: text,
    direction: direction(rounded),
    better: better(rounded, higherIsBetter),
  };
}

/** Số tiền; `previous = null`: không so sánh. */
export function moneyDelta(
  current: number,
  previous: number | null | undefined,
  higherIsBetter: boolean,
): Delta | null {
  return previous === null || previous === undefined
    ? null
    : percentDelta(money(previous), change(current, previous), higherIsBetter);
}

/** Số đếm; `previous = null`: không so sánh. */
export function countDelta(
  current: number,
  previous: number | null | undefined,
  higherIsBetter: boolean,
): Delta | null {
  return previous === null || previous === undefined
    ? null
    : percentDelta(number(previous), change(current, previous), higherIsBetter);
}

/** Số thập phân (số lượng / hoá đơn), `digits` chữ số sau dấu phẩy. */
export function decimalDelta(
  current: number,
  previous: number | null | undefined,
  digits: number,
  higherIsBetter: boolean,
): Delta | null {
  return previous === null || previous === undefined
    ? null
    : percentDelta(decimal(previous, digits), change(current, previous), higherIsBetter);
}

/** Tỉ lệ (%): chênh lệch tính bằng điểm phần trăm (45% lên 48% là tăng 3 điểm, không phải 6,7%). */
export function rateDelta(
  current: number,
  previous: number | null | undefined,
  higherIsBetter: boolean,
): Delta | null {
  if (previous === null || previous === undefined) {
    return null;
  }
  const points = tenth(current - previous);
  const text =
    points === 0
      ? '0 điểm %'
      : (points > 0 ? '+' : MINUS) + decimal(Math.abs(points), 1) + ' điểm %';
  return {
    previousText: percent(previous),
    changeText: text,
    direction: direction(points),
    better: better(points, higherIsBetter),
  };
}

/** Câu dưới ô số: "Kỳ so sánh: 1.200.000 ₫". */
export function deltaCaption(delta: Delta): string {
  return 'Kỳ so sánh: ' + delta.previousText;
}

/** Ô số: giá trị, dòng phụ, so sánh. */
export interface Tile {
  readonly value: string;
  readonly detail: string;
  readonly delta: Delta | null;
}

export function tile(value: string, detail = '', delta: Delta | null = null): Tile {
  return { value, detail, delta };
}

// ---------------------------------------------------------------- kỳ

/** Các kỳ chọn nhanh (ReportPeriod). Kỳ đang chạy gửi trọn kỳ; máy chủ chỉ lấy số liệu tới hôm nay. */
export type ReportPeriod =
  'TODAY' | 'YESTERDAY' | 'LAST_7_DAYS' | 'THIS_MONTH' | 'LAST_MONTH' | 'THIS_YEAR' | 'CUSTOM';

export const PERIODS: readonly { readonly value: ReportPeriod; readonly label: string }[] = [
  { value: 'TODAY', label: 'Hôm nay' },
  { value: 'YESTERDAY', label: 'Hôm qua' },
  { value: 'LAST_7_DAYS', label: '7 ngày qua' },
  { value: 'THIS_MONTH', label: 'Tháng này' },
  { value: 'LAST_MONTH', label: 'Tháng trước' },
  { value: 'THIS_YEAR', label: 'Năm nay' },
  { value: 'CUSTOM', label: 'Tùy chọn' },
];

/** Máy chủ từ chối kỳ dài hơn số ngày này. */
export const MAX_DAYS = 366;

export interface DayRange {
  readonly from: string;
  readonly to: string;
}

const pad = (n: number) => String(n).padStart(2, '0');

export function iso(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** Khoảng ngày của kỳ tính từ `today`; `null` với "Tùy chọn". */
export function periodRange(period: ReportPeriod, today: Date): DayRange | null {
  const y = today.getFullYear();
  const m = today.getMonth();
  const d = today.getDate();
  switch (period) {
    case 'TODAY':
      return { from: iso(today), to: iso(today) };
    case 'YESTERDAY': {
      const day = iso(new Date(y, m, d - 1));
      return { from: day, to: day };
    }
    case 'LAST_7_DAYS':
      return { from: iso(new Date(y, m, d - 6)), to: iso(today) };
    case 'THIS_MONTH':
      return { from: iso(new Date(y, m, 1)), to: iso(new Date(y, m + 1, 0)) };
    case 'LAST_MONTH':
      return { from: iso(new Date(y, m - 1, 1)), to: iso(new Date(y, m, 0)) };
    case 'THIS_YEAR':
      return { from: iso(new Date(y, 0, 1)), to: iso(new Date(y, 11, 31)) };
    case 'CUSTOM':
      return null;
  }
}

/** Số ngày của khoảng, tính cả hai đầu. */
export function days(from: string, to: string): number {
  const start = parseLocal(from)!;
  const end = parseLocal(to)!;
  const utc = (date: Date) => Date.UTC(date.getFullYear(), date.getMonth(), date.getDate());
  return Math.round((utc(end) - utc(start)) / 86_400_000) + 1;
}

/** Cách nhóm hợp với độ dài kỳ: tới 1 tháng theo ngày, tới 3 tháng theo tuần, dài hơn theo tháng. */
export function suggestedGrouping(from: string, to: string): ReportGrouping {
  const count = days(from, to);
  return count <= 31 ? 'DAY' : count <= 92 ? 'WEEK' : 'MONTH';
}

/** Lỗi của kỳ đang chọn, `null` nếu hợp lệ (ReportText.periodProblem). */
export function periodProblem(
  from: string | null | undefined,
  to: string | null | undefined,
): string | null {
  if (!from || !to) {
    return 'Chọn ngày bắt đầu và ngày kết thúc của kỳ';
  }
  if (from > to) {
    return 'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc';
  }
  if (days(from, to) > MAX_DAYS) {
    return `Kỳ thống kê dài tối đa ${MAX_DAYS} ngày`;
  }
  return null;
}

// ---------------------------------------------------------------- chữ

export const COMPARES: readonly { readonly value: ReportCompare; readonly label: string }[] = [
  { value: 'PREVIOUS_PERIOD', label: 'Kỳ trước' },
  { value: 'PREVIOUS_YEAR', label: 'Cùng kỳ năm trước' },
  { value: 'NONE', label: 'Không so sánh' },
];

export const GROUPINGS: readonly { readonly value: ReportGrouping; readonly label: string }[] = [
  { value: 'DAY', label: 'Ngày' },
  { value: 'WEEK', label: 'Tuần' },
  { value: 'MONTH', label: 'Tháng' },
];

export function compareName(compare: ReportCompare | null | undefined): string {
  return COMPARES.find((c) => c.value === compare)?.label ?? '';
}

export function groupingName(grouping: ReportGrouping | null | undefined): string {
  return GROUPINGS.find((g) => g.value === grouping)?.label ?? '';
}

/**
 * Các dòng mô tả phạm vi số liệu máy chủ đã trả về (dòng trạng thái, đầu file Excel): "Cửa hàng:
 * Toàn chuỗi", "Kỳ: 01/12/2026 – 31/12/2026 (số liệu tới 14/12/2026)", "So sánh: Kỳ trước (…)".
 *
 * @param compare kỳ so sánh đã chọn; `null` với báo cáo không có so sánh
 */
export function describeLines(
  header: ReportHeader | null | undefined,
  compare: ReportCompare | null,
): string[] {
  const lines = ['Cửa hàng: ' + (header?.storeName ?? '')];
  let period = 'Kỳ: ' + range(header?.from, header?.to);
  if (header?.effectiveTo && header.to && header.effectiveTo < header.to) {
    period += ` (số liệu tới ${formatDate(header.effectiveTo)})`;
  }
  lines.push(period);
  if (compare !== null) {
    let text = 'So sánh: ' + compareName(compare);
    if (compare !== 'NONE' && header?.compareFrom) {
      text += ` (${range(header.compareFrom, header.compareTo)})`;
    }
    lines.push(text);
  }
  return lines;
}

/** Thuế suất của bảng doanh thu: `null` là chứng từ cũ thiếu dòng hoặc thuế suất. */
export function salesVatRate(rate: number | null | undefined): string {
  if (rate === null || rate === undefined) {
    return 'Không rõ thuế suất';
  }
  return rate === 0 ? 'Không chịu thuế' : decimal(rate, 1) + '%';
}

/** Thuế suất của bảng tiền voucher đã giảm. */
export function voucherVatRate(rate: number | null | undefined): string {
  if (rate === null || rate === undefined) {
    return 'Không rõ thuế suất';
  }
  return rate === 0 ? '0% / không chịu thuế' : decimal(rate, 1) + '%';
}

/** Nhãn ngắn trên trục biểu đồ: ngày/tháng (thêm năm nếu kỳ qua hai năm) hoặc tháng/năm. */
export function chartLabel(
  grouping: ReportGrouping | null | undefined,
  point: SalesPoint,
  sameYear: boolean,
): string {
  const date = parseLocal(point.from);
  if (!date) {
    return '';
  }
  const dd = pad(date.getDate());
  const mm = pad(date.getMonth() + 1);
  if (grouping === 'MONTH') {
    return `${mm}/${date.getFullYear()}`;
  }
  return sameYear ? `${dd}/${mm}` : `${dd}/${mm}/${String(date.getFullYear()).slice(2)}`;
}

/** Nhãn đầy đủ ở bảng theo thời gian; tháng không trọn vẹn ghi thêm khoảng ngày. */
export function tableLabel(grouping: ReportGrouping | null | undefined, point: SalesPoint): string {
  switch (grouping) {
    case 'WEEK':
      return range(point.from, point.to);
    case 'MONTH': {
      const from = parseLocal(point.from);
      const to = parseLocal(point.to);
      if (!from || !to) {
        return '';
      }
      const next = new Date(to.getFullYear(), to.getMonth(), to.getDate() + 1);
      const partial = from.getDate() !== 1 || next.getDate() !== 1;
      return (
        `Tháng ${pad(from.getMonth() + 1)}/${from.getFullYear()}` +
        (partial ? ` (${range(point.from, point.to)})` : '')
      );
    }
    default:
      return formatDate(point.from);
  }
}

/** Mọi điểm của chuỗi nằm trong cùng một năm (nhãn trục không cần ghi năm). */
export function sameYear(series: readonly SalesPoint[]): boolean {
  return (
    series.length === 0 ||
    (series[0].from ?? '').slice(0, 4) === (series[series.length - 1].to ?? '').slice(0, 4)
  );
}

/** Tên hạng thành viên; `null` là "Không rõ". */
export function rankName(rank: CustomerRank | null | undefined): string {
  if (!rank) {
    return UNKNOWN;
  }
  return rank === 'NOTHING' ? 'Chưa có hạng' : labelOf(CUSTOMER_RANKS, rank);
}
