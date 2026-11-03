import type {
  CashTotalsDto,
  PettyCashCategory,
  PettyCashDto,
  PettyCashEventDto,
  PettyCashKind,
  PettyCashPolicyDto,
  PettyCashStatus,
} from '../api/model';
import { formatDate, formatMoney } from '../../shared/pipes/format';
import type { EventItem } from '../../shared/ui/event-list';
import type { Choice } from '../../shared/utils/catalog-labels';
import type { Tone } from '../../shared/utils/tone';

/**
 * Quy tắc phiếu thu, phiếu chi quỹ tiền mặt (docs/quy-tien-mat.md), dùng chung cho hộp thoại lập
 * phiếu ở thanh ca và màn hình Phiếu thu chi. Máy chủ kiểm lại mọi điều kiện.
 */

export const PETTY_KINDS: readonly Choice<PettyCashKind>[] = [
  { label: 'Phiếu chi', value: 'CASH_OUT' },
  { label: 'Phiếu thu', value: 'CASH_IN' },
];

export const PETTY_STATUSES: readonly Choice<string>[] = [
  { label: 'Đã ghi quỹ', value: 'DONE' },
  { label: 'Đã huỷ', value: 'VOIDED' },
];

/** Lí do huỷ tối đa (như máy chủ). */
export const VOID_REASON_MAX = 500;

export function kindLabel(kind: PettyCashKind | null | undefined): string {
  return kind === 'CASH_IN' ? 'Phiếu thu' : kind === 'CASH_OUT' ? 'Phiếu chi' : '';
}

export function kindTone(kind: PettyCashKind | null | undefined): Tone {
  return kind === 'CASH_IN' ? 'success' : 'warn';
}

export function statusLabel(status: PettyCashStatus | null | undefined): string {
  return status === 'VOIDED' ? 'Đã huỷ' : status === 'DONE' ? 'Đã ghi quỹ' : '';
}

export function statusTone(status: PettyCashStatus | null | undefined): Tone {
  return status === 'VOIDED' ? 'secondary' : 'success';
}

/** "−250.000 ₫" cho phiếu chi, "+40.000 ₫" cho phiếu thu (tiền ra / vào két). */
export function signedAmount(slip: Pick<PettyCashDto, 'kind' | 'amount'>): string {
  return (slip.kind === 'CASH_IN' ? '+' : '−') + formatMoney(slip.amount);
}

/** Khoản mục của loại phiếu (theo thứ tự máy chủ trả). */
export function categoriesOf(
  policy: PettyCashPolicyDto | null | undefined,
  kind: PettyCashKind,
): Choice<PettyCashCategory>[] {
  return (policy?.categories ?? [])
    .filter((c) => c.kind === kind)
    .map((c) => ({ label: c.label ?? c.category ?? '', value: c.category! }));
}

/**
 * Phiếu chi vượt hạn mức mà người lập không có quyền duyệt: phải nhập mã, mật khẩu quản lí ngay
 * tại quầy. Phiếu thu không cần duyệt.
 */
export function needsApprover(
  kind: PettyCashKind,
  amount: number | null,
  policy: PettyCashPolicyDto | null | undefined,
): boolean {
  return (
    kind === 'CASH_OUT' &&
    !!policy &&
    !policy.canApprove &&
    amount !== null &&
    amount > policy.approvalLimit
  );
}

/** Phiếu chi vượt hạn mức (người lập có quyền duyệt thì tự duyệt). */
export function overLimit(
  kind: PettyCashKind,
  amount: number | null,
  policy: PettyCashPolicyDto | null | undefined,
): boolean {
  return kind === 'CASH_OUT' && !!policy && amount !== null && amount > policy.approvalLimit;
}

export interface PettyForm {
  readonly kind: PettyCashKind;
  readonly category: PettyCashCategory | null;
  readonly amount: string;
  readonly reason: string;
}

export type PettyErrors = Partial<Record<'category' | 'amount' | 'reason', string>>;

/** "1.500.000", "1500000", "1,500,000đ" → 1500000; `null` khi không đọc được. */
export function parseAmount(text: string): number | null {
  const digits = text.replace(/[\s.,₫đ]/gi, '');
  if (digits === '' || !/^\d+$/.test(digits)) {
    return null;
  }
  return Number(digits);
}

/** Kiểm tra ô nhập trước khi gửi (máy chủ kiểm lại). */
export function checkPettyForm(
  form: PettyForm,
  categories: readonly Choice<string>[],
): PettyErrors {
  const errors: PettyErrors = {};
  if (!form.category || !categories.some((c) => c.value === form.category)) {
    errors.category = 'Vui lòng chọn khoản mục';
  }
  const amount = parseAmount(form.amount);
  if (amount === null || amount <= 0) {
    errors.amount = 'Vui lòng nhập số tiền lớn hơn 0';
  } else if (amount > 1_000_000_000) {
    errors.amount = 'Số tiền tối đa 1.000.000.000 ₫';
  }
  const reason = form.reason.trim();
  if (reason === '') {
    errors.reason =
      form.kind === 'CASH_OUT' ? 'Vui lòng nhập lí do chi' : 'Vui lòng nhập lí do thu';
  } else if (reason.length > 500) {
    errors.reason = 'Lí do tối đa 500 kí tự';
  }
  return errors;
}

/** Huỷ được: phiếu đã ghi quỹ, ca của phiếu còn mở (máy chủ kiểm quyền duyệt tại cửa hàng). */
export function canVoid(slip: PettyCashDto | null | undefined): boolean {
  return !!slip && slip.status === 'DONE' && slip.sessionOpen;
}

const ACTIONS: Record<string, { label: string; tone: Tone }> = {
  CREATED: { label: 'Lập phiếu', tone: 'info' },
  APPROVED: { label: 'Duyệt chi vượt hạn mức', tone: 'success' },
  VOIDED: { label: 'Huỷ phiếu', tone: 'danger' },
};

/** Dòng thời gian của phiếu, mới nhất trước. */
export function pettyEvents(events: readonly PettyCashEventDto[] | null | undefined): EventItem[] {
  return [...(events ?? [])].reverse().map((e) => ({
    label: ACTIONS[e.action ?? '']?.label ?? e.action ?? '',
    tone: ACTIONS[e.action ?? '']?.tone,
    meta: `${formatDate(e.at, 'datetime')} · ${e.employeeName ?? e.employeeId ?? ''}`,
    detail: e.note,
  }));
}

/** Dòng phiếu chi, phiếu thu trong tổng của ca, kết toán ngày (chỉ khi có). */
export function pettyTotalLines(totals: CashTotalsDto | null | undefined): string[] {
  const lines: string[] = [];
  if (totals?.pettyCashOut) {
    lines.push(`Phiếu chi (ngoài bán hàng): −${formatMoney(totals.pettyCashOut)}`);
  }
  if (totals?.pettyCashIn) {
    lines.push(`Phiếu thu (ngoài bán hàng): +${formatMoney(totals.pettyCashIn)}`);
  }
  return lines;
}

/** Đường dẫn PDF của phiếu. */
export function pettyPdfUrl(id: string): string {
  return `/api/petty-cash/${encodeURIComponent(id)}/pdf`;
}
