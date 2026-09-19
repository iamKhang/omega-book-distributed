import { formatDate } from '../pipes/format';

/**
 * Khoảng ngày của bộ lọc (DateRangeFilter.Range của máy quầy): hai đầu dạng `yyyy-MM-dd` như máy
 * chủ nhận (`from`, `to`), `null` là không giới hạn. Là chuỗi nên PagedList so bộ lọc được bằng `===`.
 */
export interface DateRange {
  readonly from: string | null;
  readonly to: string | null;
}

export const ALL_DATES: DateRange = { from: null, to: null };

export type DatePreset = 'TODAY' | 'LAST_7_DAYS' | 'THIS_MONTH' | 'LAST_MONTH';

/** Các nút chọn nhanh, như DateRangeFilter (ReportPeriod.displayName). */
export const DATE_PRESETS: readonly { readonly preset: DatePreset; readonly label: string }[] = [
  { preset: 'TODAY', label: 'Hôm nay' },
  { preset: 'LAST_7_DAYS', label: '7 ngày qua' },
  { preset: 'THIS_MONTH', label: 'Tháng này' },
  { preset: 'LAST_MONTH', label: 'Tháng trước' },
];

const pad = (n: number) => String(n).padStart(2, '0');

/** Ngày theo giờ địa phương dạng `yyyy-MM-dd`. */
export function isoDate(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** Khoảng ngày của một nút chọn nhanh tính từ hôm nay (ReportPeriod.range). */
export function presetRange(preset: DatePreset, today: Date = new Date()): DateRange {
  const y = today.getFullYear();
  const m = today.getMonth();
  switch (preset) {
    case 'TODAY':
      return { from: isoDate(today), to: isoDate(today) };
    case 'LAST_7_DAYS':
      return { from: isoDate(new Date(y, m, today.getDate() - 6)), to: isoDate(today) };
    case 'THIS_MONTH':
      return { from: isoDate(new Date(y, m, 1)), to: isoDate(new Date(y, m + 1, 0)) };
    case 'LAST_MONTH':
      return { from: isoDate(new Date(y, m - 1, 1)), to: isoDate(new Date(y, m, 0)) };
  }
}

export function rangeActive(range: DateRange): boolean {
  return range.from !== null || range.to !== null;
}

/** "Tất cả", "22/12/2026" hoặc "01/12/2026 – 22/12/2026" ("…" cho đầu không giới hạn). */
export function rangeText(range: DateRange): string {
  if (!rangeActive(range)) {
    return 'Tất cả';
  }
  if (range.from !== null && range.from === range.to) {
    return formatDate(range.from);
  }
  const from = range.from === null ? '…' : formatDate(range.from);
  const to = range.to === null ? '…' : formatDate(range.to);
  return `${from} – ${to}`;
}

/** Lời nhắn khi hai ô ngày không hợp lệ, `null` nếu được. */
export function rangeProblem(range: DateRange): string | null {
  if (range.from !== null && range.to !== null && range.from > range.to) {
    return 'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc';
  }
  return null;
}

/** Giá trị ô `<input type="date">` (chuỗi rỗng là không chọn). */
export function dateInput(value: string | null | undefined): string | null {
  const text = (value ?? '').trim();
  return /^\d{4}-\d{2}-\d{2}$/.test(text) ? text : null;
}
