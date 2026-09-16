import type { CustomerDto } from '../../../core/api/model';
import {
  NO_CUSTOMER_FILTERS,
  birthdayText,
  customerParams,
  customerTable,
  rankProgress,
  toNextRank,
} from './customer-text';

const customer: CustomerDto = {
  customerId: 'KH1',
  name: 'An',
  phoneNumber: '0901234567',
  gender: 'MALE',
  dateOfBirth: '1990-02-01',
  address: 'HCM',
  score: 4000,
  rank: 'SILVER',
  defaultCustomer: false,
};

describe('customer-text (như CustomersView)', () => {
  it('tham số tìm không gửi phone', () => {
    expect(customerParams('An', { ...NO_CUSTOMER_FILTERS, rank: 'GOLD' }, 1, 50)).toEqual({
      page: 1,
      size: 50,
      search: 'An',
      rank: 'GOLD',
    });
  });

  it('tiến độ hạng, câu còn bao nhiêu điểm', () => {
    expect(rankProgress(customer)).toBeCloseTo(3000 / 9000);
    expect(toNextRank(customer)).toBe('Còn 6.000 điểm để lên hạng Vàng');
    expect(rankProgress({ ...customer, rank: 'DIAMOND' })).toBeNull();
    expect(toNextRank({ ...customer, rank: 'DIAMOND' })).toBe('Đã ở hạng cao nhất.');
  });

  it('ngày sinh kèm tuổi, bảng Excel', () => {
    expect(birthdayText('1990-02-01', new Date(2026, 0, 31))).toBe('01/02/1990 · 35 tuổi');
    expect(birthdayText('1990-02-01', new Date(2026, 1, 1))).toBe('01/02/1990 · 36 tuổi');
    expect(customerTable([customer]).rows).toEqual([
      ['KH1', 'An', 4000, 'Nam', '1990-02-01', '0901234567', 'Bạc', 'HCM'],
    ]);
  });
});
