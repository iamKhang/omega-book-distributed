import type { DraftSummaryDto, QuoteLine, QuoteResponse } from '../../../core/api/model';
import type { Problem } from '../../../core/errors/problem';
import { MAX_TABS, splitDrafts } from '../components/draft-tabs';
import { SNAPSHOT_MAX_AGE_MS, loadSnapshot, saveSnapshot, snapshotKey } from './order-snapshot';
import { cancelQuestion, cartProblem, notices, promotionNote, stockWarning } from './sales-text';

const nb = (text: string) => text.replace(/\u00a0/g, ' ');

function problem(code: string, raw: Record<string, unknown>): Problem {
  return { status: 409, code, title: '', message: 'lỗi', fieldErrors: {}, raw } as Problem;
}

describe('sales-text (chép SalesText của máy quầy)', () => {
  it('nhắc tồn kho theo số lượng trong giỏ', () => {
    const line = (inventory: number, quantity: number) =>
      ({ inventory, quantity }) as unknown as QuoteLine;
    expect(stockWarning(line(10, 2))).toBeNull();
    expect(stockWarning(line(4, 2))).toBe('Còn 2 sau đơn này');
    expect(stockWarning(line(2, 2))).toBe('Hết hàng sau đơn này');
    expect(stockWarning(line(1, 2))).toBe('Chỉ còn 1 trong kho');
  });

  it('hàng khuyến mãi không đổi trả được ghi rõ', () => {
    expect(promotionNote({ promotionName: 'Giảm 10%', returnable: false } as QuoteLine)).toBe(
      'Giảm 10% - không đổi trả',
    );
    expect(promotionNote({ promotionName: 'Giảm 10%', returnable: true } as QuoteLine)).toBe(
      'Giảm 10%',
    );
  });

  it('thông báo dưới giỏ: khuyến mãi, voucher, gợi ý bỏ mã, mua thêm', () => {
    const quote = {
      subTotal: 300000,
      orderDiscount: 30000,
      totalDue: 270000,
      appliedPromotion: { promotion: { name: 'Hè' }, discountAmount: 30000 },
      voucher: { code: 'TET23456789', discountAmount: 20000, combinable: false },
      betterPromotion: { promotion: { name: 'Hè' }, discountAmount: 30000 },
      promotionHints: [{ promotion: { name: 'Thu' }, missingAmount: 50000, discountAmount: 40000 }],
      lines: [{ returnable: false }],
    } as unknown as QuoteResponse;
    const texts = notices(quote).map((n) => nb(n.text));
    expect(texts).toEqual([
      'Đang áp dụng "Hè": giảm 30.000 ₫',
      'Voucher TET23456789: giảm 20.000 ₫ (thay khuyến mãi hoá đơn)',
      'Khuyến mãi "Hè" giảm 30.000 ₫, nhiều hơn voucher (20.000 ₫): bỏ mã?',
      'Mua thêm 50.000 ₫ để được giảm 40.000 ₫ (Thu)',
      '1 sản phẩm khuyến mãi không đổi trả, hãy báo khách',
    ]);
  });

  it('lỗi giỏ hàng như máy quầy', () => {
    expect(cartProblem(problem('INSUFFICIENT_STOCK', { productId: 'SP1', available: 0 }))).toEqual({
      tone: 'info',
      text: 'Sản phẩm SP1 hiện đã hết',
    });
    expect(
      cartProblem(problem('INSUFFICIENT_STOCK', { productId: 'SP1', available: 2 }))?.text,
    ).toBe('Số lượng sản phẩm không đủ! Sản phẩm SP1 chỉ còn 2');
    expect(cartProblem(problem('PRODUCT_NOT_FOUND', { productId: 'SP9' }))?.text).toBe(
      'Không tìm thấy sản phẩm có mã SP9',
    );
    expect(cartProblem(problem('VALIDATION_FAILED', {}))).toBeNull();
    expect(cancelQuestion('HD1')).toContain('Đơn lưu tạm sẽ bị xóa');
  });
});

describe('đơn tạm dạng tab', () => {
  it('tối đa 5 tab; đơn đang mở luôn có tab', () => {
    const drafts = Array.from(
      { length: 8 },
      (_, i) => ({ orderId: `HD${i}`, itemCount: 1 }) as DraftSummaryDto,
    );
    const { tabs, overflow } = splitDrafts(drafts, 'HD7');
    expect(tabs.map((d) => d.orderId)).toEqual(['HD0', 'HD1', 'HD2', 'HD3', 'HD4', 'HD7']);
    expect(overflow.map((d) => d.orderId)).toEqual(['HD5', 'HD6']);
    expect(MAX_TABS).toBe(5);
  });
});

describe('order-snapshot (giữ đơn khi tải lại trang)', () => {
  beforeEach(() => sessionStorage.clear());

  const snap = (savedAt: number) => ({
    version: 1 as const,
    customer: { customerId: 'KH1', defaultCustomer: false, score: 0 },
    items: [
      { productId: 'SP1', quantity: 2 },
      { productId: 'SP2', quantity: 0 },
    ],
    selectedPromotionId: null,
    voucherCode: 'ABCD',
    draftId: null,
    attemptId: 'TT1',
    savedAt,
  });

  it('theo từng nhân viên; bỏ dòng hỏng; quá 12 giờ thì bỏ', () => {
    saveSnapshot(sessionStorage, 'NV1', snap(Date.now()));
    expect(loadSnapshot(sessionStorage, 'NV2')).toBeNull();
    const loaded = loadSnapshot(sessionStorage, 'NV1');
    expect(loaded?.items).toEqual([{ productId: 'SP1', quantity: 2 }]);
    expect(loaded?.attemptId).toBe('TT1');

    sessionStorage.setItem(
      snapshotKey('NV1'),
      JSON.stringify(snap(Date.now() - SNAPSHOT_MAX_AGE_MS - 1)),
    );
    expect(loadSnapshot(sessionStorage, 'NV1')).toBeNull();
    expect(sessionStorage.getItem(snapshotKey('NV1'))).toBeNull();

    sessionStorage.setItem(snapshotKey('NV1'), '{hỏng');
    expect(loadSnapshot(sessionStorage, 'NV1')).toBeNull();
  });

  it('đơn trống thì xoá bản lưu', () => {
    saveSnapshot(sessionStorage, 'NV1', snap(Date.now()));
    saveSnapshot(sessionStorage, 'NV1', null);
    expect(sessionStorage.getItem(snapshotKey('NV1'))).toBeNull();
  });
});
