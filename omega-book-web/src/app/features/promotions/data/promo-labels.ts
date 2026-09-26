import type {
  DiscountType,
  PromotionAction,
  PromotionKind,
  PromotionStatus,
  VoucherAction,
  VoucherBatchStatus,
  VoucherCodeSource,
  VoucherCodeStatus,
  VoucherRejectReason,
} from '../../../core/api/model';
import { Choice, labelOf } from '../../../shared/utils/catalog-labels';
import type { Tone } from '../../../shared/utils/tone';

/** Tên hiển thị các enum của khuyến mãi, voucher (displayName của omega-book-common). */
export const PROMOTION_KINDS: Choice<PromotionKind>[] = [
  { label: 'Khuyến mãi sản phẩm', value: 'PRODUCT' },
  { label: 'Khuyến mãi hoá đơn', value: 'ORDER' },
];

export const PROMOTION_STATUSES: Choice<PromotionStatus>[] = [
  { label: 'Nháp', value: 'DRAFT' },
  { label: 'Sắp diễn ra', value: 'SCHEDULED' },
  { label: 'Đang diễn ra', value: 'RUNNING' },
  { label: 'Đã kết thúc', value: 'ENDED' },
  { label: 'Đã dừng', value: 'STOPPED' },
];

export const PROMOTION_ACTIONS: Choice<PromotionAction>[] = [
  { label: 'Tạo', value: 'CREATED' },
  { label: 'Sửa', value: 'UPDATED' },
  { label: 'Kích hoạt', value: 'ACTIVATED' },
  { label: 'Dừng', value: 'STOPPED' },
];

export const DISCOUNT_TYPES: Choice<DiscountType>[] = [
  { label: 'Giảm %', value: 'PERCENT' },
  { label: 'Giảm tiền', value: 'PRICE' },
  { label: 'Đồng giá', value: 'FIXED_PRICE' },
];

export const BATCH_STATUSES: Choice<VoucherBatchStatus>[] = [
  { label: 'Nháp', value: 'DRAFT' },
  { label: 'Đang chạy', value: 'ACTIVE' },
  { label: 'Hết hạn', value: 'ENDED' },
  { label: 'Đã dừng', value: 'STOPPED' },
];

export const CODE_STATUSES: Choice<VoucherCodeStatus>[] = [
  { label: 'Chưa phát hành', value: 'NEW' },
  { label: 'Đã phát hành', value: 'ISSUED' },
  { label: 'Đã dùng', value: 'USED' },
  { label: 'Hết hạn', value: 'EXPIRED' },
  { label: 'Đã huỷ', value: 'CANCELLED' },
];

export const CODE_SOURCES: Choice<VoucherCodeSource>[] = [
  { label: 'Sinh tự động', value: 'GENERATED' },
  { label: 'Nhập từ file', value: 'IMPORTED' },
];

export const VOUCHER_ACTIONS: Choice<VoucherAction>[] = [
  { label: 'Tạo đợt', value: 'BATCH_CREATED' },
  { label: 'Sửa đợt', value: 'BATCH_UPDATED' },
  { label: 'Kích hoạt đợt', value: 'BATCH_ACTIVATED' },
  { label: 'Dừng đợt', value: 'BATCH_STOPPED' },
  { label: 'Sinh mã', value: 'GENERATED' },
  { label: 'Nhập mã', value: 'IMPORTED' },
  { label: 'Phát hành', value: 'ISSUED' },
  { label: 'Dùng mã', value: 'USED' },
  { label: 'Khôi phục mã', value: 'RESTORED' },
  { label: 'Huỷ mã', value: 'CANCELLED' },
  { label: 'Xuất mã', value: 'EXPORTED' },
];

export const REJECT_REASONS: Choice<VoucherRejectReason>[] = [
  { label: 'Sai định dạng mã', value: 'INVALID_FORMAT' },
  { label: 'Không có mã này', value: 'NOT_FOUND' },
  { label: 'Mã chưa phát hành', value: 'NOT_ISSUED' },
  { label: 'Mã đã huỷ', value: 'CANCELLED' },
  { label: 'Mã đã dùng', value: 'USED' },
  { label: 'Mã chưa tới ngày dùng', value: 'NOT_STARTED' },
  { label: 'Mã đã hết hạn', value: 'EXPIRED' },
  { label: 'Đợt phát hành đã dừng', value: 'BATCH_STOPPED' },
  { label: 'Đợt phát hành chưa kích hoạt', value: 'BATCH_NOT_ACTIVE' },
  { label: 'Mã không áp dụng ở cửa hàng này', value: 'OTHER_STORE' },
  { label: 'Mã dành cho khách khác', value: 'CUSTOMER_MISMATCH' },
  { label: 'Mã chỉ dành cho thành viên', value: 'MEMBERS_ONLY' },
  { label: 'Khách chưa đạt hạng thành viên của mã', value: 'RANK' },
  { label: 'Đơn chưa đạt giá trị tối thiểu', value: 'MIN_SUBTOTAL' },
  { label: 'Không có hàng được giảm', value: 'NOTHING_ELIGIBLE' },
];

export const promotionStatusLabel = (s: PromotionStatus | null | undefined) =>
  labelOf(PROMOTION_STATUSES, s);
export const promotionKindLabel = (k: PromotionKind | null | undefined) =>
  labelOf(PROMOTION_KINDS, k);
export const batchStatusLabel = (s: VoucherBatchStatus | null | undefined) =>
  labelOf(BATCH_STATUSES, s);
export const codeStatusLabel = (s: VoucherCodeStatus | null | undefined) =>
  labelOf(CODE_STATUSES, s);

/** Chương trình còn sửa được (nháp, sắp diễn ra, đang diễn ra). */
export function promotionEditable(status: PromotionStatus | null | undefined): boolean {
  return status === 'DRAFT' || status === 'SCHEDULED' || status === 'RUNNING';
}

/** Sửa được mọi thứ (nháp, sắp diễn ra); đang diễn ra chỉ sửa tên, mô tả, ngày kết thúc. */
export function promotionFullyEditable(status: PromotionStatus | null | undefined): boolean {
  return status === 'DRAFT' || status === 'SCHEDULED';
}

/** Đợt còn sửa được (nháp, đang chạy, hết hạn: gia hạn ngày kết thúc). */
export function batchEditable(status: VoucherBatchStatus | null | undefined): boolean {
  return status === 'DRAFT' || status === 'ACTIVE' || status === 'ENDED';
}

export function promotionTone(status: PromotionStatus | null | undefined): Tone {
  switch (status) {
    case 'SCHEDULED':
      return 'info';
    case 'RUNNING':
      return 'success';
    case 'ENDED':
      return 'warn';
    case 'STOPPED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function promotionActionTone(action: PromotionAction | null | undefined): Tone {
  switch (action) {
    case 'UPDATED':
      return 'info';
    case 'ACTIVATED':
      return 'success';
    case 'STOPPED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function batchTone(status: VoucherBatchStatus | null | undefined): Tone {
  switch (status) {
    case 'ACTIVE':
      return 'success';
    case 'ENDED':
      return 'warn';
    case 'STOPPED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function codeTone(status: VoucherCodeStatus | null | undefined): Tone {
  switch (status) {
    case 'ISSUED':
      return 'info';
    case 'USED':
      return 'success';
    case 'EXPIRED':
      return 'warn';
    case 'CANCELLED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function voucherActionTone(action: VoucherAction | null | undefined): Tone {
  switch (action) {
    case 'GENERATED':
    case 'IMPORTED':
      return undefined;
    case 'ISSUED':
    case 'RESTORED':
      return 'info';
    case 'BATCH_ACTIVATED':
    case 'USED':
      return 'success';
    case 'BATCH_STOPPED':
    case 'CANCELLED':
      return 'danger';
    default:
      return 'secondary';
  }
}
