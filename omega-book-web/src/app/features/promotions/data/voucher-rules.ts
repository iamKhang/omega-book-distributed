import type {
  CustomerRank,
  DiscountType,
  VoucherBatchDto,
  VoucherBatchRequest,
  VoucherBatchStatus,
} from '../../../core/api/model';
import { integer, money } from '../../../shared/utils/inputs';
import {
  checkChar,
  checkVoucherInput,
  formatVoucher,
  isPossibleVoucher,
  normalizePrefix,
  prefixProblem,
  VOUCHER_INPUT_MESSAGES,
} from '../../../shared/utils/voucher-codes';
import { FieldErrors, discountValue } from './promotion-rules';

/**
 * Kiểm tra biểu mẫu đợt voucher, dựng yêu cầu gửi máy chủ, câu xem trước (VoucherRules của máy
 * quầy); kiểm tra số mã cần sinh, khoảng mã, chuỗi tra mã (CodeDialogs, LookupDialog).
 */
export const SAMPLE_BODY = 'K7QM8XPA';
export const MAX_GENERATE = 10_000;

export interface VoucherInput {
  readonly name: string;
  readonly description: string;
  readonly prefix: string;
  readonly type: DiscountType;
  readonly discount: string;
  readonly maxDiscount: string;
  readonly minSubtotal: string;
  readonly membersOnly: boolean;
  readonly minimumRank: CustomerRank | null;
  readonly combineWithOrderPromotion: boolean;
  readonly excludeDiscountedItems: boolean;
  readonly customerBound: boolean;
  readonly start: string | null;
  readonly end: string | null;
  readonly validDays: string;
  readonly allStores: boolean;
  readonly storeIds: readonly string[];
}

function blank(text: string | null | undefined): boolean {
  return !text || text.trim() === '';
}

/** Mã mẫu theo tiền tố ("TET26-K7QM-8XPA-?"). */
export function exampleCode(prefix: string | null | undefined): string {
  const body = normalizePrefix(prefix) + SAMPLE_BODY;
  return formatVoucher(body + checkChar(body));
}

/** Lỗi tiền tố, hoặc "Ví dụ mã: ...". */
export function prefixHint(prefix: string | null | undefined): string {
  return prefixProblem(prefix) ?? 'Ví dụ mã: ' + exampleCode(prefix);
}

export function voucherMaxDiscount(input: VoucherInput): number | null {
  return input.type !== 'PERCENT' || blank(input.maxDiscount) ? null : money(input.maxDiscount);
}

export function voucherMinSubtotal(input: VoucherInput): number | null {
  return blank(input.minSubtotal) ? 0 : money(input.minSubtotal);
}

/** Số ngày dùng: trống `null`, sai `-1`. */
export function validDays(input: VoucherInput): number | null {
  if (blank(input.validDays)) {
    return null;
  }
  return integer(input.validDays.replace(/[.,]/g, '')) ?? -1;
}

/** Đợt đã kích hoạt: chỉ sửa tên, mô tả, ngày kết thúc. */
export function limited(
  editing: VoucherBatchDto | null,
  status: VoucherBatchStatus | null | undefined,
): boolean {
  return editing !== null && status !== 'DRAFT';
}

export function validateBatch(
  input: VoucherInput,
  editing: VoucherBatchDto | null,
  status: VoucherBatchStatus | null | undefined,
  prefixFrozen: boolean,
  today: string,
): FieldErrors {
  const errors: FieldErrors = {};
  const name = input.name.trim();
  if (name === '') {
    errors['name'] = 'Vui lòng nhập tên đợt phát hành';
  } else if (name.length > 200) {
    errors['name'] = 'Tên đợt tối đa 200 kí tự';
  }
  if (input.description.trim().length > 500) {
    errors['description'] = 'Mô tả tối đa 500 kí tự';
  }
  if (editing && limited(editing, status)) {
    if (!input.end && (editing.validDays === null || editing.validDays === undefined)) {
      errors['endDate'] = 'Đợt không có số ngày dùng nên phải có ngày kết thúc';
    } else if (input.end && editing.startDate && input.end < editing.startDate) {
      errors['endDate'] = 'Ngày kết thúc phải từ ngày bắt đầu trở đi';
    } else if (input.end && input.end !== editing.endDate && input.end < today) {
      errors['endDate'] = 'Ngày kết thúc mới không được trước hôm nay';
    }
    return errors;
  }
  if (!prefixFrozen) {
    const problem = prefixProblem(input.prefix);
    if (problem) {
      errors['prefix'] = problem;
    }
  }
  const discount = discountValue(input.type, input.discount);
  if (discount === null || discount <= 0) {
    errors['discount'] = 'Mức giảm phải là số lớn hơn 0';
  } else if (input.type === 'PERCENT' && discount > 100) {
    errors['discount'] = 'Mức giảm theo % không được lớn hơn 100';
  }
  if (input.type === 'PERCENT' && !blank(input.maxDiscount)) {
    const max = voucherMaxDiscount(input);
    if (max === null || max <= 0) {
      errors['maxDiscount'] = 'Giảm tối đa phải là số tiền lớn hơn 0';
    }
  }
  const min = voucherMinSubtotal(input);
  if (min === null || min < 0) {
    errors['minSubtotal'] = 'Đơn tối thiểu phải là số tiền không âm';
  }
  const days = validDays(input);
  if (days !== null && (days <= 0 || days > 3650)) {
    errors['validDays'] = 'Số ngày dùng phải là số nguyên từ 1 đến 3650';
  }
  if (!input.end && days === null) {
    errors['endDate'] = 'Hãy chọn ngày kết thúc của đợt hoặc nhập số ngày dùng của mã';
  } else if (input.start && input.end && input.end < input.start) {
    errors['endDate'] = 'Ngày kết thúc phải từ ngày bắt đầu trở đi';
  } else if (input.end && input.end < today) {
    errors['endDate'] = 'Ngày kết thúc không được trước hôm nay';
  }
  if (!input.allStores && input.storeIds.length === 0) {
    errors['storeIds'] = 'Hãy chọn ít nhất một cửa hàng';
  }
  return errors;
}

function optional<K extends keyof VoucherBatchRequest>(
  request: VoucherBatchRequest,
  key: K,
  value: VoucherBatchRequest[K] | null | undefined,
): void {
  if (value !== null && value !== undefined) {
    request[key] = value;
  }
}

export function batchRequest(
  input: VoucherInput,
  editing: VoucherBatchDto | null,
  status: VoucherBatchStatus | null | undefined,
  prefixFrozen: boolean,
  editingStoreIds: readonly string[],
): VoucherBatchRequest {
  const description = input.description.trim();
  const name = input.name.trim();
  let request: VoucherBatchRequest;
  if (editing && limited(editing, status)) {
    const b = editing;
    request = {
      name,
      discountType: b.discountType ?? 'PRICE',
      discount: b.discount,
      minSubtotal: b.minSubtotal,
      membersOnly: b.membersOnly,
      combineWithOrderPromotion: b.combineWithOrderPromotion,
      excludeDiscountedItems: b.excludeDiscountedItems,
      customerBound: b.customerBound,
      storeIds: [...editingStoreIds],
    };
    optional(request, 'prefix', b.prefix);
    optional(request, 'maxDiscount', b.maxDiscount);
    optional(request, 'minimumRank', b.minimumRank);
    optional(request, 'startDate', b.startDate);
    optional(request, 'endDate', input.end);
    optional(request, 'validDays', b.validDays);
  } else {
    const prefix = prefixFrozen && editing ? (editing.prefix ?? '') : normalizePrefix(input.prefix);
    const days = validDays(input);
    request = {
      name,
      discountType: input.type,
      discount: discountValue(input.type, input.discount) ?? 0,
      minSubtotal: voucherMinSubtotal(input) ?? 0,
      membersOnly: input.membersOnly,
      combineWithOrderPromotion: input.combineWithOrderPromotion,
      excludeDiscountedItems: input.excludeDiscountedItems,
      customerBound: input.customerBound,
      storeIds: input.allStores ? [] : [...input.storeIds],
    };
    optional(request, 'prefix', prefix === '' ? null : prefix);
    optional(request, 'maxDiscount', voucherMaxDiscount(input));
    optional(request, 'minimumRank', input.membersOnly ? input.minimumRank : null);
    optional(request, 'startDate', input.start);
    optional(request, 'endDate', input.end);
    optional(request, 'validDays', days);
  }
  optional(request, 'description', description === '' ? null : description);
  return request;
}

/** Đợt đang soạn để viết câu xem trước. */
export function batchDraft(input: VoucherInput): VoucherBatchDto {
  const days = validDays(input);
  return {
    name: input.name,
    prefix: normalizePrefix(input.prefix),
    discountType: input.type,
    discount: discountValue(input.type, input.discount) ?? 0,
    maxDiscount: voucherMaxDiscount(input) ?? undefined,
    minSubtotal: voucherMinSubtotal(input) ?? 0,
    membersOnly: input.membersOnly,
    minimumRank: input.minimumRank ?? undefined,
    combineWithOrderPromotion: input.combineWithOrderPromotion,
    excludeDiscountedItems: input.excludeDiscountedItems,
    customerBound: input.customerBound,
    startDate: input.start ?? undefined,
    endDate: input.end ?? undefined,
    validDays: days === null || days <= 0 ? undefined : days,
  };
}

/** Lỗi số mã cần sinh (CodeDialogs.quantityProblem). */
export function quantityProblem(text: string): string | null {
  const quantity = integer(text.replace(/[.,]/g, ''));
  if (quantity === null) {
    return 'Số mã phải là số nguyên';
  }
  if (quantity < 1 || quantity > MAX_GENERATE) {
    return 'Mỗi lần sinh từ 1 đến 10.000 mã';
  }
  return null;
}

export function quantityOf(text: string): number {
  return integer(text.replace(/[.,]/g, '')) ?? 0;
}

/** Khoảng mã cần mã đầu và mã cuối đầy đủ (mã đã che có dấu `*`). */
export function rangeProblem(from: string, to: string): string | null {
  const f = from.trim();
  const t = to.trim();
  if (f === '' || t === '' || f.includes('*') || t.includes('*')) {
    return 'Nhập đầy đủ mã đầu và mã cuối của khoảng (mã in trên phiếu)';
  }
  return null;
}

/** Lỗi chuỗi tra mã (LookupDialog.inputProblem). */
export function lookupProblem(text: string): string | null {
  if (blank(text)) {
    return 'Nhập mã voucher cần tra';
  }
  if (!isPossibleVoucher(text)) {
    return VOUCHER_INPUT_MESSAGES[checkVoucherInput(text)] || 'Mã voucher không hợp lệ';
  }
  return null;
}
