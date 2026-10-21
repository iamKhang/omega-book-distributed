import { billParams, returnParams } from './order-queries';
import {
  approvalEffects,
  billTotals,
  canComplete,
  canRetryGateway,
  createdMessage,
  customerText,
  dueText,
  gatewayNote,
  headline,
  moneySummary,
  orderHeadline,
  points,
  referenceProblem,
  refundDetail,
  refundSummary,
  returnSteps,
  statusLabel,
  typeLabel,
} from './order-text';
import { refund, returnOrder } from './test-bills';

/** Bỏ khoảng trắng không ngắt của Intl để so chuỗi. */
const plain = <T>(value: T): T => JSON.parse(JSON.stringify(value).replace(/\u00a0/g, ' ')) as T;

describe('order-text', () => {
  it('nhãn như máy quầy', () => {
    expect(typeLabel('REFUND')).toBe('Trả hàng');
    expect(typeLabel('EXCHANGE')).toBe('Đổi hàng');
    expect(statusLabel('PENDING')).toBe('Đang chờ');
    expect(statusLabel('APPROVED')).toBe('Đã xác nhận');
    expect(statusLabel('REJECTED')).toBe('Đã từ chối');
    expect(points(12)).toBe('+12');
    expect(points(-3)).toBe('−3');
    expect(customerText({ name: 'A', phoneNumber: '090', defaultCustomer: false, score: 0 })).toBe(
      'A - 090',
    );
  });

  it('số tiền nổi bật: hoàn, trả thêm, không phát sinh', () => {
    expect(headline(50000, 0)).toMatchObject({ label: 'Hoàn cho khách', tone: 'success' });
    expect(headline(0, 30000)).toMatchObject({ label: 'Khách trả thêm', amount: 30000 });
    expect(headline(0, 0).label).toBe('Không phát sinh tiền');
    const paid = returnOrder({ refund: 0, amountDue: 30000, amountDuePaymentMethod: 'CASH' });
    expect(orderHeadline(paid).caption).toBe('Đã thu: Tiền mặt');
    expect(orderHeadline(returnOrder({ legacy: true })).caption).toBe('Đơn hệ thống cũ');
  });

  it('việc xảy ra khi xác nhận và câu báo khi lập đơn', () => {
    const exchange = returnOrder({
      type: 'EXCHANGE',
      refund: 0,
      amountDue: 35000,
      exchangeValue: 85000,
      exchangeItems: [
        {
          productId: 'SP9',
          productName: 'X',
          quantity: 1,
          unitPrice: 85000,
          unitDiscount: 0,
          lineTotal: 85000,
        },
      ],
    });
    expect(plain(approvalEffects(exchange, 'CASH'))).toEqual([
      'Nhập lại kho 1 sản phẩm còn nguyên vẹn',
      'Xuất kho 1 sản phẩm giao cho khách',
      'Thu thêm 35.000 ₫ (Tiền mặt)',
    ]);
    expect(plain(approvalEffects(returnOrder(), null)[1])).toBe(
      'Chuyển 50.000 ₫ cho kế toán hoàn tiền (không chi tiền mặt tại quầy)',
    );
    expect(createdMessage(returnOrder())[0]).toBe('Đã tạo đơn DT001, đang chờ xác nhận.');
    expect(plain(createdMessage(exchange))).toContain(
      'Khách cần trả thêm 35.000 ₫ khi xác nhận đơn.',
    );
    expect(plain(moneySummary(exchange))).toBe(
      'Trả 50.000 ₫ / Đổi 85.000 ₫ → khách trả thêm 35.000 ₫',
    );
    expect(refundDetail(returnOrder())).toBe('Mở khi đơn được xác nhận');
    expect(refundDetail(returnOrder({ refund: 0 }))).toBe('Không');
  });

  it('tổng tiền hoá đơn', () => {
    const rows = billTotals({
      subTotal: 100000,
      orderDiscount: 10000,
      voucherDiscount: 5000,
      voucherCode: 'VC1',
      totalDue: 85000,
    } as never);
    expect(plain(rows)).toEqual([
      ['Tạm tính', '100.000 ₫'],
      ['Khuyến mãi hoá đơn', '−10.000 ₫'],
      ['Voucher VC1', '−5.000 ₫'],
      ['Khách trả', '85.000 ₫'],
    ]);
  });

  it('hoàn tiền: tóm tắt, hạn, lệnh MoMo, mã giao dịch', () => {
    expect(refundSummary('PENDING', 3, 1)).toBe('3 khoản chờ hoàn, 1 khoản quá hạn trong trang');
    expect(refundSummary('REFUNDED', 2, 0)).toBe('2 khoản đã hoàn');
    expect(dueText(refund({ overdue: true }))).toContain('· Quá hạn');
    expect(canComplete(refund())).toBe(true);
    expect(canComplete(refund({ gatewayStatus: 'PENDING' }))).toBe(false);
    expect(canComplete(refund({ status: 'REFUNDED' }))).toBe(false);
    expect(canRetryGateway(refund({ gatewayStatus: 'FAILED' }))).toBe(true);
    expect(canRetryGateway(refund())).toBe(false);
    expect(gatewayNote(refund())).toBeNull();
    expect(gatewayNote(refund({ gatewayStatus: 'FAILED', gatewayMessage: 'x' }))?.tone).toBe(
      'danger',
    );
    expect(referenceProblem(' ')).toBe('Vui lòng nhập mã giao dịch chuyển khoản');
    expect(referenceProblem('x'.repeat(101))).toBe('Mã giao dịch tối đa 100 kí tự');
    expect(referenceProblem('FT123')).toBeNull();
  });

  it('tham số tìm hoá đơn và đơn đổi trả', () => {
    expect(
      billParams(
        ' HD01 ',
        { customer: ' 090 ', from: '2026-12-01', to: null, price: 'FROM_100K' },
        0,
        50,
      ),
    ).toMatchObject({ page: 0, size: 50, orderId: 'HD01', customer: '090', from: '2026-12-01' });
    expect(billParams(null, { customer: null, from: null, to: null, price: null }, 1, 20)).toEqual({
      page: 1,
      size: 20,
    });
    expect(
      returnParams(
        'Khang',
        { type: 'EXCHANGE', status: 'PENDING', refundStatus: null, from: null, to: '2026-12-22' },
        0,
        50,
      ),
    ).toEqual({
      page: 0,
      size: 50,
      q: 'Khang',
      type: 'EXCHANGE',
      status: 'PENDING',
      to: '2026-12-22',
    });
  });

  it('dòng trạng thái đơn đổi trả', () => {
    const states = (order: ReturnType<typeof returnOrder>) =>
      returnSteps(order).map((step) => `${step.label}:${step.state}`);
    expect(states(returnOrder({ createdAt: '2026-12-20T09:00:00' }))).toEqual([
      'Lập đơn:done',
      'Xác nhận:active',
      'Hoàn tiền:pending',
    ]);
    expect(
      states(returnOrder({ status: 'APPROVED', refundStatus: 'PENDING', decidedAt: 'x' })),
    ).toEqual(['Lập đơn:done', 'Xác nhận:done', 'Hoàn tiền:active']);
    expect(states(returnOrder({ status: 'APPROVED', refundStatus: 'REFUNDED' }))).toEqual([
      'Lập đơn:done',
      'Xác nhận:done',
      'Hoàn tiền:done',
    ]);
    expect(states(returnOrder({ status: 'REJECTED' }))).toEqual([
      'Lập đơn:done',
      'Từ chối:stopped',
    ]);
    expect(states(returnOrder({ refund: 0, amountDue: 20000, type: 'EXCHANGE' }))).toEqual([
      'Lập đơn:done',
      'Xác nhận:active',
    ]);
  });
});
