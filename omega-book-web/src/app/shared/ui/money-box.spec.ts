import { moneyToneClass } from './money-box';

describe('moneyToneClass (giọng của khối số tiền)', () => {
  it('giọng ngữ nghĩa có lớp riêng; secondary là trung tính, không còn rơi về màu nhấn', () => {
    expect(moneyToneClass('success')).toBe('ob-money-success');
    expect(moneyToneClass('info')).toBe('ob-money-info');
    expect(moneyToneClass('secondary')).toBe('ob-money-neutral');
    expect(moneyToneClass(undefined)).toBe('');
  });
});
