import type {
  CustomerRank,
  DiscountType,
  PromotionKind,
  PromotionRequest,
} from '../../../core/api/model';
import { money } from '../../../shared/utils/inputs';
import { PromotionDraft } from './promotion-text';

/**
 * Kiểm tra biểu mẫu chương trình khuyến mãi và dựng yêu cầu gửi máy chủ (PromotionRules của máy
 * quầy). Lỗi theo tên trường của máy chủ để lỗi máy chủ trả về hiện đúng ô.
 */
export interface PromotionInput {
  readonly kind: PromotionKind;
  readonly name: string;
  readonly description: string;
  readonly type: DiscountType;
  readonly discount: string;
  readonly maxDiscount: string;
  readonly minSubtotal: string;
  readonly membersOnly: boolean;
  readonly minimumRank: CustomerRank | null;
  readonly excludeDiscountedItems: boolean;
  readonly allowReturns: boolean;
  readonly start: string | null;
  readonly end: string | null;
  readonly allStores: boolean;
  readonly storeIds: readonly string[];
  readonly productIds: readonly string[];
}

export type FieldErrors = Record<string, string>;

function blank(text: string | null | undefined): boolean {
  return !text || text.trim() === '';
}

/** Phần trăm: nhận dấu phẩy hoặc chấm thập phân và dấu %. */
export function percent(text: string | null | undefined): number | null {
  if (blank(text)) {
    return null;
  }
  const value = text!.trim().replace(/%/g, '').replace(/\s/g, '').replace(/,/g, '.');
  if (!/^[+-]?(\d+\.?\d*|\.\d+)$/.test(value)) {
    return null;
  }
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

/** Mức giảm theo cách giảm: phần trăm hoặc số tiền; `null` nếu trống hoặc sai. */
export function discountValue(type: DiscountType, text: string): number | null {
  return type === 'PERCENT' ? percent(text) : money(text);
}

/** Giảm tối đa: chỉ khuyến mãi hoá đơn giảm %; trống là không giới hạn. */
export function maxDiscount(input: PromotionInput): number | null {
  if (input.kind !== 'ORDER' || input.type !== 'PERCENT' || blank(input.maxDiscount)) {
    return null;
  }
  return money(input.maxDiscount);
}

/** Đơn tối thiểu: trống là 0; `null` nếu sai. */
export function minSubtotal(input: PromotionInput): number | null {
  if (input.kind !== 'ORDER' || blank(input.minSubtotal)) {
    return 0;
  }
  return money(input.minSubtotal);
}

/** Lỗi theo trường (thứ tự như trên biểu mẫu), rỗng nếu hợp lệ. */
export function validatePromotion(input: PromotionInput): FieldErrors {
  const errors: FieldErrors = {};
  const name = input.name.trim();
  if (name === '') {
    errors['name'] = 'Vui lòng nhập tên chương trình';
  } else if (name.length > 200) {
    errors['name'] = 'Tên chương trình tối đa 200 kí tự';
  }
  if (input.description.trim().length > 500) {
    errors['description'] = 'Mô tả tối đa 500 kí tự';
  }
  const discount = discountValue(input.type, input.discount);
  if (discount === null || discount <= 0) {
    errors['discount'] = 'Mức giảm phải là số lớn hơn 0';
  } else if (input.type === 'PERCENT' && discount > 100) {
    errors['discount'] = 'Mức giảm theo % không được lớn hơn 100';
  }
  if (input.kind === 'ORDER') {
    if (input.type === 'PERCENT' && !blank(input.maxDiscount)) {
      const max = maxDiscount(input);
      if (max === null || max <= 0) {
        errors['maxDiscount'] = 'Giảm tối đa phải là số tiền lớn hơn 0';
      }
    }
    const min = minSubtotal(input);
    if (min === null || min < 0) {
      errors['minSubtotal'] = 'Đơn tối thiểu phải là số tiền không âm';
    }
  }
  if (!input.start) {
    errors['startedDate'] = 'Vui lòng chọn ngày bắt đầu';
  }
  if (!input.end) {
    errors['endedDate'] = 'Vui lòng chọn ngày kết thúc';
  } else if (input.start && input.end < input.start) {
    errors['endedDate'] = 'Ngày kết thúc phải từ ngày bắt đầu trở đi';
  }
  if (!input.allStores && input.storeIds.length === 0) {
    errors['storeIds'] = 'Hãy chọn ít nhất một cửa hàng';
  }
  if (input.kind === 'PRODUCT' && input.productIds.length === 0) {
    errors['productIds'] = 'Hãy thêm sản phẩm cho chương trình';
  }
  return errors;
}

/** Yêu cầu gửi máy chủ (gọi sau khi {@link validatePromotion} rỗng). */
export function promotionRequest(input: PromotionInput): PromotionRequest {
  const order = input.kind === 'ORDER';
  const members = order && input.membersOnly;
  const description = input.description.trim();
  const max = maxDiscount(input);
  const request: PromotionRequest = {
    name: input.name.trim(),
    kind: input.kind,
    discountType: input.type,
    discount: discountValue(input.type, input.discount) ?? 0,
    minSubtotal: order ? (minSubtotal(input) ?? 0) : 0,
    membersOnly: members,
    excludeDiscountedItems: order && input.excludeDiscountedItems,
    allowReturns: !order && input.allowReturns,
    startedDate: input.start!,
    endedDate: input.end!,
    storeIds: input.allStores ? [] : [...input.storeIds],
    productIds: order ? [] : [...input.productIds],
  };
  if (description !== '') {
    request.description = description;
  }
  if (max !== null) {
    request.maxDiscount = max;
  }
  if (members && input.minimumRank) {
    request.minimumRank = input.minimumRank;
  }
  return request;
}

/** Câu xem trước của những gì đang nhập (ô sai thì bỏ qua phần đó). */
export function promotionDraft(
  input: PromotionInput,
  storeNames: readonly string[],
): PromotionDraft {
  return {
    kind: input.kind,
    type: input.type,
    discount: discountValue(input.type, input.discount),
    maxDiscount: maxDiscount(input),
    minSubtotal: minSubtotal(input) ?? 0,
    membersOnly: input.kind === 'ORDER' && input.membersOnly,
    minimumRank: input.minimumRank,
    excludeDiscountedItems: input.excludeDiscountedItems,
    allowReturns: input.allowReturns,
    start: input.start,
    end: input.end,
    allStores: input.allStores,
    storeNames,
    products: input.productIds.length,
  };
}
