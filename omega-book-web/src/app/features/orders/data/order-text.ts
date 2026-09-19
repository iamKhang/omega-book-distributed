import type {
  BankAccount,
  BillDto,
  BillLineDto,
  BillSummaryDto,
  CustomerDto,
  GatewayRefundStatus,
  PaymentMethod,
  RefundDto,
  RefundStatus,
  ReturnOrderDto,
  ReturnStatus,
  ReturnType,
  TableExportRequest,
} from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { Choice, labelOf } from '../../../shared/utils/catalog-labels';
import { methodName } from '../../../shared/utils/payment-methods';

/**
 * Câu chữ và màu của các màn hình Đơn bán, Đổi trả, Hoàn tiền (OrderText của máy quầy JavaFX, giữ
 * câu chữ của bản Swing). Hàm thuần, kiểm thử được.
 */

/** Màu nhãn (severity của p-tag); `undefined` là màu nhấn. */
export type Tone = 'success' | 'info' | 'warn' | 'danger' | 'secondary' | 'contrast' | undefined;

// ---------------------------------------------------------------- tên enum (displayName)

export const RETURN_TYPES: Choice<ReturnType>[] = [
  { label: 'Trả hàng', value: 'REFUND' },
  { label: 'Đổi hàng', value: 'EXCHANGE' },
];

export const RETURN_STATUSES: Choice<ReturnStatus>[] = [
  { label: 'Đang chờ', value: 'PENDING' },
  { label: 'Đã xác nhận', value: 'APPROVED' },
  { label: 'Đã từ chối', value: 'REJECTED' },
];

export const REFUND_STATUSES: Choice<RefundStatus>[] = [
  { label: 'Không', value: 'NONE' },
  { label: 'Chờ hoàn tiền', value: 'PENDING' },
  { label: 'Đã hoàn tiền', value: 'REFUNDED' },
];

const GATEWAY_STATUSES: Choice<GatewayRefundStatus>[] = [
  { label: 'Đang hoàn', value: 'PENDING' },
  { label: 'Đã hoàn qua cổng', value: 'SUCCEEDED' },
  { label: 'Hoàn qua cổng lỗi', value: 'FAILED' },
  { label: 'Chờ chuyển khoản tay', value: 'MANUAL' },
  { label: 'Đã hoàn tay', value: 'DONE_MANUALLY' },
];

export const typeLabel = (type: ReturnType | null | undefined) => labelOf(RETURN_TYPES, type);
export const statusLabel = (status: ReturnStatus | null | undefined) =>
  labelOf(RETURN_STATUSES, status);
export const refundStatusLabel = (status: RefundStatus | null | undefined) =>
  labelOf(REFUND_STATUSES, status);
export const gatewayLabel = (status: GatewayRefundStatus | null | undefined) =>
  labelOf(GATEWAY_STATUSES, status);

// ---------------------------------------------------------------- lọc hoá đơn theo số tiền

/** Khoảng số tiền khách trả: `min` ≤ tiền < `max`, đầu `null` là không giới hạn. */
export interface PriceRange {
  readonly min: number | null;
  readonly max: number | null;
}

export type PriceKey = 'UNDER_100K' | 'FROM_100K' | 'FROM_500K' | 'FROM_1M';

/** Các khoảng tiền lọc hoá đơn của bản Swing (OrderText.priceRanges). */
export const PRICE_RANGES: readonly (Choice<PriceKey> & PriceRange)[] = [
  { label: 'Dưới 100.000đ', value: 'UNDER_100K', min: null, max: 100_000 },
  { label: 'Từ 100.000đ đến dưới 500.000đ', value: 'FROM_100K', min: 100_000, max: 500_000 },
  { label: 'Từ 500.000đ đến dưới 1.000.000đ', value: 'FROM_500K', min: 500_000, max: 1_000_000 },
  { label: 'Từ 1.000.000đ', value: 'FROM_1M', min: 1_000_000, max: null },
];

export function priceRange(key: PriceKey | null | undefined): PriceRange | null {
  return PRICE_RANGES.find((range) => range.value === key) ?? null;
}

// ---------------------------------------------------------------- hoá đơn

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

/** "Tên - số điện thoại" của khách. */
export function customerText(customer: CustomerDto | null | undefined): string {
  if (!customer) {
    return '';
  }
  return (customer.name ?? '') + (customer.phoneNumber?.trim() ? ` - ${customer.phoneNumber}` : '');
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

/** Bảng Excel "Danh sách hóa đơn" (OrderExcel.bills, cùng cột như bản Swing). */
export function billTable(bills: readonly BillSummaryDto[]): TableExportRequest {
  return {
    title: 'Danh sách hóa đơn',
    fileName: 'DanhSachHoaDon.xlsx',
    columns: [
      { name: 'Mã hóa đơn' },
      { name: 'Ngày mua', format: 'DATE_TIME' },
      { name: 'Mã nhân viên' },
      { name: 'Nhân viên' },
      { name: 'Mã khách hàng' },
      { name: 'Khách hàng' },
      { name: 'Số điện thoại' },
      { name: 'Tạm tính', format: 'MONEY' },
      { name: 'Khách trả', format: 'MONEY' },
      { name: 'Hình thức thanh toán' },
      { name: 'Số đơn đổi trả', format: 'INTEGER' },
      { name: 'Voucher' },
      { name: 'Giảm voucher', format: 'MONEY' },
    ],
    rows: bills.map((b) => [
      b.orderId ?? null,
      b.orderAt ?? null,
      b.employeeId ?? null,
      b.employeeName ?? null,
      b.customerId ?? null,
      b.customerName ?? null,
      b.customerPhone ?? null,
      b.subTotal,
      b.totalDue,
      methodName(b.paymentMethod),
      b.returnCount,
      b.voucherCode ?? '',
      b.voucherDiscount,
    ]),
  };
}

// ---------------------------------------------------------------- đơn đổi trả

export function statusTone(status: ReturnStatus | null | undefined): Tone {
  switch (status) {
    case 'PENDING':
      return 'warn';
    case 'APPROVED':
      return 'success';
    case 'REJECTED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function typeTone(type: ReturnType | null | undefined): Tone {
  return type === 'EXCHANGE' ? undefined : 'info';
}

export function refundTone(status: RefundStatus | null | undefined): Tone {
  switch (status) {
    case 'PENDING':
      return 'warn';
    case 'REFUNDED':
      return 'success';
    default:
      return 'secondary';
  }
}

/** Cột "Hoàn tiền" của danh sách: rỗng khi đơn không có khoản hoàn. */
export function refundListText(status: RefundStatus | null | undefined): string {
  return !status || status === 'NONE' ? '' : refundStatusLabel(status);
}

/** Trạng thái hoàn tiền trong chi tiết đơn. */
export function refundDetail(order: ReturnOrderDto): string {
  switch (order.refundStatus ?? 'NONE') {
    case 'PENDING':
      return 'Chờ kế toán chuyển khoản, hạn ' + formatDate(order.refundDueAt, 'datetime');
    case 'REFUNDED':
      return (
        `Đã chuyển khoản ${formatDate(order.refundedAt, 'datetime')} ` +
        `(${order.refundedByName ?? ''}, mã ${order.refundReference ?? ''})`
      );
    default:
      return order.refund > 0 ? 'Mở khi đơn được xác nhận' : 'Không';
  }
}

/** Ai xử lí đơn, lúc nào. */
export function decidedText(order: ReturnOrderDto): string {
  return order.decidedByName
    ? `${statusLabel(order.status)} bởi ${order.decidedByName} lúc ${formatDate(order.decidedAt, 'datetime')}`
    : 'Chưa xử lí';
}

/** Một dòng tóm tắt tiền như bản Swing: "Trả … / Đổi … → hoàn …", "→ khách trả thêm … (Tiền mặt)". */
export function moneySummary(order: ReturnOrderDto): string {
  if (order.legacy) {
    return `Hoàn ${formatMoney(order.refund)} (đơn hệ thống cũ)`;
  }
  let money = 'Trả ' + formatMoney(order.returnValue);
  if (order.type === 'EXCHANGE') {
    money += ' / Đổi ' + formatMoney(order.exchangeValue);
  }
  if (order.refund > 0) {
    money += ' → hoàn ' + formatMoney(order.refund);
  }
  if (order.amountDue > 0) {
    money += ' → khách trả thêm ' + formatMoney(order.amountDue);
    if (order.amountDuePaymentMethod) {
      money += ` (${methodName(order.amountDuePaymentMethod)})`;
    }
  }
  return money;
}

/** Số tiền nổi bật của một đơn đổi trả: hoàn cho khách, khách trả thêm hoặc không phát sinh tiền. */
export interface Headline {
  readonly label: string;
  readonly amount: number;
  readonly tone: Tone;
  readonly caption: string;
}

/** Số tiền nổi bật: hoàn cho khách (xanh), khách trả thêm (cam) hoặc không phát sinh tiền. */
export function headline(refund: number, amountDue: number): Headline {
  if (refund > 0) {
    return {
      label: 'Hoàn cho khách',
      amount: refund,
      tone: 'success',
      caption: 'Chuyển khoản: kế toán xử lí trong 7 ngày sau khi đơn được xác nhận',
    };
  }
  if (amountDue > 0) {
    return {
      label: 'Khách trả thêm',
      amount: amountDue,
      tone: 'warn',
      caption: 'Thu tại quầy khi xác nhận đơn (tiền mặt hoặc ATM)',
    };
  }
  return {
    label: 'Không phát sinh tiền',
    amount: 0,
    tone: undefined,
    caption: 'Giá trị hàng trả bằng giá trị hàng đổi',
  };
}

/** Số tiền nổi bật của đơn đã lập (có thêm cách khách trả phần chênh lệch nếu đã xác nhận). */
export function orderHeadline(order: ReturnOrderDto): Headline {
  if (order.legacy) {
    return {
      label: 'Hoàn cho khách',
      amount: order.refund,
      tone: 'success',
      caption: 'Đơn hệ thống cũ',
    };
  }
  const result = headline(order.refund, order.amountDue);
  if (order.amountDue > 0 && order.amountDuePaymentMethod) {
    return { ...result, caption: 'Đã thu: ' + methodName(order.amountDuePaymentMethod) };
  }
  return result;
}

/** Các việc sẽ xảy ra khi xác nhận đơn (hiện trong hộp thoại xác nhận). */
export function approvalEffects(
  order: ReturnOrderDto,
  method: PaymentMethod | null | undefined,
): string[] {
  const restock = (order.lines ?? []).reduce((sum, line) => sum + line.restockQuantity, 0);
  const effects = [`Nhập lại kho ${restock} sản phẩm còn nguyên vẹn`];
  const exchange = order.exchangeItems ?? [];
  if (exchange.length > 0) {
    const given = exchange.reduce((sum, line) => sum + line.quantity, 0);
    effects.push(`Xuất kho ${given} sản phẩm giao cho khách`);
  }
  if (order.amountDue > 0) {
    effects.push(
      'Thu thêm ' + formatMoney(order.amountDue) + (method ? ` (${methodName(method)})` : ''),
    );
  }
  if (order.refund > 0) {
    effects.push(
      `Chuyển ${formatMoney(order.refund)} cho kế toán hoàn tiền (không chi tiền mặt tại quầy)`,
    );
  }
  return effects;
}

/** Các câu báo sau khi lập đơn (như hộp thoại của bản Swing), mỗi phần tử một dòng. */
export function createdMessage(created: ReturnOrderDto): string[] {
  const lines = [`Đã tạo đơn ${created.returnOrderId}, đang chờ xác nhận.`];
  if (created.refund > 0) {
    lines.push(
      `Khách được hoàn ${formatMoney(created.refund)} qua chuyển khoản (kế toán xử lí trong 7 ngày sau khi đơn được xác nhận).`,
    );
  }
  if (created.amountDue > 0) {
    lines.push(`Khách cần trả thêm ${formatMoney(created.amountDue)} khi xác nhận đơn.`);
  }
  lines.push('Xác nhận đơn tại "Quản lí đơn đổi trả".');
  return lines;
}

export function bankText(bank: BankAccount | null | undefined): string {
  return bank ? `${bank.accountHolder} - ${bank.accountNumber} - ${bank.bankName}` : '';
}

/** Phần nhắc thêm khi xác nhận/từ chối lỗi vì quầy chưa mở ca (ReturnsView.CASH_HINT, bản web). */
export const CASH_HINT = ' (mở ca ở thanh ca trên cùng)';

// ---------------------------------------------------------------- hoàn tiền

/** Dòng tóm tắt của danh sách hoàn tiền. */
export function refundSummary(status: RefundStatus, total: number, overdueInPage: number): string {
  return status === 'REFUNDED'
    ? `${formatNumber(total)} khoản đã hoàn`
    : `${formatNumber(total)} khoản chờ hoàn` +
        (overdueInPage > 0 ? `, ${formatNumber(overdueInPage)} khoản quá hạn trong trang` : '');
}

/** Đường hoàn: ví MoMo (tự động, kèm trạng thái lệnh hoàn) hoặc chuyển khoản tay. */
export function channel(refund: RefundDto): string {
  return refund.gatewayStatus ? 'MoMo: ' + gatewayLabel(refund.gatewayStatus) : 'Chuyển khoản';
}

/** "dd/MM/yyyy HH:mm · Quá hạn" của cột Hạn chót. */
export function dueText(refund: RefundDto): string {
  return formatDate(refund.dueAt, 'datetime') + (refund.overdue ? ' · Quá hạn' : '');
}

/** Khung thông báo về lệnh hoàn qua MoMo của một khoản, `null` khi khoản chuyển khoản tay. */
export function gatewayNote(refund: RefundDto): { text: string; tone: Tone } | null {
  const status = refund.gatewayStatus;
  if (!status) {
    return null;
  }
  const tone: Tone =
    status === 'SUCCEEDED' || status === 'DONE_MANUALLY'
      ? 'success'
      : status === 'FAILED'
        ? 'danger'
        : 'warn';
  const text =
    status === 'PENDING'
      ? 'Đã gửi lệnh hoàn qua ví MoMo, đang chờ MoMo trả kết quả. Không chuyển khoản thêm.'
      : status === 'SUCCEEDED'
        ? 'Đã hoàn về ví MoMo của khách.'
        : status === 'FAILED'
          ? 'MoMo từ chối lệnh hoàn. Gửi lại lệnh hoàn, hoặc chuyển khoản cho khách rồi ghi nhận.'
          : gatewayLabel(status);
  return { text: text + (refund.gatewayMessage ? ` (${refund.gatewayMessage})` : ''), tone };
}

/** "Đã chuyển khoản" bấm được: khoản đang chờ, không đang chờ MoMo trả kết quả. */
export function canComplete(refund: RefundDto): boolean {
  return refund.status === 'PENDING' && refund.gatewayStatus !== 'PENDING';
}

/** "Gửi lại lệnh hoàn MoMo" bấm được: MoMo đã từ chối lệnh hoàn. */
export function canRetryGateway(refund: RefundDto): boolean {
  return refund.status === 'PENDING' && refund.gatewayStatus === 'FAILED';
}

/** Kiểm mã giao dịch khi ghi nhận đã chuyển khoản; lời nhắn hoặc `null`. */
export function referenceProblem(reference: string): string | null {
  const text = reference.trim();
  if (text === '') {
    return 'Vui lòng nhập mã giao dịch chuyển khoản';
  }
  return text.length > 100 ? 'Mã giao dịch tối đa 100 kí tự' : null;
}

export function refundFileName(status: RefundStatus): string {
  return status === 'REFUNDED' ? 'DaHoanTien.xlsx' : 'ChoHoanTien.xlsx';
}

/** Bảng Excel của danh sách hoàn tiền (OrderExcel.refunds). */
export function refundTable(
  refunds: readonly RefundDto[],
  status: RefundStatus,
): TableExportRequest {
  return {
    title: status === 'PENDING' ? 'Khoản chờ hoàn tiền' : 'Khoản đã hoàn tiền',
    fileName: refundFileName(status),
    columns: [
      { name: 'Mã đơn đổi trả' },
      { name: 'Mã hóa đơn' },
      { name: 'Khách hàng' },
      { name: 'Số điện thoại' },
      { name: 'Số tiền', format: 'MONEY' },
      { name: 'Ngân hàng' },
      { name: 'Số tài khoản' },
      { name: 'Chủ tài khoản' },
      { name: 'Xác nhận lúc', format: 'DATE_TIME' },
      { name: 'Hạn chót', format: 'DATE_TIME' },
      { name: 'Quá hạn' },
      { name: 'Hoàn lúc', format: 'DATE_TIME' },
      { name: 'Người hoàn' },
      { name: 'Mã giao dịch' },
      { name: 'Hoàn qua' },
    ],
    rows: refunds.map((r) => [
      r.returnOrderId ?? null,
      r.orderId ?? null,
      r.customerName ?? null,
      r.customerPhone ?? null,
      r.amount,
      r.bankAccount?.bankName ?? null,
      r.bankAccount?.accountNumber ?? null,
      r.bankAccount?.accountHolder ?? null,
      r.approvedAt ?? null,
      r.dueAt ?? null,
      r.overdue ? 'Quá hạn' : '',
      r.refundedAt ?? null,
      r.refundedByName ?? null,
      r.reference ?? null,
      channel(r),
    ]),
  };
}
