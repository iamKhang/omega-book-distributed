import type { SupplierBalanceDto, SupplierPaymentMethod } from '../../../core/api/model';
import { formatMoney } from '../../../shared/pipes/format';

/**
 * Quy tắc ghi nhận thanh toán công nợ nhà cung cấp (PaymentRules của máy quầy): gợi ý trả phần quá
 * hạn (không có thì trả hết), số tiền lớn hơn 0 và không vượt số còn nợ. Máy chủ trừ vào khoản nợ cũ
 * nhất trước và cũng chặn trả vượt (`PAYMENT_EXCEEDS_BALANCE`).
 */
export const OLDEST_FIRST =
  'Số tiền thanh toán được trừ vào các khoản nợ cũ nhất trước (theo hạn thanh toán của từng lần nhập hàng). Không ghi nhận được số tiền lớn hơn công nợ còn lại.';

/** Số tiền gợi ý: phần quá hạn nếu có, không thì toàn bộ số còn nợ. */
export function suggested(balance: SupplierBalanceDto): number {
  return balance.overdueAmount > 0 ? balance.overdueAmount : balance.balance;
}

/** Lỗi của số tiền, `null` nếu hợp lệ. */
export function amountError(amount: number | null, balance: number): string | null {
  if (amount === null || amount <= 0) {
    return 'Số tiền phải lớn hơn 0';
  }
  if (amount > balance + 0.005) {
    return 'Số tiền vượt quá công nợ còn lại ' + formatMoney(balance);
  }
  return null;
}

/** Chuyển khoản mà chưa có mã giao dịch: hỏi lại trước khi ghi. */
export function missingReference(
  method: SupplierPaymentMethod | null,
  reference: string | null | undefined,
): boolean {
  return method === 'BANK_TRANSFER' && (reference ?? '').trim() === '';
}

/** "Quá hạn", "Còn nợ", "Đã trả hết". */
export function balanceState(balance: SupplierBalanceDto): string {
  if (balance.overdueAmount > 0) {
    return 'Quá hạn';
  }
  return balance.balance > 0 ? 'Còn nợ' : 'Đã trả hết';
}

export function balanceTone(state: string): 'danger' | 'warn' | 'success' {
  return state === 'Quá hạn' ? 'danger' : state === 'Còn nợ' ? 'warn' : 'success';
}

/** Hạn đã qua (so với hôm nay theo giờ máy). */
export function pastDue(due: string | null | undefined, today: Date = new Date()): boolean {
  if (!due) {
    return false;
  }
  const pad = (n: number) => String(n).padStart(2, '0');
  const now = `${today.getFullYear()}-${pad(today.getMonth() + 1)}-${pad(today.getDate())}`;
  return due.slice(0, 10) < now;
}

/** "1.250.000", "1250000 ₫" → 1250000; trống hoặc sai → `null` (MoneyField của máy quầy). */
export function parseAmount(text: string | null | undefined): number | null {
  const value = (text ?? '').replace(/[.\s\u00a0₫đ]/gi, '').replace(',', '.');
  if (value === '' || !/^\d+(\.\d+)?$/.test(value)) {
    return null;
  }
  return Number(value);
}
