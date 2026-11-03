import type { PettyCashDto, PettyCashPolicyDto } from '../api/model';
import {
  canVoid,
  categoriesOf,
  checkPettyForm,
  needsApprover,
  overLimit,
  parseAmount,
  pettyEvents,
  pettyTotalLines,
  signedAmount,
} from './petty-cash-rules';
import { closeSummary } from './cash-register.store';

const nb = (text: string) => text.replace(/\u00a0/g, ' ');

const POLICY: PettyCashPolicyDto = {
  approvalLimit: 500_000,
  canApprove: false,
  categories: [
    { category: 'OFFICE_SUPPLIES', kind: 'CASH_OUT', label: 'Mua văn phòng phẩm' },
    { category: 'SHIPPING', kind: 'CASH_OUT', label: 'Phí giao hàng, vận chuyển' },
    { category: 'FLOAT_TOP_UP', kind: 'CASH_IN', label: 'Bổ sung tiền lẻ vào két' },
  ],
};

describe('Quy tắc phiếu thu chi', () => {
  it('khoản mục theo loại phiếu', () => {
    expect(categoriesOf(POLICY, 'CASH_OUT').map((c) => c.value)).toEqual([
      'OFFICE_SUPPLIES',
      'SHIPPING',
    ]);
    expect(categoriesOf(POLICY, 'CASH_IN')).toEqual([
      { label: 'Bổ sung tiền lẻ vào két', value: 'FLOAT_TOP_UP' },
    ]);
    expect(categoriesOf(null, 'CASH_IN')).toEqual([]);
  });

  it('phiếu chi vượt hạn mức cần quản lí duyệt, trừ khi người lập có quyền duyệt', () => {
    expect(needsApprover('CASH_OUT', 500_000, POLICY)).toBe(false);
    expect(needsApprover('CASH_OUT', 500_001, POLICY)).toBe(true);
    expect(needsApprover('CASH_IN', 5_000_000, POLICY)).toBe(false);
    expect(needsApprover('CASH_OUT', null, POLICY)).toBe(false);
    const manager = { ...POLICY, canApprove: true };
    expect(needsApprover('CASH_OUT', 900_000, manager)).toBe(false);
    expect(overLimit('CASH_OUT', 900_000, manager)).toBe(true);
    expect(overLimit('CASH_IN', 900_000, manager)).toBe(false);
  });

  it('kiểm tra ô nhập', () => {
    const categories = categoriesOf(POLICY, 'CASH_OUT');
    expect(
      checkPettyForm({ kind: 'CASH_OUT', category: null, amount: '0', reason: ' ' }, categories),
    ).toEqual({
      category: 'Vui lòng chọn khoản mục',
      amount: 'Vui lòng nhập số tiền lớn hơn 0',
      reason: 'Vui lòng nhập lí do chi',
    });
    // Khoản mục của phiếu thu không dùng cho phiếu chi.
    expect(
      checkPettyForm(
        { kind: 'CASH_OUT', category: 'FLOAT_TOP_UP', amount: '1.000', reason: 'x' },
        categories,
      ).category,
    ).toBe('Vui lòng chọn khoản mục');
    expect(
      checkPettyForm(
        { kind: 'CASH_IN', category: 'FLOAT_TOP_UP', amount: '2000000000', reason: '' },
        categoriesOf(POLICY, 'CASH_IN'),
      ),
    ).toEqual({ amount: 'Số tiền tối đa 1.000.000.000 ₫', reason: 'Vui lòng nhập lí do thu' });
    expect(
      checkPettyForm(
        { kind: 'CASH_OUT', category: 'SHIPPING', amount: '120.000đ', reason: 'Ship sách' },
        categories,
      ),
    ).toEqual({});
    expect(parseAmount('1.250.000 ₫')).toBe(1_250_000);
    expect(parseAmount('12a')).toBeNull();
  });

  it('huỷ được khi phiếu đã ghi quỹ và ca còn mở', () => {
    const slip = { status: 'DONE', sessionOpen: true, amount: 1 } as PettyCashDto;
    expect(canVoid(slip)).toBe(true);
    expect(canVoid({ ...slip, sessionOpen: false })).toBe(false);
    expect(canVoid({ ...slip, status: 'VOIDED' })).toBe(false);
    expect(canVoid(null)).toBe(false);
  });

  it('số tiền có dấu, lịch sử mới nhất trước', () => {
    expect(nb(signedAmount({ kind: 'CASH_OUT', amount: 50_000 }))).toBe('−50.000 ₫');
    expect(nb(signedAmount({ kind: 'CASH_IN', amount: 20_000 }))).toBe('+20.000 ₫');
    const events = pettyEvents([
      { action: 'CREATED', at: '2026-12-25T09:00:00', employeeName: 'Bán' },
      { action: 'APPROVED', at: '2026-12-25T09:00:00', employeeName: 'Khang', note: 'Vượt' },
    ]);
    expect(events.map((e) => e.label)).toEqual(['Duyệt chi vượt hạn mức', 'Lập phiếu']);
    expect(events[0].meta).toContain('Khang');
    expect(events[0].detail).toBe('Vượt');
  });

  it('kết quả kết ca có dòng phiếu chi, phiếu thu', () => {
    const totals = {
      billCount: 0,
      cashSales: 0,
      atmSales: 0,
      payosSales: 0,
      momoSales: 0,
      cashExchange: 0,
      atmExchange: 0,
      drops: 0,
      pettyCashOut: 120_000,
      pettyCashIn: 30_000,
    };
    expect(pettyTotalLines(totals).map(nb)).toEqual([
      'Phiếu chi (ngoài bán hàng): −120.000 ₫',
      'Phiếu thu (ngoài bán hàng): +30.000 ₫',
    ]);
    expect(pettyTotalLines({ ...totals, pettyCashOut: 0, pettyCashIn: 0 })).toEqual([]);
    const lines = closeSummary({
      counted: 910_000,
      expected: 910_000,
      variance: 0,
      keptFloat: 0,
      handedOver: 910_000,
      totals,
    } as never).map(nb);
    expect(lines).toContain('Phiếu chi (ngoài bán hàng): −120.000 ₫');
    expect(lines).toContain('Tiền phải có: 910.000 ₫');
  });
});
