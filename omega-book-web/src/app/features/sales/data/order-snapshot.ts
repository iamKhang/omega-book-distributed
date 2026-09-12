import type { CartItem, CustomerDto } from '../../../core/api/model';

/**
 * Đơn đang lập lưu trong sessionStorage của thẻ trình duyệt, để tải lại trang (F5 của trình duyệt,
 * mất mạng rồi mở lại) không mất giỏ hàng. Chỉ lưu thứ trình duyệt đã có (khách, mã sản phẩm, số
 * lượng, mã voucher đang áp dụng, đơn tạm đang mở, mã QR đang chờ); khi mở lại, máy chủ báo giá
 * lại theo giá, khuyến mãi, tồn kho hiện tại. sessionStorage gắn với thẻ: đóng thẻ là hết, thẻ
 * khác không thấy, không lưu mật khẩu hay token.
 */
export interface OrderSnapshot {
  readonly version: 1;
  readonly customer: CustomerDto;
  readonly items: CartItem[];
  readonly selectedPromotionId: string | null;
  readonly voucherCode: string | null;
  readonly draftId: string | null;
  /** Mã QR PayOS/MoMo đang chờ khách trả khi trang bị tải lại. */
  readonly attemptId: string | null;
  readonly savedAt: number;
}

/** Bỏ bản lưu quá cũ (một ca làm việc). */
export const SNAPSHOT_MAX_AGE_MS = 12 * 60 * 60 * 1000;

export function snapshotKey(employeeId: string): string {
  return `omega.sales.order.${employeeId}`;
}

export function saveSnapshot(
  storage: Storage | null,
  employeeId: string | null | undefined,
  snapshot: OrderSnapshot | null,
): void {
  if (!storage || !employeeId) {
    return;
  }
  try {
    if (snapshot === null) {
      storage.removeItem(snapshotKey(employeeId));
    } else {
      storage.setItem(snapshotKey(employeeId), JSON.stringify(snapshot));
    }
  } catch {
    // Trình duyệt chặn bộ nhớ (chế độ riêng tư, đầy): bỏ qua, đơn chỉ không được giữ khi tải lại.
  }
}

export function loadSnapshot(
  storage: Storage | null,
  employeeId: string | null | undefined,
  now = Date.now(),
): OrderSnapshot | null {
  if (!storage || !employeeId) {
    return null;
  }
  try {
    const text = storage.getItem(snapshotKey(employeeId));
    if (!text) {
      return null;
    }
    const value = JSON.parse(text) as Partial<OrderSnapshot>;
    if (
      value.version !== 1 ||
      !value.customer?.customerId ||
      !Array.isArray(value.items) ||
      typeof value.savedAt !== 'number' ||
      now - value.savedAt > SNAPSHOT_MAX_AGE_MS
    ) {
      storage.removeItem(snapshotKey(employeeId));
      return null;
    }
    const items = value.items.filter(
      (item): item is CartItem =>
        typeof item?.productId === 'string' && Number.isInteger(item.quantity) && item.quantity > 0,
    );
    return {
      version: 1,
      customer: value.customer,
      items,
      selectedPromotionId: value.selectedPromotionId ?? null,
      voucherCode: value.voucherCode ?? null,
      draftId: value.draftId ?? null,
      attemptId: value.attemptId ?? null,
      savedAt: value.savedAt,
    };
  } catch {
    return null;
  }
}
