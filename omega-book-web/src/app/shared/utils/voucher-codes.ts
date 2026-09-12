/**
 * Kiểm tra mã voucher thu ngân gõ, trước khi gửi máy chủ: chép `VoucherCodes.checkInput` của
 * omega-book-common (cùng bảng kí tự, kí tự kiểm tra, câu chữ). Chỉ chặn chuỗi không thể là mã; mã
 * trông như mã sinh tự động mà sai kí tự kiểm tra thì chỉ cảnh báo và vẫn gửi (mã của đối tác có
 * thể trùng dạng đó). Xem docs/nghiep-vu-voucher.md.
 */
export const VOUCHER_ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';
const RANDOM_LENGTH = 8;
const MAX_PREFIX_LENGTH = 6;
const MIN_GENERATED = RANDOM_LENGTH + 1;
const MAX_GENERATED = MAX_PREFIX_LENGTH + RANDOM_LENGTH + 1;
const MIN_IMPORTED = 4;
const MAX_IMPORTED = 20;

export type VoucherInputCheck =
  'EMPTY' | 'INVALID' | 'PRODUCT_CODE' | 'PROBABLY_MISTYPED' | 'VALID';

export const VOUCHER_INPUT_MESSAGES: Readonly<Record<VoucherInputCheck, string>> = {
  EMPTY: 'Chưa nhập mã voucher',
  INVALID: 'Mã voucher chỉ gồm chữ và số, dài từ 4 đến 20 kí tự',
  PRODUCT_CODE: 'Chuỗi bắt đầu bằng SP và chữ số là mã sản phẩm, không phải mã voucher',
  PROBABLY_MISTYPED: 'Mã có thể bị gõ sai, hãy kiểm tra lại từng kí tự',
  VALID: '',
};

/** Gửi máy chủ được (hợp lệ, hoặc chỉ bị cảnh báo có thể gõ sai). */
export function voucherSendable(check: VoucherInputCheck): boolean {
  return check === 'VALID' || check === 'PROBABLY_MISTYPED';
}

/** Chữ hoa, bỏ khoảng trắng và gạch nối (kể cả gạch ngang Unicode hay gặp khi dán). */
export function normalizeVoucher(input: string): string {
  return input.replace(/[\s\u00a0\u2007\u202f\-\u2010-\u2014\u2212]/g, '').toUpperCase();
}

function inAlphabet(text: string): boolean {
  return [...text].every((c) => VOUCHER_ALPHABET.includes(c));
}

function checkChar(body: string): string {
  let sum = 0;
  for (let i = 0; i < body.length; i++) {
    sum = (sum + (i + 1) * VOUCHER_ALPHABET.indexOf(body[i])) % VOUCHER_ALPHABET.length;
  }
  return VOUCHER_ALPHABET[sum];
}

function looksGenerated(normalized: string): boolean {
  return (
    normalized.length >= MIN_GENERATED &&
    normalized.length <= MAX_GENERATED &&
    inAlphabet(normalized)
  );
}

function wellFormed(normalized: string): boolean {
  return (
    looksGenerated(normalized) &&
    checkChar(normalized.slice(0, -1)) === normalized[normalized.length - 1]
  );
}

function startsWithProductPrefix(normalized: string): boolean {
  return /^SP\d/.test(normalized);
}

export function checkVoucherInput(input: string | null | undefined): VoucherInputCheck {
  const normalized = normalizeVoucher(input ?? '');
  if (normalized === '') {
    return 'EMPTY';
  }
  if (startsWithProductPrefix(normalized)) {
    return 'PRODUCT_CODE';
  }
  if (
    normalized.length < MIN_IMPORTED ||
    normalized.length > MAX_IMPORTED ||
    !/^[A-Z0-9]+$/.test(normalized)
  ) {
    return 'INVALID';
  }
  if (looksGenerated(normalized) && !wellFormed(normalized)) {
    return 'PROBABLY_MISTYPED';
  }
  return 'VALID';
}

/** Mã sinh tự động hợp lệ từ phần thân (cho test). */
export function withCheckChar(body: string): string {
  return body + checkChar(body);
}
