import { ReturnDraft, bankAccount, bankProblems, reasonProblem, sameQuote } from './return-draft';
import { returnLine, returnableBill } from './test-bills';

describe('ReturnDraft', () => {
  it('SL trả giữ trong 0..còn lại, nguyên vẹn theo SL trả', () => {
    const draft = new ReturnDraft(returnableBill());
    expect(draft.problem()).toBe('Chưa nhập số lượng sản phẩm khách trả');
    draft.setQuantity(0, 5);
    expect(draft.quantity(0)).toBe(2);
    expect(draft.restock(0)).toBe(2); // mặc định hàng còn tốt
    draft.setRestock(0, 1);
    expect(draft.damaged(0)).toBe(1);
    draft.setQuantity(0, 1);
    expect(draft.restock(0)).toBe(1);
    draft.setQuantity(0, -3);
    expect(draft.quantity(0)).toBe(0);
    expect(draft.selectedLines()).toEqual([]);
    draft.returnAll(1);
    expect(draft.selectedLines()).toEqual([{ productId: 'SP2', quantity: 1, restockQuantity: 1 }]);
    expect(draft.returnedCount()).toBe(1);
  });

  it('dòng đã đổi trả hết hoặc hoá đơn hết hạn thì không sửa được', () => {
    const draft = new ReturnDraft(
      returnableBill([returnLine('SP1', { returnedQuantity: 2, remainingQuantity: 0 })]),
    );
    draft.setQuantity(0, 1);
    expect(draft.quantity(0)).toBe(0);
    const expired = new ReturnDraft(returnableBill(undefined, { returnable: false }));
    expired.setQuantity(0, 1);
    expect(expired.quantity(0)).toBe(0);
    expect(expired.quoteRequest()).toBeNull();
  });

  it('trả hàng: yêu cầu tính tiền, lập đơn, trả hết hoá đơn', () => {
    const draft = new ReturnDraft(returnableBill());
    draft.setQuantity(0, 2);
    expect(draft.type).toBe('REFUND');
    expect(draft.quoteRequest()).toEqual({
      orderId: 'HD001',
      type: 'REFUND',
      lines: [{ productId: 'SP1', quantity: 2, restockQuantity: 2 }],
      exchangeItems: [],
    });
    expect(draft.returnsWholeBill()).toBe(false);
    draft.returnAll(1);
    expect(draft.returnsWholeBill()).toBe(true);
    const bank = bankAccount(' VCB ', '0123 456 789', ' NGUYEN VAN A ');
    expect(draft.request('  Khách đổi ý ', bank)).toEqual({
      orderId: 'HD001',
      type: 'REFUND',
      reason: 'Khách đổi ý',
      lines: [
        { productId: 'SP1', quantity: 2, restockQuantity: 2 },
        { productId: 'SP2', quantity: 1, restockQuantity: 1 },
      ],
      exchangeItems: [],
      bankAccount: { bankName: 'VCB', accountNumber: '0123456789', accountHolder: 'NGUYEN VAN A' },
    });
  });

  it('đổi hàng: cần hàng khách nhận, cộng dồn cùng mã, về trả hàng thì bỏ', () => {
    const draft = new ReturnDraft(returnableBill());
    expect(draft.exchangeProblem('SP9')).toBe('Hãy chọn sản phẩm khách trả trước');
    draft.setQuantity(0, 1);
    draft.setType('EXCHANGE');
    expect(draft.quotable()).toBe(false);
    expect(draft.problem()).toBe('Vui lòng chọn sản phẩm khách nhận khi đổi hàng');
    const candidate = draft.withExchange('SP9', 1);
    expect(draft.exchangeQuoteRequest(candidate)?.exchangeItems).toEqual([
      { productId: 'SP9', quantity: 1 },
    ]);
    draft.setExchange(candidate);
    draft.setExchange(draft.withExchange('SP9', 2));
    expect([...draft.exchange()]).toEqual([['SP9', 3]]);
    expect(draft.problem()).toBeNull();
    expect(draft.quoteRequest()?.type).toBe('EXCHANGE');
    expect(draft.returnsWholeBill()).toBe(false);
    expect(draft.setType('REFUND')).toBe(true);
    expect(draft.exchange().size).toBe(0);
  });

  it('hàng khuyến mãi không đổi trả: chỉ đổi 1-1 hàng lỗi, đơn tự thành đổi hàng', () => {
    const draft = new ReturnDraft(
      returnableBill([returnLine('SP1', { defectExchangeOnly: true }), returnLine('SP2')]),
    );
    expect(draft.setQuantity(0, 1)).toBe(true); // tự chuyển sang đổi hàng
    expect(draft.restock(0)).toBe(0);
    draft.setRestock(0, 1);
    expect(draft.restock(0)).toBe(0);
    expect(draft.type).toBe('EXCHANGE');
    expect(draft.setType('REFUND')).toBe(false);
    expect([...draft.received()]).toEqual([['SP1', 1]]);
    expect(draft.exchangeProblem('SP1')).toContain('đang được đổi 1-1');
    expect(draft.removeExchange('SP1')).toBe(false);
    expect(draft.problem()).toBeNull();
    expect(draft.quoteRequest()?.exchangeItems).toEqual([{ productId: 'SP1', quantity: 1 }]);
    draft.setQuantity(0, 0);
    expect(draft.hasDefectSwaps()).toBe(false);
  });

  it('kiểm tra lí do, tài khoản; so yêu cầu tính tiền', () => {
    expect(reasonProblem('  ')).toBe('Vui lòng nhập lí do đổi trả');
    expect(reasonProblem('x'.repeat(501))).toBe('Lí do tối đa 500 kí tự');
    expect(reasonProblem('Rách bìa')).toBeNull();
    expect(bankProblems(bankAccount('', '12a', ''))).toEqual({
      bankName: 'Vui lòng nhập tên ngân hàng',
      accountNumber: 'Số tài khoản chỉ gồm 6-20 chữ số',
      accountHolder: 'Vui lòng nhập tên chủ tài khoản',
    });
    expect(bankProblems(bankAccount('VCB', '123456', 'A'))).toEqual({});
    const a = new ReturnDraft(returnableBill());
    a.setQuantity(0, 1);
    const b = new ReturnDraft(returnableBill());
    b.setQuantity(0, 1);
    expect(sameQuote(a.quoteRequest(), b.quoteRequest())).toBe(true);
    b.setRestock(0, 0);
    expect(sameQuote(a.quoteRequest(), b.quoteRequest())).toBe(false);
  });
});
