import type { CustomerDto, ReturnOrderDto, ReturnStatus, ReturnType } from '../../core/api/model';
import { formatDate } from '../pipes/format';
import { Choice, labelOf } from './catalog-labels';
import type { Tone } from './tone';

/**
 * Tên, màu của loại và trạng thái đơn đổi trả, câu "ai xử lí" (OrderText của máy quầy). Dùng ở Đơn
 * bán / Đổi trả (W3) và cửa sổ chứng từ của thống kê (W7), nên nằm ở shared.
 */

export const RETURN_TYPES: Choice<ReturnType>[] = [
  { label: 'Trả hàng', value: 'REFUND' },
  { label: 'Đổi hàng', value: 'EXCHANGE' },
];

export const RETURN_STATUSES: Choice<ReturnStatus>[] = [
  { label: 'Đang chờ', value: 'PENDING' },
  { label: 'Đã xác nhận', value: 'APPROVED' },
  { label: 'Đã từ chối', value: 'REJECTED' },
];

export const typeLabel = (type: ReturnType | null | undefined) => labelOf(RETURN_TYPES, type);
export const statusLabel = (status: ReturnStatus | null | undefined) =>
  labelOf(RETURN_STATUSES, status);
/** "Tên - số điện thoại" của khách. */
export function customerText(customer: CustomerDto | null | undefined): string {
  if (!customer) {
    return '';
  }
  return (customer.name ?? '') + (customer.phoneNumber?.trim() ? ` - ${customer.phoneNumber}` : '');
}

export function statusTone(status: ReturnStatus | null | undefined): Tone {
  switch (status) {
    case 'PENDING':
      return 'warn';
    case 'APPROVED':
      return 'success';
    case 'REJECTED':
      return 'danger';
    default:
      return 'secondary';
  }
}

export function typeTone(type: ReturnType | null | undefined): Tone {
  return type === 'EXCHANGE' ? undefined : 'info';
}

/** Ai xử lí đơn, lúc nào. */
export function decidedText(order: ReturnOrderDto): string {
  return order.decidedByName
    ? `${statusLabel(order.status)} bởi ${order.decidedByName} lúc ${formatDate(order.decidedAt, 'datetime')}`
    : 'Chưa xử lí';
}
