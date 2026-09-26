import type {
  CustomerRank,
  DiscountType,
  PromotionDetailDto,
  PromotionKind,
  PromotionStatus,
  PromotionSummaryDto,
  PromotionWarningDto,
} from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { CUSTOMER_RANKS, labelOf } from '../../../shared/utils/catalog-labels';

/**
 * Chữ hiển thị của chương trình khuyến mãi (PromotionText của máy quầy): mức giảm, điều kiện, thời
 * gian, nơi áp dụng, câu xem trước khi soạn chương trình.
 */

/** Những gì đang soạn (hoặc của một chương trình đã lưu) để viết câu xem trước. */
export interface PromotionDraft {
  readonly kind: PromotionKind;
  readonly type: DiscountType;
  readonly discount: number | null;
  readonly maxDiscount: number | null;
  readonly minSubtotal: number;
  readonly membersOnly: boolean;
  readonly minimumRank: CustomerRank | null;
  readonly excludeDiscountedItems: boolean;
  readonly allowReturns: boolean;
  /** `yyyy-MM-dd`. */
  readonly start: string | null;
  readonly end: string | null;
  readonly allStores: boolean;
  readonly storeNames: readonly string[];
  readonly products: number;
}

export function draftOf(detail: PromotionDetailDto): PromotionDraft {
  const p = detail.promotion!;
  return {
    kind: p.kind ?? 'PRODUCT',
    type: p.discountType ?? 'PERCENT',
    discount: p.discount,
    maxDiscount: p.maxDiscount ?? null,
    minSubtotal: p.minSubtotal,
    membersOnly: p.membersOnly,
    minimumRank: p.minimumRank ?? null,
    excludeDiscountedItems: p.excludeDiscountedItems,
    allowReturns: p.allowReturns,
    start: p.startedDate ?? null,
    end: p.endedDate ?? null,
    allStores: detail.allStores,
    storeNames: (detail.stores ?? []).map((s) => s.name ?? s.storeId ?? ''),
    products: (detail.products ?? []).length,
  };
}

/** Số tối đa 2 chữ số thập phân kiểu Việt Nam (`12,5`). */
export function number(value: number): string {
  return formatNumber(value);
}

export function discountText(type: DiscountType | null | undefined, value: number): string {
  switch (type) {
    case 'PRICE':
      return formatMoney(value);
    case 'FIXED_PRICE':
      return 'Đồng giá ' + formatMoney(value);
    default:
      return number(value) + '%';
  }
}

export function audience(membersOnly: boolean, rank: CustomerRank | null | undefined): string {
  if (!membersOnly) {
    return 'Mọi khách';
  }
  return !rank || rank === 'NOTHING'
    ? 'Thành viên'
    : 'Thành viên từ hạng ' + labelOf(CUSTOMER_RANKS, rank);
}

export function conditions(item: PromotionSummaryDto): string {
  const p = item.promotion!;
  if (p.kind === 'PRODUCT') {
    return formatNumber(item.productCount) + ' sản phẩm';
  }
  const parts = [p.minSubtotal > 0 ? 'Đơn từ ' + formatMoney(p.minSubtotal) : 'Mọi đơn'];
  if (p.maxDiscount !== null && p.maxDiscount !== undefined) {
    parts.push('tối đa ' + formatMoney(p.maxDiscount));
  }
  if (p.membersOnly) {
    parts.push(audience(true, p.minimumRank).toLocaleLowerCase('vi'));
  }
  return parts.join(' · ');
}

export function period(start: string | null | undefined, end: string | null | undefined): string {
  return formatDate(start) + ' – ' + formatDate(end);
}

export function where(allStores: boolean, storeNames: readonly string[]): string {
  return allStores ? 'Toàn chuỗi' : storeNames.join(', ');
}

/** Số ngày từ `from` tới `to` (`yyyy-MM-dd`), âm nếu `to` trước `from`. */
export function daysBetween(from: string, to: string): number {
  const day = (iso: string) => {
    const [y, m, d] = iso.slice(0, 10).split('-').map(Number);
    return Date.UTC(y, m - 1, d) / 86_400_000;
  };
  return Math.round(day(to) - day(from));
}

/** Ngày hôm nay `yyyy-MM-dd` theo giờ máy. */
export function todayIso(now: Date = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/** `yyyy-MM-dd` cộng thêm số ngày. */
export function plusDays(iso: string, days: number): string {
  const [y, m, d] = iso.split('-').map(Number);
  const date = new Date(Date.UTC(y, m - 1, d + days));
  return date.toISOString().slice(0, 10);
}

/** "Bắt đầu sau 3 ngày", "Còn 5 ngày, tính cả hôm nay", "Đã dừng"... */
export function timing(
  status: PromotionStatus | null | undefined,
  start: string | null | undefined,
  end: string | null | undefined,
  today: string,
): string {
  if (status === 'STOPPED' || !start || !end) {
    return status === 'STOPPED' ? 'Đã dừng' : '';
  }
  if (today < start) {
    const days = daysBetween(today, start);
    return days === 1 ? 'Bắt đầu ngày mai' : `Bắt đầu sau ${days} ngày`;
  }
  if (today > end) {
    return `Đã kết thúc ${daysBetween(end, today)} ngày trước`;
  }
  const left = daysBetween(today, end);
  return left === 0 ? 'Kết thúc hôm nay' : `Còn ${left + 1} ngày, tính cả hôm nay`;
}

/** Hậu tố nơi áp dụng của câu xem trước. */
export function storesSuffix(allStores: boolean, names: readonly string[]): string {
  if (allStores) {
    return ' trên toàn chuỗi';
  }
  if (names.length === 0) {
    return ' (chưa chọn cửa hàng)';
  }
  return names.length === 1 ? ' tại ' + names[0] : ` tại ${names.length} cửa hàng`;
}

export function headline(d: PromotionDraft): string {
  if (d.discount === null || d.discount <= 0) {
    return 'Nhập mức giảm để xem trước chương trình';
  }
  let text: string;
  if (d.kind === 'PRODUCT') {
    switch (d.type) {
      case 'PRICE':
        text = 'Giảm ' + formatMoney(d.discount) + ' mỗi sản phẩm';
        break;
      case 'FIXED_PRICE':
        text = 'Đồng giá ' + formatMoney(d.discount);
        break;
      default:
        text = 'Giảm ' + number(d.discount) + '% giá bán';
    }
    text +=
      ' cho ' +
      (d.products === 0 ? 'các sản phẩm được chọn' : formatNumber(d.products) + ' sản phẩm');
  } else {
    if (d.type === 'PERCENT') {
      text = 'Giảm ' + number(d.discount) + '%';
      if (d.maxDiscount !== null) {
        text += ' tối đa ' + formatMoney(d.maxDiscount);
      }
    } else {
      text = 'Giảm ' + formatMoney(d.discount);
    }
    text += d.minSubtotal > 0 ? ' cho đơn từ ' + formatMoney(d.minSubtotal) : ' cho mọi đơn hàng';
  }
  return text + storesSuffix(d.allStores, d.storeNames);
}

export function details(d: PromotionDraft): string[] {
  const lines: string[] = [];
  if (d.start && d.end && d.end >= d.start) {
    const days = daysBetween(d.start, d.end) + 1;
    lines.push(`Từ ${formatDate(d.start)} đến hết ${formatDate(d.end)} (${days} ngày)`);
  } else {
    lines.push('Chọn ngày bắt đầu và ngày kết thúc');
  }
  if (d.kind === 'PRODUCT') {
    if (d.type === 'FIXED_PRICE') {
      lines.push('Sản phẩm có giá bán thấp hơn mức đồng giá giữ giá cũ');
    }
    lines.push(
      d.allowReturns
        ? 'Hàng mua theo chương trình được đổi trả như thường'
        : 'Hàng mua theo chương trình không đổi trả, chỉ đổi hàng lỗi 1-1',
    );
  } else {
    lines.push(
      d.membersOnly
        ? 'Dành cho ' + audience(true, d.minimumRank).toLocaleLowerCase('vi')
        : 'Mọi khách, kể cả khách lẻ',
    );
    lines.push(
      d.excludeDiscountedItems
        ? 'Hàng đang giảm giá không tính vào đơn tối thiểu và không được giảm thêm'
        : 'Hàng đang giảm giá vẫn được tính vào đơn và được giảm thêm',
    );
  }
  return lines;
}

/** "Dưới giá vốn · SP1 Sách A: ..." (PromotionsView.warningText). */
export function warningText(warning: PromotionWarningDto): string {
  const kind = warning.type === 'OVERLAP' ? 'Trùng chương trình' : 'Dưới giá vốn';
  const product = warning.productId
    ? ` · ${warning.productId} ${warning.productName ?? ''}`.trimEnd()
    : '';
  return `${kind}${product}: ${warning.message ?? ''}`;
}

/** Câu hỏi kích hoạt kèm tối đa 8 cảnh báo (PromotionsView.activate). */
export function activateMessage(detail: PromotionDetailDto): string {
  const p = detail.promotion!;
  let message = `Kích hoạt chương trình "${p.name}"? Chương trình áp dụng từ ${period(p.startedDate, p.endedDate)}.`;
  const warnings = detail.warnings ?? [];
  if (warnings.length > 0) {
    message += '\n\nLưu ý:';
    for (const warning of warnings.slice(0, 8)) {
      message += '\n- ' + warningText(warning);
    }
    if (warnings.length > 8) {
      message += `\n... và ${warnings.length - 8} cảnh báo khác`;
    }
  }
  return message;
}
