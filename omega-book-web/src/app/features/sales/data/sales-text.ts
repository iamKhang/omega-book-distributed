import type {
  CustomerDto,
  CustomerRank,
  ProductDto,
  PromotionDto,
  QuoteLine,
  QuoteResponse,
} from '../../../core/api/model';
import { Problem } from '../../../core/errors/problem';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import type { Tone } from '../../../shared/utils/tone';

/**
 * Chữ hiển thị của màn hình Bán hàng: chép `SalesText` của máy quầy JavaFX (cùng câu chữ như bản
 * Swing), tách khỏi giao diện để kiểm tra bằng unit test.
 */
/** Giọng của thông báo trên màn hình Bán hàng (tập con của `Tone` chung). */
export type NoticeTone = Extract<Tone, 'success' | 'info' | 'warn' | 'danger'>;

export interface Notice {
  readonly tone: NoticeTone;
  readonly text: string;
}

/** Còn ít hơn hoặc bằng số này sau đơn thì nhắc tồn kho. */
export const LOW_STOCK = 2;
/** Lưới sản phẩm: tồn tại cửa hàng tới mức này thì nhãn cảnh báo. */
export const GRID_LOW_STOCK = 5;

const RANKS: Record<CustomerRank, string> = {
  NOTHING: 'Không',
  SILVER: 'Bạc',
  GOLD: 'Vàng',
  DIAMOND: 'Kim cương',
};

export function rankName(rank: CustomerRank | null | undefined): string {
  return rank ? RANKS[rank] : '';
}

const money = formatMoney;

/** Tên khuyến mãi sản phẩm của dòng; hàng khuyến mãi không đổi trả thì ghi rõ. */
export function promotionNote(line: QuoteLine): string {
  if (!line.promotionName) {
    return '';
  }
  return line.returnable ? line.promotionName : `${line.promotionName} - không đổi trả`;
}

/** Giá một sản phẩm sau giảm. */
export function unitNet(line: QuoteLine): number {
  return Math.max(0, line.unitPrice - line.unitDiscount);
}

/** Nhắc tồn kho của một dòng sau khi bán đúng số lượng này; `null` khi còn nhiều. */
export function stockWarning(line: QuoteLine): string | null {
  const left = line.inventory - line.quantity;
  if (left < 0) {
    return `Chỉ còn ${line.inventory} trong kho`;
  }
  if (left === 0) {
    return 'Hết hàng sau đơn này';
  }
  if (left <= LOW_STOCK) {
    return `Còn ${left} sau đơn này`;
  }
  return null;
}

export function stockBadge(product: ProductDto): string {
  const stock = product.storeInventory;
  return stock <= 0 ? 'Hết hàng' : `Còn ${stock}`;
}

export function stockTone(product: ProductDto): NoticeTone | 'neutral' {
  const stock = product.storeInventory;
  if (stock <= 0) {
    return 'danger';
  }
  return stock <= GRID_LOW_STOCK ? 'warn' : 'neutral';
}

/** Gợi ý bỏ mã khi khuyến mãi hoá đơn tự động giảm nhiều hơn voucher. */
export function betterPromotionHint(quote: QuoteResponse | null): string | null {
  const better = !quote || !quote.voucher ? null : (quote.betterPromotion ?? null);
  if (!better || !quote?.voucher) {
    return null;
  }
  return `Khuyến mãi "${better.promotion?.name}" giảm ${money(better.discountAmount)}, nhiều hơn voucher (${money(quote.voucher.discountAmount)}): bỏ mã?`;
}

/**
 * Thông báo dưới giỏ hàng: khuyến mãi hoá đơn đang áp dụng, voucher, gợi ý bỏ mã, khuyến mãi gần
 * đạt (mua thêm bao nhiêu) và số dòng hàng khuyến mãi không đổi trả.
 */
export function notices(quote: QuoteResponse | null): Notice[] {
  const result: Notice[] = [];
  if (!quote) {
    return result;
  }
  const applied = quote.appliedPromotion;
  if (applied) {
    result.push({
      tone: 'success',
      text: `Đang áp dụng "${applied.promotion?.name}": giảm ${money(applied.discountAmount)}`,
    });
  }
  const voucher = quote.voucher;
  if (voucher) {
    result.push({
      tone: 'success',
      text: `Voucher ${voucher.code}: giảm ${money(voucher.discountAmount)}${voucher.combinable ? '' : ' (thay khuyến mãi hoá đơn)'}`,
    });
  }
  const better = betterPromotionHint(quote);
  if (better) {
    result.push({ tone: 'warn', text: better });
  }
  const hint = quote.promotionHints?.[0];
  if (hint) {
    result.push({
      tone: 'info',
      text: `Mua thêm ${money(hint.missingAmount)} để được giảm ${money(hint.discountAmount)} (${hint.promotion?.name})`,
    });
  }
  const locked = (quote.lines ?? []).filter((line) => !line.returnable).length;
  if (locked > 0) {
    result.push({
      tone: 'warn',
      text: `${locked} sản phẩm khuyến mãi không đổi trả, hãy báo khách`,
    });
  }
  return result;
}

function trimNumber(value: number): string {
  return Number.isInteger(value) ? String(value) : String(value).replace('.', ',');
}

export function discountText(promotion: PromotionDto): string {
  switch (promotion.discountType) {
    case 'PERCENT':
      return `${trimNumber(promotion.discount)}%`;
    case 'FIXED_PRICE':
      return `Đồng giá ${money(promotion.discount)}`;
    default:
      return money(promotion.discount);
  }
}

function audienceText(promotion: PromotionDto): string {
  if (!promotion.membersOnly) {
    return 'Mọi khách';
  }
  const rank = promotion.minimumRank;
  return !rank || rank === 'NOTHING' ? 'Thành viên' : `Thành viên từ hạng ${rankName(rank)}`;
}

/** Mức giảm, điều kiện của một khuyến mãi hoá đơn. */
export function describePromotion(promotion: PromotionDto): string {
  let text = discountText(promotion);
  if (promotion.discountType === 'PERCENT' && promotion.maxDiscount != null) {
    text += `, tối đa ${money(promotion.maxDiscount)}`;
  }
  if (promotion.minSubtotal > 0) {
    text += `, đơn từ ${money(promotion.minSubtotal)}`;
  }
  if (promotion.membersOnly) {
    text += `, ${audienceText(promotion).toLocaleLowerCase('vi-VN')}`;
  }
  return text;
}

export function customerName(customer: CustomerDto | null): string {
  if (!customer) {
    return 'Chưa chọn khách';
  }
  return customer.defaultCustomer ? 'Khách lẻ' : (customer.name ?? '');
}

/** Dòng phụ trên chip khách hàng (phím web: Alt+L thay F6). */
export function customerDetail(customer: CustomerDto | null): string {
  if (!customer) {
    return 'Nhập số điện thoại (F8) hoặc chọn khách lẻ (Alt+L)';
  }
  if (customer.defaultCustomer) {
    return 'Tài khoản mặc định, không tích điểm';
  }
  const rank = customer.rank ? ` · Hạng ${rankName(customer.rank)}` : '';
  return `${customer.phoneNumber ?? ''}${rank} · ${formatNumber(customer.score)} điểm`;
}

/** Chỉ giữ chữ số của số điện thoại gõ vào. */
export function digits(text: string | null | undefined): string {
  return (text ?? '').replace(/\D/g, '');
}

/** Mã voucher bị từ chối (không dùng được, hoặc đang bị khoá vì nhập sai nhiều lần). */
export function isVoucherError(problem: Problem): boolean {
  return problem.code === 'VOUCHER_NOT_APPLICABLE' || problem.code === 'VOUCHER_ENTRY_LOCKED';
}

/** Lí do máy chủ không nhận mã voucher. */
export function voucherReason(problem: Problem): string {
  return problem.message;
}

/** Lỗi giỏ hàng: thiếu hàng, sai mã; `null` nếu không phải lỗi giỏ hàng. */
export function cartProblem(problem: Problem): Notice | null {
  const productId = problem.raw['productId'];
  if (typeof productId !== 'string') {
    return null;
  }
  if (problem.code === 'PRODUCT_NOT_FOUND') {
    return { tone: 'info', text: `Không tìm thấy sản phẩm có mã ${productId}` };
  }
  if (problem.code === 'INSUFFICIENT_STOCK') {
    const available = problem.raw['available'];
    if (typeof available === 'number' && available <= 0) {
      return { tone: 'info', text: `Sản phẩm ${productId} hiện đã hết` };
    }
    return {
      tone: 'danger',
      text: `Số lượng sản phẩm không đủ! Sản phẩm ${productId} chỉ còn ${typeof available === 'number' ? available : '?'}`,
    };
  }
  return null;
}

/** Câu hỏi khi huỷ đơn. */
export function cancelQuestion(draftId: string | null): string {
  return draftId === null
    ? 'Bạn có muốn hủy hóa đơn hiện tại?'
    : `Bạn có muốn hủy hóa đơn lưu tạm ${draftId}? Đơn lưu tạm sẽ bị xóa.`;
}

/** Tên hình thức thanh toán (dùng chung với màn hình Đơn bán, Đổi trả). */
export { methodName } from '../../../shared/utils/payment-methods';

/** Tên cổng như PaymentProvider.displayName. */
export function providerName(provider: string | null | undefined): string {
  return provider === 'MOMO' ? 'MoMo' : provider === 'PAYOS' ? 'PayOS' : (provider ?? '');
}
