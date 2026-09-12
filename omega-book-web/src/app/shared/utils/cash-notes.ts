import { formatMoney, formatNumber } from '../pipes/format';

/**
 * Tiền mặt theo tờ: mệnh giá VND, tổng tiền của số tờ, cách thối lại bằng ít tờ nhất, phím tắt của
 * từng mệnh giá. Chép đúng `CashNotes` và `Denominations` của máy quầy JavaFX (cùng kết quả, cùng
 * câu chữ), dùng ở bảng thanh toán và hộp thoại đếm tiền mở ca, nộp tiền, kết ca.
 */
export const DENOMINATIONS: readonly number[] = [
  500_000, 200_000, 100_000, 50_000, 20_000, 10_000, 5_000, 2_000, 1_000, 500,
];

/** Một dòng đếm tiền gửi máy chủ (CashCountLine). */
export interface CountLine {
  readonly denomination: number;
  readonly quantity: number;
}

/** Mảng số tờ rỗng, cùng thứ tự với {@link DENOMINATIONS}. */
export function emptyCounts(): number[] {
  return DENOMINATIONS.map(() => 0);
}

/** Tổng tiền của các số tờ (cùng thứ tự với {@link DENOMINATIONS}). */
export function notesTotal(counts: readonly number[]): number {
  let sum = 0;
  for (let i = 0; i < counts.length && i < DENOMINATIONS.length; i++) {
    sum += DENOMINATIONS[i] * (counts[i] || 0);
  }
  return sum;
}

/** Thêm (hoặc bớt, `delta` âm) một số tờ, giữ trong khoảng 0..9999 như máy quầy. */
export function addNotes(counts: readonly number[], index: number, delta: number): number[] {
  const next = [...counts];
  if (index >= 0 && index < next.length) {
    next[index] = Math.max(0, Math.min(9999, (next[index] || 0) + delta));
  }
  return next;
}

/** Các mệnh giá có số tờ lớn hơn 0, để gửi máy chủ. */
export function countLines(counts: readonly number[]): CountLine[] {
  const lines: CountLine[] = [];
  counts.forEach((quantity, i) => {
    if (quantity > 0 && i < DENOMINATIONS.length) {
      lines.push({ denomination: DENOMINATIONS[i], quantity });
    }
  });
  return lines;
}

/** Tiền thối khi khách đưa `given` cho đơn `due` (làm tròn đồng); âm là còn thiếu. */
export function changeOf(given: number, due: number): number {
  return Math.round(given - due);
}

/**
 * Cách thối lại bằng ít tờ nhất, ví dụ "1 × 20.000, 1 × 5.000"; chuỗi rỗng khi không phải thối.
 * Phần lẻ dưới mệnh giá nhỏ nhất ghi riêng ("còn lẻ 300 ₫").
 */
export function changeBreakdown(change: number): string {
  let rest = Math.round(change);
  if (rest <= 0) {
    return '';
  }
  const parts: string[] = [];
  for (const value of DENOMINATIONS) {
    const count = Math.floor(rest / value);
    if (count > 0) {
      parts.push(`${count} × ${formatNumber(value)}`);
      rest -= count * value;
    }
  }
  let text = parts.join(', ');
  if (rest > 0) {
    text = text === '' ? `lẻ ${formatMoney(rest)}` : `${text}, còn lẻ ${formatMoney(rest)}`;
  }
  return text;
}

/** Chữ trên phím tắt của mệnh giá thứ `index`: Alt+1 … Alt+9, Alt+0 cho mệnh giá thứ 10. */
export function noteShortcut(index: number): string {
  return index < 9 ? `Alt+${index + 1}` : index === 9 ? 'Alt+0' : '';
}

/** Vị trí mệnh giá của phím số (1..9, 0 là thứ 10); -1 nếu không có. */
export function indexOfDigit(digit: number): number {
  const index = digit === 0 ? 9 : digit - 1;
  return index >= 0 && index < DENOMINATIONS.length ? index : -1;
}

/**
 * Lỗi tiền khách đưa, `null` nếu hợp lệ (câu chữ như bản Swing, JavaFX).
 *
 * @param given tiền khách đưa, `null` khi chưa chọn tờ nào
 */
export function cashProblem(given: number | null, due: number): string | null {
  if (given === null) {
    return 'Vui lòng nhập số tiền khách đã đưa!';
  }
  if (given + 1e-6 < due) {
    return 'Tiền khách đưa ít hơn số tiền cần thanh toán!';
  }
  return null;
}
