import { describe, expect, it } from 'vitest';

import {
  checkVoucherInput,
  normalizeVoucher,
  voucherSendable,
  withCheckChar,
} from './voucher-codes';

describe('voucher-codes (như VoucherCodes.checkInput)', () => {
  it('chuẩn hoá: chữ hoa, bỏ khoảng trắng và gạch nối', () => {
    expect(normalizeVoucher(' tet26-k7qm 8xpa–r ')).toBe('TET26K7QM8XPAR');
  });

  it('phân loại chuỗi gõ vào', () => {
    const good = withCheckChar('TET26K7QM8XPA');
    expect(checkVoucherInput(good)).toBe('VALID');
    const last = good[good.length - 1] === '2' ? '3' : '2';
    expect(checkVoucherInput(good.slice(0, -1) + last)).toBe('PROBABLY_MISTYPED');
    expect(checkVoucherInput('')).toBe('EMPTY');
    expect(checkVoucherInput('SP11020001')).toBe('PRODUCT_CODE');
    expect(checkVoucherInput('AB')).toBe('INVALID');
    expect(checkVoucherInput('ABC@1234')).toBe('INVALID');
    expect(checkVoucherInput('PARTNER10')).toBe('VALID');
    expect(voucherSendable('PROBABLY_MISTYPED')).toBe(true);
    expect(voucherSendable('INVALID')).toBe(false);
  });
});
