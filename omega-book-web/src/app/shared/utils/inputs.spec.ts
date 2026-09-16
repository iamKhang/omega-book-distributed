import { decimal, integer, phone, plain, text, textOrNull } from './inputs';

describe('inputs (như Inputs của máy quầy)', () => {
  it('đọc số thập phân có dấu phẩy, %, khoảng trắng', () => {
    expect(decimal('5')).toBe(5);
    expect(decimal('10.5')).toBe(10.5);
    expect(decimal('10,5')).toBe(10.5);
    expect(decimal(' 30 % ')).toBe(30);
    expect(decimal('')).toBeNull();
    expect(decimal('abc')).toBeNull();
    expect(decimal('1.2.3')).toBeNull();
    expect(decimal(null)).toBeNull();
  });

  it('đọc số nguyên', () => {
    expect(integer(' 2 024 ')).toBe(2024);
    expect(integer('12.5')).toBeNull();
    expect(integer('')).toBeNull();
    expect(integer('99999999999')).toBeNull();
  });

  it('chữ, số gọn, số điện thoại', () => {
    expect(textOrNull('  ')).toBeNull();
    expect(textOrNull(' a ')).toBe('a');
    expect(text(undefined)).toBe('');
    expect(plain(131400)).toBe('131400');
    expect(plain(10.5)).toBe('10.5');
    expect(plain(0.1 + 0.2)).toBe('0.3');
    expect(phone('0901 234 567')).toBe('0901234567');
  });
});
