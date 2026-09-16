import {
  blankCustomer,
  customerFormOf,
  customerRequest,
  parseBirthday,
  validateCustomer,
} from './customer-form';

describe('customer-form (như CustomerForm)', () => {
  it('đọc ngày sinh dd/MM/yyyy hoặc ISO', () => {
    expect(parseBirthday('5/3/1990')).toBe('1990-03-05');
    expect(parseBirthday('1990-03-05')).toBe('1990-03-05');
    expect(parseBirthday('31/02/1990')).toBeNull();
    expect(parseBirthday('abc')).toBeNull();
  });

  it('lời nhắn giống máy quầy', () => {
    expect(validateCustomer(blankCustomer(), '2026-12-22')).toEqual({
      name: 'Họ và tên không được để trống',
      phoneNumber: 'Chưa nhập số điện thoại',
      gender: 'Giới tính không được để trống',
      dateOfBirth: 'Chưa chọn ngày sinh của khách hàng',
      address: 'Địa chỉ không được để trống',
    });
    const value = {
      name: ' An ',
      phoneNumber: '0123 456 789',
      gender: 'MALE' as const,
      dateOfBirth: '23/12/2026',
      address: 'HCM',
    };
    expect(validateCustomer(value, '2026-12-22')).toEqual({
      phoneNumber: 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 02, 03, 05, 07, 08 hoặc 09',
      dateOfBirth: 'Ngày sinh không được sau ngày hiện tại',
    });
    const fixed = { ...value, phoneNumber: '0901.234.567', dateOfBirth: '01/01/2000' };
    expect(validateCustomer(fixed, '2026-12-22')).toEqual({});
    expect(customerRequest(fixed)).toEqual({
      name: 'An',
      phoneNumber: '0901234567',
      gender: 'MALE',
      dateOfBirth: '2000-01-01',
      address: 'HCM',
    });
  });

  it('điền từ khách đã có', () => {
    expect(
      customerFormOf({
        customerId: 'KH1',
        name: 'An',
        phoneNumber: '0901234567',
        gender: 'FEMALE',
        dateOfBirth: '2000-01-31',
        address: 'HN',
        score: 0,
        defaultCustomer: false,
      }).dateOfBirth,
    ).toBe('31/01/2000');
  });
});
