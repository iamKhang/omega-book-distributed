/**
 * Kiểm tra ISBN, mã vạch như `ProductCodes` dùng chung của máy chủ (cùng lời nhắn): ISBN-10 (mod 11,
 * có thể kết thúc bằng X) hoặc ISBN-13 (978/979, mod 10); mã vạch GTIN 8, 12, 13, 14 chữ số đúng số
 * kiểm tra. Bỏ khoảng trắng, gạch nối; chữ số toàn chiều đổi về chữ số thường.
 */
const SEPARATORS = /[\s\u00a0\-\u2010\u2011\u2012\u2013\u2014]+/g;

function clean(raw: string | null | undefined): string | null {
  if (raw === null || raw === undefined) {
    return null;
  }
  const code = raw.normalize('NFKC').replace(SEPARATORS, '').toUpperCase();
  return code === '' ? null : code;
}

function gtinCheckDigit(body: string): number {
  let sum = 0;
  for (let i = 0; i < body.length; i++) {
    const digit = body.charCodeAt(body.length - 1 - i) - 48;
    sum += digit * (i % 2 === 0 ? 3 : 1);
  }
  return (10 - (sum % 10)) % 10;
}

export function gtinCheckValid(digits: string): boolean {
  return (
    digits.length >= 2 &&
    gtinCheckDigit(digits.slice(0, -1)) === digits.charCodeAt(digits.length - 1) - 48
  );
}

function isbn10CheckValid(code: string): boolean {
  let sum = 0;
  for (let i = 0; i < 10; i++) {
    const c = code[i];
    sum += (c === 'X' ? 10 : c.charCodeAt(0) - 48) * (10 - i);
  }
  return sum % 11 === 0;
}

/** ISBN-13 đã chuẩn hoá, `null` nếu trống; sai thì ném Error với lời nhắn tiếng Việt. */
export function normalizeIsbn(raw: string | null | undefined): string | null {
  let code = clean(raw);
  if (code === null) {
    return null;
  }
  code = code.replace(/^ISBN(?:1[03])?:?/, '');
  if (code === '') {
    throw new Error('Chưa nhập số ISBN');
  }
  if (code.length === 10 && /^\d{9}[\dX]$/.test(code)) {
    if (!isbn10CheckValid(code)) {
      throw new Error(`ISBN-10 ${code} sai số kiểm tra`);
    }
    const body = '978' + code.slice(0, 9);
    return body + gtinCheckDigit(body);
  }
  if (!/^\d+$/.test(code)) {
    throw new Error('ISBN chỉ gồm chữ số (ISBN-10 có thể kết thúc bằng X)');
  }
  if (code.length !== 13) {
    throw new Error(`ISBN phải có 10 hoặc 13 chữ số (đang có ${code.length})`);
  }
  if (!code.startsWith('978') && !code.startsWith('979')) {
    throw new Error(
      'ISBN-13 phải bắt đầu bằng 978 hoặc 979' +
        (gtinCheckValid(code) ? ' (mã này là mã vạch, hãy nhập vào ô mã vạch)' : ''),
    );
  }
  if (!gtinCheckValid(code)) {
    throw new Error(`ISBN ${code} sai số kiểm tra`);
  }
  return code;
}

/** Mã vạch đã chuẩn hoá, `null` nếu trống; sai thì ném Error. */
export function normalizeBarcode(raw: string | null | undefined): string | null {
  const code = clean(raw);
  if (code === null) {
    return null;
  }
  if (!/^\d+$/.test(code)) {
    throw new Error('Mã vạch chỉ gồm chữ số');
  }
  if (![8, 12, 13, 14].includes(code.length)) {
    throw new Error(`Mã vạch phải có 8, 12, 13 hoặc 14 chữ số (đang có ${code.length})`);
  }
  if (!gtinCheckValid(code)) {
    throw new Error(`Mã vạch ${code} sai số kiểm tra`);
  }
  return code;
}

function errorOf(check: () => unknown): string | null {
  try {
    check();
    return null;
  } catch (error) {
    return error instanceof Error ? error.message : String(error);
  }
}

export function isbnError(text: string | null | undefined): string | null {
  return errorOf(() => normalizeIsbn(text));
}

export function barcodeError(text: string | null | undefined): string | null {
  return errorOf(() => normalizeBarcode(text));
}
