import type {
  MovementType,
  PurchaseOrderDto,
  PurchaseOrderStatus,
  StockBucket,
  StocktakeDto,
  StocktakeStatus,
  SupplierPaymentMethod,
  SupplierTransactionType,
  TransferDto,
  TransferStatus,
} from '../../core/api/model';
import { formatNumber } from '../pipes/format';
import { Choice, labelOf } from './catalog-labels';
import type { Tone } from './tone';

/**
 * Tên, màu và các bước trạng thái của chứng từ Nhập hàng và Kho (Tones, StatusTimeline, StockParts
 * của máy quầy JavaFX; tên theo displayName() của enum Java). Dùng chung cho `features/purchasing`
 * và `features/inventory`. Hàm thuần, kiểm thử được.
 */

// ---------------------------------------------------------------- tên enum (displayName)

export const PURCHASE_ORDER_STATUSES: Choice<PurchaseOrderStatus>[] = [
  { label: 'Nháp', value: 'DRAFT' },
  { label: 'Đã đặt', value: 'ORDERED' },
  { label: 'Đang nhận', value: 'RECEIVING' },
  { label: 'Hoàn tất', value: 'COMPLETED' },
  { label: 'Đã đóng', value: 'CLOSED' },
  { label: 'Đã huỷ', value: 'CANCELLED' },
];

export const TRANSFER_STATUSES: Choice<TransferStatus>[] = [
  { label: 'Đang chuyển', value: 'IN_TRANSIT' },
  { label: 'Đã nhận', value: 'RECEIVED' },
  { label: 'Đã huỷ', value: 'CANCELLED' },
];

export const STOCKTAKE_STATUSES: Choice<StocktakeStatus>[] = [
  { label: 'Đang kiểm', value: 'OPEN' },
  { label: 'Đã cân bằng', value: 'BALANCED' },
  { label: 'Đã huỷ', value: 'CANCELLED' },
];

export const MOVEMENT_TYPES: Choice<MovementType>[] = [
  { label: 'Tồn đầu kỳ', value: 'OPENING' },
  { label: 'Bán hàng', value: 'SALE' },
  { label: 'Khách trả hàng', value: 'CUSTOMER_RETURN' },
  { label: 'Xuất hàng đổi', value: 'EXCHANGE_OUT' },
  { label: 'Nhập hàng', value: 'PURCHASE_RECEIPT' },
  { label: 'Trả hàng nhà cung cấp', value: 'SUPPLIER_RETURN' },
  { label: 'Chuyển kho đi', value: 'TRANSFER_OUT' },
  { label: 'Nhận chuyển kho', value: 'TRANSFER_IN' },
  { label: 'Huỷ chuyển kho', value: 'TRANSFER_CANCEL' },
  { label: 'Điều chỉnh kiểm kê', value: 'STOCKTAKE' },
  { label: 'Xuất huỷ', value: 'WRITE_OFF' },
];

export const STOCK_BUCKETS: Choice<StockBucket>[] = [
  { label: 'Hàng bán được', value: 'SELLABLE' },
  { label: 'Hàng lỗi', value: 'DAMAGED' },
];

export const SUPPLIER_PAYMENT_METHODS: Choice<SupplierPaymentMethod>[] = [
  { label: 'Chuyển khoản', value: 'BANK_TRANSFER' },
  { label: 'Tiền mặt', value: 'CASH' },
];

export const SUPPLIER_TRANSACTION_TYPES: Choice<SupplierTransactionType>[] = [
  { label: 'Nhập hàng', value: 'PURCHASE' },
  { label: 'Trả hàng', value: 'RETURN' },
  { label: 'Thanh toán', value: 'PAYMENT' },
];

export const orderStatusLabel = (s: PurchaseOrderStatus | null | undefined) =>
  labelOf(PURCHASE_ORDER_STATUSES, s);
export const transferStatusLabel = (s: TransferStatus | null | undefined) =>
  labelOf(TRANSFER_STATUSES, s);
export const stocktakeStatusLabel = (s: StocktakeStatus | null | undefined) =>
  labelOf(STOCKTAKE_STATUSES, s);
export const movementLabel = (t: MovementType | null | undefined) => labelOf(MOVEMENT_TYPES, t);
export const bucketLabel = (b: StockBucket | null | undefined) => labelOf(STOCK_BUCKETS, b);
export const paymentMethodLabel = (m: SupplierPaymentMethod | null | undefined) =>
  labelOf(SUPPLIER_PAYMENT_METHODS, m);
export const transactionTypeLabel = (t: SupplierTransactionType | null | undefined) =>
  labelOf(SUPPLIER_TRANSACTION_TYPES, t);

// ---------------------------------------------------------------- màu (Tones)

export function orderTone(status: PurchaseOrderStatus | null | undefined): Tone {
  switch (status) {
    case 'ORDERED':
      return 'info';
    case 'RECEIVING':
      return 'warn';
    case 'COMPLETED':
      return 'success';
    case 'CLOSED':
      return undefined;
    case 'CANCELLED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function transferTone(status: TransferStatus | null | undefined): Tone {
  switch (status) {
    case 'IN_TRANSIT':
      return 'warn';
    case 'RECEIVED':
      return 'success';
    case 'CANCELLED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function stocktakeTone(status: StocktakeStatus | null | undefined): Tone {
  switch (status) {
    case 'OPEN':
      return 'warn';
    case 'BALANCED':
      return 'success';
    case 'CANCELLED':
      return 'danger';
    default:
      return 'secondary';
  }
}

/** Nghiệp vụ thẻ kho: nhập (xanh), xuất (đỏ), điều chỉnh (thông tin). */
export function movementTone(type: MovementType | null | undefined): Tone {
  switch (type) {
    case 'PURCHASE_RECEIPT':
    case 'CUSTOMER_RETURN':
    case 'TRANSFER_IN':
    case 'TRANSFER_CANCEL':
      return 'success';
    case 'SALE':
    case 'EXCHANGE_OUT':
    case 'SUPPLIER_RETURN':
    case 'TRANSFER_OUT':
    case 'WRITE_OFF':
      return 'danger';
    case 'STOCKTAKE':
      return 'info';
    default:
      return 'secondary';
  }
}

export function transactionTone(type: SupplierTransactionType | null | undefined): Tone {
  switch (type) {
    case 'PURCHASE':
      return 'warn';
    case 'RETURN':
      return 'info';
    case 'PAYMENT':
      return 'success';
    default:
      return 'secondary';
  }
}

// ---------------------------------------------------------------- số

/** `+3`, `−2`, `0` (StockParts.signed). */
export function signed(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '';
  }
  return value > 0 ? '+' + formatNumber(value) : value < 0 ? '−' + formatNumber(-value) : '0';
}

/** Lớp màu của số có dấu: nhập xanh, xuất đỏ. */
export function signedClass(value: number | null | undefined): string {
  return !value ? '' : value > 0 ? 'ob-qty-in' : 'ob-qty-out';
}

/** Số nguyên, trống khi 0 (hàng lỗi, đang về...). */
export function blankZero(value: number | null | undefined): string {
  return !value ? '' : formatNumber(value);
}

/** Chữ hoặc "—" khi trống. */
export function orDash(value: string | null | undefined): string {
  return value === null || value === undefined || value.trim() === '' ? '—' : value;
}

// ---------------------------------------------------------------- dòng trạng thái (StatusTimeline)

export type StepState = 'done' | 'active' | 'pending' | 'stopped' | 'closed';

export interface TimelineStep {
  readonly label: string;
  /** Thời điểm (giờ máy chủ), `null` nếu chưa có. */
  readonly at: string | null;
  readonly state: StepState;
}

const step = (label: string, at: string | null | undefined, state: StepState): TimelineStep => ({
  label,
  at: at ?? null,
  state,
});

/** Nháp → Đã đặt → Nhận một phần → Hoàn tất; hoặc dừng ở Đã huỷ / Đã đóng. */
export function purchaseOrderSteps(order: PurchaseOrderDto): TimelineStep[] {
  switch (order.status) {
    case 'ORDERED':
      return [
        step('Nháp', order.createdAt, 'done'),
        step('Đã đặt', order.orderedAt, 'active'),
        step('Nhận một phần', null, 'pending'),
        step('Hoàn tất', null, 'pending'),
      ];
    case 'RECEIVING':
      return [
        step('Nháp', order.createdAt, 'done'),
        step('Đã đặt', order.orderedAt, 'done'),
        step('Nhận một phần', order.lastReceivedAt, 'active'),
        step('Hoàn tất', null, 'pending'),
      ];
    case 'COMPLETED':
      return [
        step('Nháp', order.createdAt, 'done'),
        step('Đã đặt', order.orderedAt, 'done'),
        step('Nhận hàng', order.lastReceivedAt, 'done'),
        step('Hoàn tất', order.closedAt ?? order.lastReceivedAt, 'done'),
      ];
    case 'CANCELLED':
      return [
        step('Nháp', order.createdAt, 'done'),
        ...(order.orderedAt ? [step('Đã đặt', order.orderedAt, 'done')] : []),
        step('Đã huỷ', order.closedAt, 'stopped'),
      ];
    case 'CLOSED':
      return [
        step('Nháp', order.createdAt, 'done'),
        step('Đã đặt', order.orderedAt, 'done'),
        step('Nhận một phần', order.lastReceivedAt, 'done'),
        step('Đã đóng', order.closedAt, 'closed'),
      ];
    default:
      return [
        step('Nháp', order.createdAt, 'active'),
        step('Đã đặt', null, 'pending'),
        step('Nhận một phần', null, 'pending'),
        step('Hoàn tất', null, 'pending'),
      ];
  }
}

/** Xuất kho → Đang chuyển → Đã nhận; hoặc Đã huỷ (hàng về lại cửa hàng chuyển). */
export function transferSteps(transfer: TransferDto): TimelineStep[] {
  const first = step('Xuất kho', transfer.createdAt, 'done');
  switch (transfer.status) {
    case 'RECEIVED':
      return [first, step('Đang chuyển', null, 'done'), step('Đã nhận', transfer.closedAt, 'done')];
    case 'CANCELLED':
      return [first, step('Đã huỷ', transfer.closedAt, 'stopped')];
    default:
      return [first, step('Đang chuyển', null, 'active'), step('Đã nhận', null, 'pending')];
  }
}

/** Mở phiếu → Đang đếm → Đã cân bằng; hoặc Đã huỷ. */
export function stocktakeSteps(stocktake: StocktakeDto): TimelineStep[] {
  const first = step('Mở phiếu', stocktake.createdAt, 'done');
  switch (stocktake.status) {
    case 'BALANCED':
      return [
        first,
        step('Đếm xong', null, 'done'),
        step('Đã cân bằng', stocktake.closedAt, 'done'),
      ];
    case 'CANCELLED':
      return [first, step('Đã huỷ', stocktake.closedAt, 'stopped')];
    default:
      return [first, step('Đang đếm', null, 'active'), step('Cân bằng kho', null, 'pending')];
  }
}
