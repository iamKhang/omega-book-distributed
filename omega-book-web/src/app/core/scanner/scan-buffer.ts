/**
 * Quy tắc nhận mã quét bằng máy đọc mã vạch, chép từ ScanBuffer của màn hình Bán hàng JavaFX.
 *
 * Máy quét hoạt động như bàn phím: gõ liền một chuỗi rồi Enter. Khi con trỏ không ở ô nhập chữ,
 * bộ đệm gom mã vạch hàng hoá (8 tới 14 chữ số, hoặc ISBN-10 kết thúc bằng X) hoặc mã sản phẩm
 * (SP + chữ số). Các phím phải liền nhau (cách nhau không quá maxGapMillis), Enter cũng vậy; khi con
 * trỏ ở ô nhập, mọi phím đi vào ô đó.
 */
export class ScanBuffer {
  static readonly DEFAULT_MAX_GAP_MILLIS = 150;
  static readonly MAX_GOODS_CODE = 14;
  static readonly MAX_PRODUCT_CODE = 20;

  private buffer = '';
  /** Đang gom mã vạch chữ số (không phải SP...). */
  private digits = false;
  private lastKeyMillis = -1;

  constructor(readonly maxGapMillis: number = ScanBuffer.DEFAULT_MAX_GAP_MILLIS) {}

  reset(): void {
    this.buffer = '';
    this.digits = false;
    this.lastKeyMillis = -1;
  }

  get pending(): string {
    return this.buffer;
  }

  /** Một kí tự được gõ; true nếu thuộc mã đang quét. */
  typed(raw: string, nowMillis: number, inTextInput: boolean): boolean {
    if (inTextInput) {
      this.reset();
      return false;
    }
    if (this.lastKeyMillis >= 0 && nowMillis - this.lastKeyMillis > this.maxGapMillis) {
      this.reset();
    }
    this.lastKeyMillis = nowMillis;
    const c = raw.toUpperCase();
    const digit = c >= '0' && c <= '9' && c.length === 1;
    if ((this.digits || this.buffer.length === 0) && (digit || (c === 'X' && this.digits))) {
      this.digits = true;
      this.buffer += c;
      if (this.buffer.length > ScanBuffer.MAX_GOODS_CODE) {
        this.reset();
      }
      return true;
    }
    if (this.digits) {
      // Chữ cái sau chuỗi số: không phải mã vạch
      this.buffer = '';
      this.digits = false;
    }
    if (c === 'S') {
      this.buffer = 'S';
      return true;
    }
    if (c === 'P' && this.buffer === 'S') {
      this.buffer += 'P';
      return true;
    }
    if (digit && this.buffer.length >= 2 && this.buffer.length < ScanBuffer.MAX_PRODUCT_CODE) {
      this.buffer += c;
      return true;
    }
    this.reset();
    return false;
  }

  /** Phím Enter: mã vừa quét, hoặc null nếu Enter không kết thúc một lần quét. */
  enter(nowMillis: number, inTextInput: boolean): string | null {
    const stale = this.lastKeyMillis < 0 || nowMillis - this.lastKeyMillis > this.maxGapMillis;
    const code = this.buffer;
    const digitCode = this.digits;
    this.reset();
    if (inTextInput || stale) {
      return null;
    }
    if (digitCode ? isGoodsCode(code) : code.length > 2) {
      return code;
    }
    return null;
  }
}

/** Mã vạch hàng hoá: 8 tới 14 chữ số, hoặc ISBN-10 (9 số + X). Máy chủ kiểm số kiểm tra. */
export function isGoodsCode(code: string | null | undefined): boolean {
  return !!code && (/^\d{8,14}$/.test(code) || /^\d{9}X$/.test(code));
}

/** Mã gõ tay trông như mã sản phẩm (SP + chữ số), không phân biệt hoa thường. */
export function isProductCode(text: string | null | undefined): boolean {
  return !!text && /^SP\d+$/.test(text.trim().toUpperCase());
}

/** Chữ gõ ở ô tìm là mã (mã sản phẩm, ISBN, mã vạch) chứ không phải tên sản phẩm. */
export function looksLikeCode(text: string | null | undefined): boolean {
  if (!text) {
    return false;
  }
  const plain = text.trim().replaceAll('-', '').replaceAll(' ', '').toUpperCase();
  return isProductCode(plain) || /^\d{8,14}$/.test(plain) || /^\d{9}X$/.test(plain);
}
