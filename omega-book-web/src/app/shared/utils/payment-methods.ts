import type { PaymentMethod } from '../../core/api/model';

/** Tên hình thức thanh toán như PaymentMethod.displayName của máy quầy. */
const METHODS: Record<PaymentMethod, string> = {
  CASH: 'Tiền mặt',
  ATM: 'ATM',
  PAYOS: 'Chuyển khoản (PayOS)',
  MOMO: 'Ví MoMo',
};

export function methodName(method: string | null | undefined): string {
  return method ? (METHODS[method as PaymentMethod] ?? method) : '';
}
