/**
 * Định dạng tiền, ngày giờ kiểu Việt Nam, giống máy quầy (Money.vnd: "190.000 ₫"; ngày dd/MM/yyyy).
 * Giờ máy chủ (LocalDateTime) không có múi giờ nên đọc như giờ địa phương, không đổi múi giờ.
 */
const MONEY = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' });
const NUMBER = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });

export function formatMoney(value: number | null | undefined): string {
  return value === null || value === undefined || Number.isNaN(value) ? '' : MONEY.format(value);
}

export function formatNumber(value: number | null | undefined): string {
  return value === null || value === undefined || Number.isNaN(value) ? '' : NUMBER.format(value);
}

/** "2026-12-22", "2026-12-22T08:30:00" → Date theo giờ địa phương. */
export function parseLocal(value: string | Date | null | undefined): Date | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value;
  }
  const match =
    /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,9}))?)?)?$/.exec(value);
  if (match) {
    const [, y, mo, d, h, mi, s, frac] = match;
    return new Date(
      Number(y),
      Number(mo) - 1,
      Number(d),
      Number(h ?? 0),
      Number(mi ?? 0),
      Number(s ?? 0),
      frac ? Number(frac.slice(0, 3).padEnd(3, '0')) : 0,
    );
  }
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? null : parsed;
}

const pad = (n: number) => String(n).padStart(2, '0');

export type DateStyle = 'date' | 'datetime' | 'time' | 'long';

const WEEKDAYS = ['Chủ nhật', 'Thứ hai', 'Thứ ba', 'Thứ tư', 'Thứ năm', 'Thứ sáu', 'Thứ bảy'];

/** dd/MM/yyyy, dd/MM/yyyy HH:mm, HH:mm, hoặc "Thứ hai, 22/12/2026" (trang chủ). */
export function formatDate(
  value: string | Date | null | undefined,
  style: DateStyle = 'date',
): string {
  const date = parseLocal(value);
  if (!date) {
    return '';
  }
  const day = `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
  const time = `${pad(date.getHours())}:${pad(date.getMinutes())}`;
  switch (style) {
    case 'date':
      return day;
    case 'datetime':
      return `${day} ${time}`;
    case 'time':
      return time;
    case 'long':
      return `${WEEKDAYS[date.getDay()]}, ${day}`;
  }
}
