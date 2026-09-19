import type {
  BillSearchParams,
  RefundStatus,
  ReturnSearchParams,
  ReturnStatus,
  ReturnType,
} from '../../../core/api/model';
import { PriceKey, priceRange } from './order-text';

/** Bộ lọc của Quản lí đơn bán: khách hàng (ô chữ thứ hai), ngày mua, số tiền khách trả. */
export interface BillFilters {
  readonly customer: string | null;
  readonly from: string | null;
  readonly to: string | null;
  readonly price: PriceKey | null;
}

export const NO_BILL_FILTERS: BillFilters = { customer: null, from: null, to: null, price: null };

/** Tham số tìm hoá đơn (BillsView.query): chữ ô tìm là đầu mã hoá đơn. */
export function billParams(
  text: string | null,
  filters: BillFilters,
  page: number,
  size: number,
): BillSearchParams {
  const params: BillSearchParams = { page, size };
  const orderId = clean(text);
  const customer = clean(filters.customer);
  if (orderId) params.orderId = orderId;
  if (customer) params.customer = customer;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  const price = priceRange(filters.price);
  if (price?.min !== null && price?.min !== undefined) params.minTotal = price.min;
  if (price?.max !== null && price?.max !== undefined) params.maxTotal = price.max;
  return params;
}

/** Bộ lọc của Quản lí đơn đổi trả: loại, trạng thái, hoàn tiền, ngày lập. */
export interface ReturnFilters {
  readonly type: ReturnType | null;
  readonly status: ReturnStatus | null;
  readonly refundStatus: RefundStatus | null;
  readonly from: string | null;
  readonly to: string | null;
}

export const NO_RETURN_FILTERS: ReturnFilters = {
  type: null,
  status: null,
  refundStatus: null,
  from: null,
  to: null,
};

/** Tham số tìm đơn đổi trả: chữ ô tìm là mã đơn, mã hoá đơn, SĐT hoặc tên khách. */
export function returnParams(
  text: string | null,
  filters: ReturnFilters,
  page: number,
  size: number,
): ReturnSearchParams {
  const params: ReturnSearchParams = { page, size };
  const q = clean(text);
  if (q) params.q = q;
  if (filters.type) params.type = filters.type;
  if (filters.status) params.status = filters.status;
  if (filters.refundStatus) params.refundStatus = filters.refundStatus;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}

/** Bộ lọc của Hoàn tiền: trạng thái khoản (mặc định chờ hoàn). */
export interface RefundFilters {
  readonly status: RefundStatus;
}

export const DEFAULT_REFUND_FILTERS: RefundFilters = { status: 'PENDING' };

function clean(value: string | null | undefined): string | null {
  const text = (value ?? '').trim();
  return text === '' ? null : text;
}
