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

/** Kí tự kiểm tra của phần thân mã (tiền tố + phần ngẫu nhiên), như `VoucherCodes.checkChar`. */
export function checkChar(body: string): string {
  let sum = 0;
  for (let i = 0; i < body.length; i++) {
    sum = (sum + (i + 1) * VOUCHER_ALPHABET.indexOf(body[i])) % VOUCHER_ALPHABET.length;
  }
  return VOUCHER_ALPHABET[sum];
}

/** Có dạng mã sinh tự động (chỉ kí tự trong bảng, dài 9..15), chưa xét kí tự kiểm tra. */
export function looksGenerated(normalized: string): boolean {
  return (
    normalized.length >= MIN_GENERATED &&
    normalized.length <= MAX_GENERATED &&
    inAlphabet(normalized)
  );
}

export function wellFormed(normalized: string): boolean {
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

/**
 * Chuỗi có thể là một mã voucher (sinh tự động hoặc của đối tác): chỉ A-Z, 0-9, dài 4..20 kí tự,
 * không có dạng mã sản phẩm (`VoucherCodes.isPossibleCode`).
 */
export function isPossibleVoucher(input: string | null | undefined): boolean {
  const normalized = normalizeVoucher(input ?? '');
  return (
    normalized.length >= MIN_IMPORTED &&
    normalized.length <= MAX_IMPORTED &&
    /^[A-Z0-9]+$/.test(normalized) &&
    !startsWithProductPrefix(normalized)
  );
}

/** Lí do mã của đối tác không nhập được, `null` nếu nhập được (`VoucherCodes.importProblem`). */
export function importProblem(code: string | null | undefined): string | null {
  const normalized = normalizeVoucher(code ?? '');
  if (normalized === '') {
    return 'Mã trống';
  }
  if (!/^[A-Z0-9]+$/.test(normalized)) {
    return 'Mã chỉ được gồm chữ A-Z và số 0-9';
  }
  if (normalized.length < MIN_IMPORTED || normalized.length > MAX_IMPORTED) {
    return `Mã phải dài từ ${MIN_IMPORTED} đến ${MAX_IMPORTED} kí tự`;
  }
  if (startsWithProductPrefix(normalized)) {
    return 'Mã không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm)';
  }
  return null;
}

/** Tiền tố đã chuẩn hoá (`null` thành chuỗi rỗng). */
export function normalizePrefix(prefix: string | null | undefined): string {
  return normalizeVoucher(prefix ?? '');
}

/** Lí do tiền tố không dùng được, `null` nếu dùng được (`VoucherCodes.prefixProblem`). */
export function prefixProblem(prefix: string | null | undefined): string | null {
  const normalized = normalizePrefix(prefix);
  if (normalized.length > MAX_PREFIX_LENGTH) {
    return `Tiền tố tối đa ${MAX_PREFIX_LENGTH} kí tự`;
  }
  if (!inAlphabet(normalized)) {
    return 'Tiền tố chỉ gồm chữ số 2-9 và chữ cái trừ I, L, O';
  }
  if (startsWithProductPrefix(normalized)) {
    return 'Tiền tố không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm)';
  }
  return null;
}

/**
 * Mã để hiển thị (`VoucherCodes.format`): mã sinh tự động hợp lệ theo tiền tố
 * (`TET26-K7QM-8XPA-R`), mã khác chia nhóm 4 kí tự (`ABCD-EFGH-12`).
 */
export function formatVoucher(code: string): string {
  const normalized = normalizeVoucher(code);
  if (wellFormed(normalized)) {
    const prefixLength = normalized.length - RANDOM_LENGTH - 1;
    const parts: string[] = [];
    if (prefixLength > 0) {
      parts.push(normalized.slice(0, prefixLength));
    }
    parts.push(normalized.slice(prefixLength, prefixLength + 4));
    parts.push(normalized.slice(prefixLength + 4, prefixLength + RANDOM_LENGTH));
    parts.push(normalized[normalized.length - 1]);
    return parts.join('-');
  }
  return normalized.replace(/(.{4})(?=.)/g, '$1-');
}
