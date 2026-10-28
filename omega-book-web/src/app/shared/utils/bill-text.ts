import type { BillDto, BillLineDto, PaymentMethod } from '../../core/api/model';
import { formatMoney, formatNumber } from '../pipes/format';
import type { Tone } from './tone';

/**
 * Câu chữ của chi tiết hoá đơn (OrderText của máy quầy), dùng chung cho Quản lí đơn bán và Lịch sử
 * mua hàng của khách. Hàm thuần, kiểm thử được.
 */

/** Đường dẫn PDF hoá đơn do máy chủ dựng (in lại, cùng mẫu với máy quầy). */
export function billPdfUrl(orderId: string): string {
  return `/api/bills/${encodeURIComponent(orderId)}/pdf`;
}

/** Mã voucher kèm tiền giảm, "Không" nếu hoá đơn không dùng voucher. */
export function voucherText(code: string | null | undefined, discount: number): string {
  if (!code && discount <= 0) {
    return 'Không';
  }
  return (code ? code + ' ' : '') + '(-' + formatMoney(discount) + ')';
}

/** Khuyến mãi hoá đơn kèm tiền giảm, "Không" nếu không có. */
export function promotionText(bill: BillDto): string {
  const name = bill.promotion?.promotion?.name;
  return name ? `${name} (-${formatMoney(bill.orderDiscount)})` : 'Không';
}

/** Ghi chú khuyến mãi của một dòng hoá đơn, rỗng nếu không có. */
export function lineNote(line: BillLineDto): string {
  return line.promotionName ? line.promotionName + (line.returnable ? '' : ' - không đổi trả') : '';
}

export function points(value: number): string {
  return value > 0 ? '+' + formatNumber(value) : value < 0 ? '−' + formatNumber(-value) : '0';
}

export function methodTone(method: PaymentMethod | null | undefined): Tone {
  return method === 'CASH' ? 'success' : 'info';
}

/** Các dòng tổng tiền của chi tiết hoá đơn: [nhãn, số tiền]. */
export function billTotals(bill: BillDto): [string, string][] {
  const rows: [string, string][] = [['Tạm tính', formatMoney(bill.subTotal)]];
  if (bill.orderDiscount > 0) {
    rows.push(['Khuyến mãi hoá đơn', '−' + formatMoney(bill.orderDiscount)]);
  }
  if (bill.voucherDiscount > 0) {
    rows.push([
      'Voucher' + (bill.voucherCode ? ' ' + bill.voucherCode : ''),
      '−' + formatMoney(bill.voucherDiscount),
    ]);
  }
  rows.push(['Khách trả', formatMoney(bill.totalDue)]);
  return rows;
}

/** Dòng phụ dưới "Khách đã trả": tạm tính và phần giảm, `null` nếu không giảm. */
export function billDiscountCaption(bill: BillDto): string | null {
  const discount = bill.subTotal - bill.totalDue;
  return discount > 0
    ? `Tạm tính ${formatMoney(bill.subTotal)} · giảm ${formatMoney(discount)}`
    : null;
}
