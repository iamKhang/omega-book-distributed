import type { CashSessionDto } from '../api/model';
import { closeSummary, hasVariance, varianceText } from './cash-register.store';
import { parseMoney } from './cash-dialogs';
import { checkConfirmation } from './confirmation';

const nb = (text: string) => text.replace(/\u00a0/g, ' ');

describe('ca thu ngân (chép CashDialogs của máy quầy)', () => {
  it('chênh lệch: khớp, thừa, thiếu', () => {
    expect(varianceText(0.2)).toBe('Khớp');
    expect(nb(varianceText(5000))).toBe('Thừa 5.000 ₫');
    expect(nb(varianceText(-20000))).toBe('Thiếu 20.000 ₫');
    expect(hasVariance({ variance: 0 } as CashSessionDto)).toBe(false);
    expect(hasVariance({ variance: -1000 } as CashSessionDto)).toBe(true);
  });

  it('kết quả kết ca, nhắc quản lý xác nhận khi vượt ngưỡng', () => {
    const lines = closeSummary({
      counted: 1_480_000,
      expected: 1_500_000,
      variance: -20000,
      keptFloat: 500_000,
      handedOver: 980_000,
      needsReview: true,
    } as CashSessionDto).map(nb);
    expect(lines).toEqual([
      'Tiền đếm được: 1.480.000 ₫',
      'Tiền phải có: 1.500.000 ₫',
      'Chênh lệch: Thiếu 20.000 ₫',
      'Để lại cho ca sau: 500.000 ₫, nộp: 980.000 ₫',
      'Chênh lệch vượt ngưỡng: cần quản lý xác nhận trước khi kết toán ngày.',
    ]);
  });

  it('người xác nhận: phải nhập, phải là người khác', () => {
    expect(checkConfirmation('', '', 'NV1')).toEqual({
      ok: false,
      errors: { employeeId: 'Vui lòng nhập mã nhân viên người xác nhận' },
    });
    expect(checkConfirmation('nv1', 'x', 'NV1')).toEqual({
      ok: false,
      errors: { employeeId: 'Người xác nhận phải là nhân viên khác' },
    });
    expect(checkConfirmation('NV2', '', 'NV1').ok).toBe(false);
    expect(checkConfirmation(' NV2 ', 'pw', 'NV1')).toEqual({
      ok: true,
      value: { employeeId: 'NV2', password: 'pw' },
    });
  });

  it('đọc số tiền gõ tay', () => {
    expect(parseMoney('1.500.000')).toBe(1_500_000);
    expect(parseMoney('500,000đ')).toBe(500_000);
    expect(parseMoney('')).toBeNull();
    expect(parseMoney('abc')).toBeNull();
  });
});
