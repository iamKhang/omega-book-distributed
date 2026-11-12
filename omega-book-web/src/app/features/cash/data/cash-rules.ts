import type {
  CashCountLine,
  CashSessionDto,
  CashSessionSummaryDto,
  CashTotalsDto,
  DayClosePreviewDto,
  PaymentAttemptStatus,
  PaymentIssue,
  PaymentProvider,
  PaymentTransactionDto,
  GatewayRefundStatus,
} from '../../../core/api/model';
import { varianceText } from '../../../core/cash/cash-register.store';
import { formatMoney } from '../../../shared/pipes/format';
import type { Tone } from '../../../shared/utils/tone';

/** Dưới mức này coi như khớp (StaffParts.EPSILON). */
export const EPSILON = 0.5;

export function differs(value: number | null | undefined): boolean {
  return value !== null && value !== undefined && Math.abs(value) >= EPSILON;
}

/** Màu chênh lệch: khớp xanh, thừa vàng, thiếu đỏ. */
export function varianceTone(variance: number | null | undefined): Tone {
  if (variance === null || variance === undefined) {
    return 'secondary';
  }
  if (!differs(variance)) {
    return 'success';
  }
  return variance > 0 ? 'warn' : 'danger';
}

export { varianceText };

export function moneyOrDash(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : formatMoney(value);
}

// ------------------------------------------------------------------ ca thu ngân (CashRules)

export type Handling =
  '' | 'Chưa giải trình' | 'Chờ quản lý xác nhận' | 'Quản lý đã xác nhận' | 'Đã giải trình';

export function handling(item: CashSessionSummaryDto): Handling {
  if (item.status === 'OPEN' || !differs(item.variance)) {
    return '';
  }
  if (!item.explained) {
    return 'Chưa giải trình';
  }
  if (item.needsReview && !item.reviewed) {
    return 'Chờ quản lý xác nhận';
  }
  return item.needsReview ? 'Quản lý đã xác nhận' : 'Đã giải trình';
}

export function handlingTone(value: Handling): Tone {
  switch (value) {
    case 'Chưa giải trình':
      return 'danger';
    case 'Chờ quản lý xác nhận':
      return 'warn';
    case 'Quản lý đã xác nhận':
    case 'Đã giải trình':
      return 'success';
    default:
      return 'secondary';
  }
}

export function attention(item: CashSessionSummaryDto): boolean {
  const value = handling(item);
  return value === 'Chưa giải trình' || value === 'Chờ quản lý xác nhận';
}

export function statusLabel(status: string | null | undefined): string {
  return status === 'OPEN' ? 'Đang mở' : status === 'CLOSED' ? 'Đã kết ca' : (status ?? '');
}

export function closedWithVariance(session: CashSessionDto | null | undefined): boolean {
  return !!session && session.status === 'CLOSED' && differs(session.variance);
}

export function participant(session: CashSessionDto, me: string | null | undefined): boolean {
  return (
    !!me && (me === session.openedById || me === session.closedById || me === session.witnessId)
  );
}

export function canExplain(
  session: CashSessionDto | null | undefined,
  manage: boolean,
  me: string | null | undefined,
): boolean {
  return !!session && closedWithVariance(session) && (manage || participant(session, me));
}

export function pendingReview(session: CashSessionDto | null | undefined): boolean {
  return !!session && session.status === 'CLOSED' && session.needsReview && !session.reviewedByName;
}

export function canReview(
  session: CashSessionDto | null | undefined,
  manage: boolean,
  me: string | null | undefined,
): boolean {
  return (
    pendingReview(session) &&
    manage &&
    !!session!.explanation &&
    (!me || me !== session!.openedById)
  );
}

/** Vì sao chưa xác nhận được (CashRules.reviewHint), `null` khi được. */
export function reviewHint(
  session: CashSessionDto | null | undefined,
  manage: boolean,
  me: string | null | undefined,
): string | null {
  if (!pendingReview(session)) {
    return 'Ca không chờ quản lý xác nhận';
  }
  if (!session!.explanation) {
    return 'Cần ghi lí do chênh lệch trước khi quản lý xác nhận';
  }
  if (!manage) {
    return 'Cần quyền duyệt chênh lệch quỹ tại cửa hàng của ca';
  }
  if (me && me === session!.openedById) {
    return 'Người mở ca không tự xác nhận chênh lệch của mình';
  }
  return null;
}

export function canClose(
  session: CashSessionDto | null | undefined,
  manage: boolean,
  me: string | null | undefined,
): boolean {
  return !!session && session.status === 'OPEN' && (manage || (!!me && me === session.openedById));
}

/** "500.000×2, 200.000×1" (bỏ mệnh giá không có tờ nào). */
export function countsText(lines: readonly CashCountLine[] | null | undefined): string {
  return (lines ?? [])
    .filter((line) => line.quantity > 0)
    .map((line) => `${line.denomination.toLocaleString('vi-VN')}×${line.quantity}`)
    .join(', ');
}

/** Tiền đầu ca, kèm "(ca trước để lại X)" khi khác. */
export function openingText(session: CashSessionDto): string {
  let text = formatMoney(session.openingCounted);
  if (
    session.openingExpected !== null &&
    session.openingExpected !== undefined &&
    Math.abs(session.openingCounted - session.openingExpected) >= EPSILON
  ) {
    text += ` (ca trước để lại ${formatMoney(session.openingExpected)})`;
  }
  return text;
}

/** Tiền mặt vào két (bán + đổi), thu ATM (bán + đổi): như CashTotalsDto.cashIn(), atmIn(). */
export function cashIn(totals: CashTotalsDto | null | undefined): number {
  return totals ? totals.cashSales + totals.cashExchange : 0;
}

export function atmIn(totals: CashTotalsDto | null | undefined): number {
  return totals ? totals.atmSales + totals.atmExchange : 0;
}

// ------------------------------------------------------------------ kết toán ngày

export function previewMessage(preview: DayClosePreviewDto | null | undefined): string | null {
  if (!preview) {
    return null;
  }
  if (preview.dayCloseId) {
    return `Ngày này đã kết toán: phiếu ${preview.dayCloseId}`;
  }
  const blockers = preview.blockers ?? [];
  if (blockers.length > 0) {
    return 'Chưa chốt được:\n- ' + blockers.join('\n- ');
  }
  return 'Ngày này đã đủ điều kiện kết toán';
}

export function previewTone(preview: DayClosePreviewDto | null | undefined): Tone {
  if (!preview) {
    return 'secondary';
  }
  if (preview.dayCloseId) {
    return 'info';
  }
  return (preview.blockers ?? []).length === 0 ? 'success' : 'danger';
}

export function atmDifference(
  atmSettlement: number | null,
  preview: DayClosePreviewDto | null | undefined,
): string {
  if (atmSettlement === null || !preview?.totals) {
    return '';
  }
  return varianceText(atmSettlement - atmIn(preview.totals)) + ' so với hệ thống';
}

export function dayCloseError(
  preview: DayClosePreviewDto | null | undefined,
  storeId: string | null,
  date: string | null,
): string | null {
  if (
    !preview ||
    !storeId ||
    !date ||
    preview.storeId !== storeId ||
    preview.businessDate !== date
  ) {
    return 'Vui lòng chờ tải xong số liệu ngày';
  }
  if (preview.dayCloseId) {
    return `Ngày này đã kết toán: phiếu ${preview.dayCloseId}`;
  }
  const blockers = preview.blockers ?? [];
  if (blockers.length > 0) {
    return 'Chưa chốt được ngày này:\n- ' + blockers.join('\n- ');
  }
  return null;
}

export function atmError(atmSettlement: number | null): string | null {
  return atmSettlement === null || atmSettlement < 0
    ? 'Vui lòng nhập tổng tiền theo phiếu chốt máy POS'
    : null;
}

// ------------------------------------------------------------------ đối soát thanh toán

export const PROVIDERS: readonly { readonly value: PaymentProvider; readonly label: string }[] = [
  { value: 'PAYOS', label: 'PayOS' },
  { value: 'MOMO', label: 'MoMo' },
];

export const ATTEMPT_STATUSES: readonly {
  readonly value: PaymentAttemptStatus;
  readonly label: string;
  readonly tone: Tone;
}[] = [
  { value: 'PENDING', label: 'Chờ thanh toán', tone: 'info' },
  { value: 'PAID', label: 'Đã thanh toán', tone: 'success' },
  { value: 'CANCELLED', label: 'Đã huỷ', tone: 'secondary' },
  { value: 'EXPIRED', label: 'Hết hạn', tone: 'secondary' },
  { value: 'FAILED', label: 'Lỗi', tone: 'danger' },
];

const ISSUES: Record<PaymentIssue, string> = {
  LATE_PAYMENT: 'Tiền tới sau khi mã đã huỷ hoặc hết hạn',
  AMOUNT_MISMATCH: 'Sai số tiền',
  ORDER_NOT_CREATED: 'Đã nhận tiền nhưng chưa tạo được hoá đơn',
  ALREADY_COMPLETED: 'Đơn đã hoàn tất theo cách khác',
  MANUAL_CONFIRMED: 'Xác nhận tay, cổng chưa xác nhận',
  REFUND_FAILED: 'Hoàn tiền qua cổng lỗi',
};

const REFUND_STATUSES: Record<GatewayRefundStatus, string> = {
  PENDING: 'Đang hoàn',
  SUCCEEDED: 'Đã hoàn qua cổng',
  FAILED: 'Hoàn qua cổng lỗi',
  MANUAL: 'Chờ chuyển khoản tay',
  DONE_MANUALLY: 'Đã hoàn tay',
};

export function providerLabel(provider: PaymentProvider | null | undefined): string {
  return PROVIDERS.find((p) => p.value === provider)?.label ?? provider ?? '';
}

export function attemptStatusLabel(status: PaymentAttemptStatus | null | undefined): string {
  return ATTEMPT_STATUSES.find((s) => s.value === status)?.label ?? status ?? '';
}

export function attemptStatusTone(status: PaymentAttemptStatus | null | undefined): Tone {
  return ATTEMPT_STATUSES.find((s) => s.value === status)?.tone ?? 'secondary';
}

export function issueLabel(issue: PaymentIssue | null | undefined): string {
  return issue ? (ISSUES[issue] ?? issue) : '';
}

export function refundStatusLabel(status: GatewayRefundStatus | null | undefined): string {
  return status ? (REFUND_STATUSES[status] ?? status) : '';
}

export function needsAttention(t: PaymentTransactionDto | null | undefined): boolean {
  return !!t?.issue && !t.resolvedAt;
}

/** Việc trong nhật kí cổng thanh toán (mã do máy chủ ghi) → chữ cho người dùng. */
const EVENT_KINDS: Record<string, string> = {
  CREATE: 'Tạo mã',
  QUERY: 'Hỏi trạng thái',
  CANCEL: 'Huỷ mã',
  CANCEL_LOCAL: 'Huỷ mã tại quầy',
  EXPIRE: 'Hết hạn',
  WEBHOOK: 'Cổng báo kết quả',
  BILL: 'Tạo hoá đơn',
  MANUAL_CONFIRM: 'Xác nhận tay',
  RESOLVE: 'Đánh dấu đã xử lí',
  REFUND: 'Hoàn tiền',
  REFUND_REQUEST: 'Yêu cầu hoàn tiền',
  REFUND_QUERY: 'Hỏi kết quả hoàn tiền',
};

/** Kết quả trong nhật kí cổng thanh toán → chữ cho người dùng. */
const EVENT_OUTCOMES: Record<string, string> = {
  OK: 'Thành công',
  SUCCESS: 'Thành công',
  NOT_SUCCESS: 'Không thành công',
  ERROR: 'Lỗi',
  FAILED: 'Thất bại',
  REJECTED: 'Bị từ chối',
  INVALID_SIGNATURE: 'Sai chữ ký',
  MALFORMED: 'Dữ liệu không hợp lệ',
  DISABLED: 'Cổng chưa bật',
  UNKNOWN_ORDER: 'Không rõ giao dịch',
  SKIPPED: 'Bỏ qua',
  CREATED: 'Đã tạo',
  CONFIRMED: 'Đã xác nhận',
  GATEWAY_CONFIRMED: 'Cổng đã xác nhận',
  RESOLVED: 'Đã xử lí',
  PAID: 'Đã nhận tiền',
  CANCELLED: 'Đã huỷ',
  EXPIRED: 'Hết hạn',
  DUPLICATE: 'Đã ghi nhận trước đó',
  EXTRA_PAYMENT: 'Tiền tới thêm',
};

export function eventKindLabel(kind: string | null | undefined): string {
  return kind ? (EVENT_KINDS[kind] ?? kind) : '';
}

export function eventOutcomeLabel(outcome: string | null | undefined): string {
  if (!outcome) {
    return '';
  }
  return EVENT_OUTCOMES[outcome] ?? ISSUES[outcome as PaymentIssue] ?? outcome;
}

/** Cột "Vấn đề": tên vấn đề, kèm "(đã xử lí)". */
export function issueText(t: PaymentTransactionDto): string {
  if (!t.issue) {
    return '';
  }
  return issueLabel(t.issue) + (t.resolvedAt ? ' (đã xử lí)' : '');
}

/** Hoàn qua MoMo được: MoMo, đã trả, chưa có hoá đơn, còn tiền chưa hoàn. */
export function canRefund(t: PaymentTransactionDto | null | undefined): boolean {
  return (
    !!t &&
    t.provider === 'MOMO' &&
    t.status === 'PAID' &&
    !t.orderId &&
    (t.paidAmount ?? 0) - (t.refundedAmount ?? 0) > EPSILON
  );
}

/** Số tiền còn hoàn được qua cổng. */
export function refundable(t: PaymentTransactionDto): number {
  return Math.max(0, (t.paidAmount ?? 0) - (t.refundedAmount ?? 0));
}

/** Lời khuyên xử lí một vấn đề (PaymentTransactionsView.advice). */
export function advice(t: PaymentTransactionDto): string | null {
  switch (t.issue) {
    case 'LATE_PAYMENT':
    case 'ALREADY_COMPLETED':
      return 'Hoàn tiền cho khách (MoMo: "Hoàn qua MoMo"; PayOS: chuyển khoản) hoặc bán lại đơn, rồi đánh dấu đã xử lí.';
    case 'AMOUNT_MISMATCH':
      return 'Liên hệ khách để hoàn phần chênh lệch hoặc thu thêm, rồi đánh dấu đã xử lí.';
    case 'ORDER_NOT_CREATED':
      return 'Bấm "Hỏi lại cổng" để tạo lại hoá đơn; không được thì hoàn tiền cho khách rồi đánh dấu đã xử lí.';
    case 'MANUAL_CONFIRMED':
      return 'Kiểm tra sao kê: tiền đã về thì đánh dấu đã xử lí.';
    case 'REFUND_FAILED':
      return 'Gửi lại ở màn hình Hoàn tiền hoặc chuyển khoản trả khách.';
    default:
      return null;
  }
}
