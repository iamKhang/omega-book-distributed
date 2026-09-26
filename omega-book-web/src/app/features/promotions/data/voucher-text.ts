import type {
  VoucherBatchDto,
  VoucherCodeCounts,
  VoucherCodeDto,
  VoucherEntryLockDto,
  VoucherFailedAttemptDto,
} from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { CUSTOMER_RANKS, labelOf } from '../../../shared/utils/catalog-labels';
import { REJECT_REASONS } from './promo-labels';
import { storesSuffix } from './promotion-text';

/**
 * Chữ của đợt voucher (VoucherText của omega-book-documents, in trên phiếu; VoucherPreview của máy
 * quầy): mức giảm, đối tượng, hạn dùng, câu xem trước, tiến độ phát hành mã.
 */

export const NO_COUNTS: VoucherCodeCounts = {
  total: 0,
  unissued: 0,
  issued: 0,
  used: 0,
  expired: 0,
  cancelled: 0,
};

/** Số nguyên thì không phần thập phân, còn lại như Java (`12.5`). */
function number(value: number): string {
  return String(value);
}

export function voucherDiscount(batch: VoucherBatchDto): string {
  if (batch.discountType === 'PERCENT') {
    const text = number(batch.discount) + '%';
    return batch.maxDiscount === null || batch.maxDiscount === undefined
      ? text
      : text + ', tối đa ' + formatMoney(batch.maxDiscount);
  }
  return formatMoney(batch.discount);
}

export function voucherHeadline(batch: VoucherBatchDto): string {
  if (batch.discountType === 'PERCENT') {
    return (
      'Giảm ' +
      number(batch.discount) +
      '%' +
      (batch.maxDiscount === null || batch.maxDiscount === undefined
        ? ''
        : ' (tối đa ' + formatMoney(batch.maxDiscount) + ')')
    );
  }
  return 'Giảm ' + formatMoney(batch.discount);
}

export function voucherAudience(batch: VoucherBatchDto): string {
  let text: string;
  if (!batch.membersOnly) {
    text = 'Mọi khách';
  } else {
    const rank = batch.minimumRank;
    text =
      !rank || rank === 'NOTHING'
        ? 'Thành viên'
        : 'Thành viên từ hạng ' + labelOf(CUSTOMER_RANKS, rank);
  }
  return batch.customerBound ? text + ', mã gắn tên khách' : text;
}

export function validity(batch: VoucherBatchDto): string {
  let text = '';
  if (batch.startDate || batch.endDate) {
    text += batch.startDate ? 'Từ ' + formatDate(batch.startDate) : 'Từ khi phát hành';
    text += batch.endDate ? ' đến ' + formatDate(batch.endDate) : '';
  }
  if (batch.validDays !== null && batch.validDays !== undefined) {
    if (text !== '') {
      text += '; ';
    }
    text += `${batch.validDays} ngày kể từ ngày phát hành`;
  }
  return text;
}

export function codeValidity(code: VoucherCodeDto): string {
  if (!code.validFrom && !code.validTo) {
    return '';
  }
  return formatDate(code.validFrom) + ' - ' + formatDate(code.validTo);
}

export function flags(batch: VoucherBatchDto): string[] {
  return [
    batch.combineWithOrderPromotion
      ? 'Dùng cùng khuyến mãi hoá đơn'
      : 'Không dùng cùng khuyến mãi hoá đơn (thay khuyến mãi hoá đơn)',
    batch.excludeDiscountedItems
      ? 'Không giảm cho hàng đang giảm giá'
      : 'Giảm cả hàng đang giảm giá',
  ];
}

function lowerFirst(text: string): string {
  return text === '' ? text : text[0].toLocaleLowerCase('vi') + text.slice(1);
}

export function previewHeadline(
  batch: VoucherBatchDto,
  allStores: boolean,
  storeNames: readonly string[],
): string {
  if (batch.discount <= 0) {
    return 'Nhập mức giảm để xem trước đợt voucher';
  }
  return (
    'Mỗi mã ' +
    lowerFirst(voucherHeadline(batch)) +
    (batch.minSubtotal > 0 ? ' cho đơn từ ' + formatMoney(batch.minSubtotal) : ' cho mọi đơn') +
    storesSuffix(allStores, storeNames)
  );
}

export function previewDetails(batch: VoucherBatchDto): string[] {
  const text = validity(batch);
  return [
    voucherAudience(batch),
    text === '' ? 'Chọn ngày kết thúc hoặc số ngày dùng của mã' : 'Hạn dùng: ' + text,
    ...flags(batch),
  ];
}

export function progressText(counts: VoucherCodeCounts | null | undefined): string {
  const c = counts ?? NO_COUNTS;
  if (c.total === 0) {
    return 'Chưa có mã';
  }
  let text = `${formatNumber(c.total)} mã · ${formatNumber(c.unissued)} chưa phát hành · ${formatNumber(c.used)} đã dùng`;
  if (c.cancelled > 0) {
    text += ` · ${formatNumber(c.cancelled)} đã huỷ`;
  }
  return text;
}

export function countsText(counts: VoucherCodeCounts | null | undefined): string {
  const c = counts ?? NO_COUNTS;
  return `${c.total} mã: ${c.unissued} chưa phát hành, ${c.issued} đã phát hành, ${c.used} đã dùng, ${c.expired} hết hạn, ${c.cancelled} đã huỷ`;
}

/** Thanh tiến độ: phần trăm từng nhóm mã (đã dùng, đã phát hành, hết hạn, đã huỷ, chưa phát hành). */
export interface ProgressPart {
  readonly key: 'used' | 'issued' | 'expired' | 'cancelled' | 'unissued';
  readonly label: string;
  readonly count: number;
  readonly percent: number;
}

export function progressParts(counts: VoucherCodeCounts | null | undefined): ProgressPart[] {
  const c = counts ?? NO_COUNTS;
  const part = (key: ProgressPart['key'], label: string, count: number): ProgressPart => ({
    key,
    label,
    count,
    percent: c.total > 0 ? (count * 100) / c.total : 0,
  });
  return [
    part('unissued', 'Chưa phát hành', c.unissued),
    part('issued', 'Đã phát hành', c.issued),
    part('used', 'Đã dùng', c.used),
    part('expired', 'Hết hạn', c.expired),
    part('cancelled', 'Đã huỷ', c.cancelled),
  ];
}

/** Mã để in: các mã chọn (nếu có), chỉ mã chưa phát hành hoặc đã phát hành còn dùng được. */
export function printable(
  all: readonly VoucherCodeDto[],
  selectedIds: ReadonlySet<number>,
): VoucherCodeDto[] {
  return all.filter(
    (code) =>
      (selectedIds.size === 0 || selectedIds.has(code.codeId)) &&
      (code.status === 'NEW' || code.status === 'ISSUED'),
  );
}

/** Số trang A4 của phiếu voucher (8 phiếu một trang, như VoucherSheetPdf). */
export function sheetPages(count: number): number {
  return Math.ceil(count / 8);
}

/** `dd/MM/yyyy HH:mm "input" (lí do)` của lần nhập sai gần nhất (đầu danh sách, UnlockDialog). */
export function lastAttempt(lock: VoucherEntryLockDto): string {
  const attempts: readonly VoucherFailedAttemptDto[] = lock.attempts ?? [];
  const last = attempts[0];
  if (!last) {
    return '';
  }
  return `${formatDate(last.at, 'datetime')} "${last.input ?? ''}" (${labelOf(REJECT_REASONS, last.reason)})`;
}
