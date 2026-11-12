import type {
  CashSessionDto,
  CashSessionSummaryDto,
  DayClosePreviewDto,
  PaymentTransactionDto,
} from '../../../core/api/model';
import {
  atmDifference,
  atmError,
  attention,
  canClose,
  canExplain,
  canRefund,
  canReview,
  countsText,
  dayCloseError,
  eventKindLabel,
  eventOutcomeLabel,
  handling,
  handlingTone,
  issueText,
  needsAttention,
  openingText,
  previewMessage,
  previewTone,
  reviewHint,
} from './cash-rules';

const summary = (extra: Partial<CashSessionSummaryDto>): CashSessionSummaryDto =>
  ({
    status: 'CLOSED',
    variance: -20_000,
    explained: false,
    needsReview: true,
    reviewed: false,
    ...extra,
  }) as CashSessionSummaryDto;

const session = (extra: Partial<CashSessionDto>): CashSessionDto =>
  ({
    sessionId: 'CA0001',
    status: 'CLOSED',
    variance: -20_000,
    openedById: 'NV1',
    closedById: 'NV1',
    needsReview: true,
    openingCounted: 1_000_000,
    ...extra,
  }) as CashSessionDto;

describe('Ca thu ngân (CashRules)', () => {
  it('cột xử lí chênh lệch như máy quầy', () => {
    expect(handling(summary({ status: 'OPEN' }))).toBe('');
    expect(handling(summary({ variance: 0.2 }))).toBe('');
    expect(handling(summary({}))).toBe('Chưa giải trình');
    expect(handling(summary({ explained: true }))).toBe('Chờ quản lý xác nhận');
    expect(handling(summary({ explained: true, reviewed: true }))).toBe('Quản lý đã xác nhận');
    expect(handling(summary({ explained: true, needsReview: false }))).toBe('Đã giải trình');
    expect(handlingTone('Chưa giải trình')).toBe('danger');
    expect(attention(summary({ explained: true }))).toBe(true);
    expect(attention(summary({ explained: true, reviewed: true }))).toBe(false);
  });

  it('ghi lí do: người trong ca hoặc quản lý; xác nhận: quản lý khác người mở ca', () => {
    const closed = session({});
    expect(canExplain(closed, false, 'NV1')).toBe(true);
    expect(canExplain(closed, false, 'NV9')).toBe(false);
    expect(canExplain(closed, true, 'NV9')).toBe(true);
    expect(canExplain(session({ variance: 0 }), true, 'NV9')).toBe(false);
    expect(reviewHint(closed, true, 'NV9')).toBe(
      'Cần ghi lí do chênh lệch trước khi quản lý xác nhận',
    );
    const explained = session({ explanation: 'Thối nhầm' });
    expect(canReview(explained, true, 'NV9')).toBe(true);
    expect(canReview(explained, true, 'NV1')).toBe(false);
    expect(reviewHint(explained, true, 'NV1')).toBe(
      'Người mở ca không tự xác nhận chênh lệch của mình',
    );
    expect(reviewHint(explained, false, 'NV9')).toContain('Cần quyền');
    expect(reviewHint(session({ explanation: 'x', reviewedByName: 'A' }), true, 'NV9')).toBe(
      'Ca không chờ quản lý xác nhận',
    );
  });

  it('kết ca: người mở ca hoặc quản lý (kết ca hộ), chỉ khi ca đang mở', () => {
    const open = session({ status: 'OPEN' });
    expect(canClose(open, false, 'NV1')).toBe(true);
    expect(canClose(open, false, 'NV2')).toBe(false);
    expect(canClose(open, true, 'NV2')).toBe(true);
    expect(canClose(session({}), true, 'NV2')).toBe(false);
  });

  it('chữ số tờ, tiền đầu ca', () => {
    expect(
      countsText([
        { denomination: 500_000, quantity: 2 },
        { denomination: 1_000, quantity: 0 },
      ]),
    ).toBe('500.000×2');
    expect(openingText(session({ openingExpected: 1_200_000 }))).toContain('ca trước để lại');
    expect(openingText(session({ openingExpected: 1_000_000 }))).not.toContain('ca trước');
  });
});

describe('Kết toán ngày', () => {
  const preview = (extra: Partial<DayClosePreviewDto>): DayClosePreviewDto =>
    ({
      storeId: 'ST001',
      businessDate: '2026-12-22',
      blockers: [],
      totals: { cashSales: 0, cashExchange: 0, atmSales: 100_000, atmExchange: 0 },
      ...extra,
    }) as DayClosePreviewDto;

  it('thông báo, màu và lỗi chốt', () => {
    expect(previewMessage(preview({}))).toBe('Ngày này đã đủ điều kiện kết toán');
    expect(previewTone(preview({}))).toBe('success');
    const blocked = preview({ blockers: ['Quầy 1 (ca CA1) chưa kết ca'] });
    expect(previewMessage(blocked)).toBe('Chưa chốt được:\n- Quầy 1 (ca CA1) chưa kết ca');
    expect(previewTone(blocked)).toBe('danger');
    expect(dayCloseError(blocked, 'ST001', '2026-12-22')).toBe(
      'Chưa chốt được ngày này:\n- Quầy 1 (ca CA1) chưa kết ca',
    );
    expect(dayCloseError(preview({}), 'ST001', '2026-12-21')).toBe(
      'Vui lòng chờ tải xong số liệu ngày',
    );
    expect(dayCloseError(preview({ dayCloseId: 'KT1' }), 'ST001', '2026-12-22')).toBe(
      'Ngày này đã kết toán: phiếu KT1',
    );
    expect(dayCloseError(preview({}), 'ST001', '2026-12-22')).toBeNull();
  });

  it('tiền ATM theo phiếu chốt POS', () => {
    expect(atmError(null)).toBe('Vui lòng nhập tổng tiền theo phiếu chốt máy POS');
    expect(atmError(0)).toBeNull();
    expect(atmDifference(100_000, preview({}))).toContain('so với hệ thống');
    expect(atmDifference(null, preview({}))).toBe('');
  });
});

describe('Đối soát thanh toán', () => {
  const tx = (extra: Partial<PaymentTransactionDto>): PaymentTransactionDto =>
    ({
      attemptId: 'TT1',
      provider: 'MOMO',
      status: 'PAID',
      paidAmount: 100_000,
      refundedAmount: 0,
      ...extra,
    }) as PaymentTransactionDto;

  it('vấn đề cần xử lí, hoàn qua MoMo', () => {
    expect(needsAttention(tx({ issue: 'LATE_PAYMENT' }))).toBe(true);
    expect(needsAttention(tx({ issue: 'LATE_PAYMENT', resolvedAt: '2026-12-22T10:00:00' }))).toBe(
      false,
    );
    expect(issueText(tx({ issue: 'MANUAL_CONFIRMED', resolvedAt: 'x' }))).toContain('(đã xử lí)');
    expect(canRefund(tx({}))).toBe(true);
    expect(canRefund(tx({ orderId: 'HD1' }))).toBe(false);
    expect(canRefund(tx({ provider: 'PAYOS' }))).toBe(false);
    expect(canRefund(tx({ refundedAmount: 100_000 }))).toBe(false);
  });
});

describe('nhật kí cổng thanh toán', () => {
  it('đổi mã việc, kết quả của máy chủ thành chữ, không hiện mã thô', () => {
    expect(eventKindLabel('WEBHOOK')).toBe('Cổng báo kết quả');
    expect(eventKindLabel('MANUAL_CONFIRM')).toBe('Xác nhận tay');
    expect(eventOutcomeLabel('INVALID_SIGNATURE')).toBe('Sai chữ ký');
    expect(eventOutcomeLabel('ORDER_NOT_CREATED')).toBe('Đã nhận tiền nhưng chưa tạo được hoá đơn');
    expect(eventOutcomeLabel(null)).toBe('');
  });
});
