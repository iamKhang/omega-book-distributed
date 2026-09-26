/**
 * Đọc số và chữ người dùng gõ ở các biểu mẫu danh mục (chép `Inputs` của máy quầy JavaFX). Số thập
 * phân nhận cả dấu phẩy (`10,5`) và dấu `%`; số nguyên bỏ khoảng trắng.
 */
const SPACES = /[\s\u00a0]/g;

/** `5`, `10.5`, `10,5`, `30%` → số; trống hoặc sai → `null`. */
export function decimal(text: string | null | undefined): number | null {
  if (text === null || text === undefined) {
    return null;
  }
  let value = text.trim().replace(SPACES, '').replace(/%/g, '');
  if (value === '') {
    return null;
  }
  if (value.includes(',') && !value.includes('.')) {
    value = value.replace(/,/g, '.');
  }
  if (!/^[+-]?(\d+\.?\d*|\.\d+)(e[+-]?\d+)?$/i.test(value)) {
    return null;
  }
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

/** Số nguyên (trong khoảng của Java int); trống hoặc sai → `null`. */
export function integer(text: string | null | undefined): number | null {
  if (text === null || text === undefined) {
    return null;
  }
  const value = text.trim().replace(SPACES, '');
  if (!/^[+-]?\d+$/.test(value)) {
    return null;
  }
  const number = Number(value);
  return number >= -2147483648 && number <= 2147483647 ? number : null;
}

/** Chữ đã bỏ khoảng trắng hai đầu, `null` nếu trống. */
export function textOrNull(text: string | null | undefined): string | null {
  const value = (text ?? '').trim();
  return value === '' ? null : value;
}

/** Chữ đã bỏ khoảng trắng hai đầu, rỗng nếu `null`. */
export function text(value: string | null | undefined): string {
  return (value ?? '').trim();
}

/** `131400` thay vì `131400.0`, `10.5` thay vì `10.50` (để sửa lại cho dễ). */
export function plain(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return '';
  }
  return String(Number(value.toFixed(10)));
}

/** Số điện thoại bỏ mọi khoảng trắng (khách hàng gõ "0901 234 567"). */
export function phone(value: string | null | undefined): string {
  return (value ?? '').replace(/\s/g, '');
}

/**
 * Số tiền người dùng gõ (`Formats.parseMoney` của máy quầy): bỏ khoảng trắng, dấu chấm, dấu phẩy
 * ngăn hàng nghìn và chữ đ, ₫, VND (`20.000`, `50,000 đ`); trống hoặc sai → `null`.
 */
export function money(text: string | null | undefined): number | null {
  if (text === null || text === undefined) {
    return null;
  }
  const digits = text
    .trim()
    .replace(SPACES, '')
    .replace(/[.,]/g, '')
    .replace(/đ|₫|VND|vnd/g, '');
  if (digits === '' || !/^[+-]?\d+(e[+-]?\d+)?$/i.test(digits)) {
    return null;
  }
  const number = Number(digits);
  return Number.isFinite(number) ? number : null;
}
