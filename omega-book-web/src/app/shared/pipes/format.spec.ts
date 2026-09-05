import { MoneyPipe } from './money.pipe';
import { ViDatePipe } from './vi-date.pipe';
import { formatDate, formatMoney, formatNumber, parseLocal } from './format';

// Intl dùng khoảng trắng không ngắt (U+00A0) trước ₫
const nb = (text: string) => text.replace(/\u00a0/g, ' ');

describe('Định dạng vi-VN', () => {
  it('tiền như máy quầy (190.000 ₫)', () => {
    expect(nb(formatMoney(190000))).toBe('190.000 ₫');
    expect(nb(formatMoney(1765000))).toBe('1.765.000 ₫');
    expect(nb(formatMoney(0))).toBe('0 ₫');
    expect(nb(new MoneyPipe().transform(-5000))).toBe('-5.000 ₫');
    expect(formatMoney(null)).toBe('');
    expect(formatMoney(undefined)).toBe('');
    expect(formatNumber(1234.5)).toBe('1.234,5');
  });

  it('giờ máy chủ (không múi giờ) đọc như giờ địa phương', () => {
    const date = parseLocal('2026-12-22T08:30:15.123456')!;
    expect([
      date.getFullYear(),
      date.getMonth(),
      date.getDate(),
      date.getHours(),
      date.getMinutes(),
    ]).toEqual([2026, 11, 22, 8, 30]);
    expect(parseLocal('2026-12-01')!.getHours()).toBe(0);
    expect(parseLocal('')).toBeNull();
    expect(parseLocal('không phải ngày')).toBeNull();
  });

  it('ngày dd/MM/yyyy, ngày giờ, thứ', () => {
    expect(formatDate('2026-12-22T08:30:00')).toBe('22/12/2026');
    expect(formatDate('2026-12-22T08:30:00', 'datetime')).toBe('22/12/2026 08:30');
    expect(formatDate('2026-12-22T18:05:00', 'time')).toBe('18:05');
    expect(formatDate('2026-12-22', 'long')).toBe('Thứ ba, 22/12/2026');
    expect(new ViDatePipe().transform(null)).toBe('');
    expect(new ViDatePipe().transform(new Date(2026, 0, 5, 7, 4), 'datetime')).toBe(
      '05/01/2026 07:04',
    );
  });
});
