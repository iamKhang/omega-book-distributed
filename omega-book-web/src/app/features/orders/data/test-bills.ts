import type {
  RefundDto,
  ReturnOrderDto,
  ReturnableBillDto,
  ReturnableLineDto,
} from '../../../core/api/model';

/** Hoá đơn mẫu cho test đổi trả. */
export function returnLine(
  productId: string,
  partial: Partial<ReturnableLineDto> = {},
): ReturnableLineDto {
  return {
    productId,
    productName: `Sách ${productId}`,
    defectExchangeOnly: false,
    purchasedQuantity: 2,
    returnedQuantity: 0,
    remainingQuantity: 2,
    unitPrice: 50000,
    unitRefund: 50000,
    ...partial,
  };
}

export function returnableBill(
  lines: ReturnableLineDto[] = [
    returnLine('SP1'),
    returnLine('SP2', { purchasedQuantity: 1, remainingQuantity: 1 }),
  ],
  partial: Partial<ReturnableBillDto> = {},
): ReturnableBillDto {
  return {
    orderId: 'HD001',
    orderAt: '2026-12-22T09:00:00',
    returnDeadline: '2026-12-29',
    returnable: true,
    subTotal: 150000,
    totalDue: 150000,
    customer: {
      customerId: 'KH1',
      name: 'Nguyễn Văn A',
      phoneNumber: '0901234567',
      defaultCustomer: false,
      score: 0,
    },
    lines,
    ...partial,
  };
}

export function returnOrder(partial: Partial<ReturnOrderDto> = {}): ReturnOrderDto {
  return {
    returnOrderId: 'DT001',
    orderId: 'HD001',
    type: 'REFUND',
    status: 'PENDING',
    refundStatus: 'NONE',
    legacy: false,
    returnValue: 50000,
    exchangeValue: 0,
    refund: 50000,
    amountDue: 0,
    pointsChange: 0,
    lines: [
      { productId: 'SP1', productName: 'Sách SP1', quantity: 1, restockQuantity: 1, amount: 50000 },
    ],
    exchangeItems: [],
    ...partial,
  };
}

export function refund(partial: Partial<RefundDto> = {}): RefundDto {
  return {
    returnOrderId: 'DT001',
    orderId: 'HD001',
    amount: 50000,
    overdue: false,
    status: 'PENDING',
    customerName: 'Nguyễn Văn A',
    bankAccount: { bankName: 'VCB', accountNumber: '0123456789', accountHolder: 'NGUYEN VAN A' },
    dueAt: '2026-12-29T09:00:00',
    ...partial,
  };
}
