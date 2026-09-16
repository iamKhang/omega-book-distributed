import {
  brandRequest,
  percent,
  supplierFormOf,
  supplierRequest,
  validateBrand,
  validateSupplier,
} from './reference-forms';

describe('reference-forms (BrandForm, SupplierForm)', () => {
  it('thương hiệu: bắt buộc tên, quốc gia', () => {
    expect(validateBrand({ name: ' ', country: '' })).toEqual({
      name: 'Tên thương hiệu không được để trống',
      country: 'Quốc gia không được để trống',
    });
    expect(brandRequest({ name: ' Deli ', country: 'Trung Quốc' })).toEqual({
      name: 'Deli',
      country: 'Trung Quốc',
    });
  });

  it('nhà cung cấp: kiểm tra như máy quầy, trống là hợp lệ', () => {
    const blank = supplierFormOf(null);
    expect(validateSupplier(blank)).toEqual({
      name: 'Tên nhà cung cấp không được để trống',
      address: 'Địa chỉ không được để trống',
    });
    const bad = {
      ...blank,
      name: 'A',
      address: 'B',
      phone: '12',
      email: 'x@',
      taxCode: '123',
      defaultDiscount: '101',
      paymentTermDays: '2,5',
    };
    expect(validateSupplier(bad)).toEqual({
      phone: 'Số điện thoại không hợp lệ',
      email: 'Email không hợp lệ',
      taxCode: 'Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số',
      defaultDiscount: 'Chiết khấu phải là số từ 0 đến 100',
      paymentTermDays: 'Số ngày nợ phải là số nguyên',
    });
    expect(validateSupplier({ ...bad, paymentTermDays: '400' })['paymentTermDays']).toBe(
      'Số ngày nợ từ 0 đến 365',
    );
    const good = {
      ...bad,
      phone: '028 3822 1234',
      email: 'a@b.vn',
      taxCode: '0301234567-001',
      defaultDiscount: '30',
      paymentTermDays: '',
    };
    expect(validateSupplier(good)).toEqual({});
    expect(supplierRequest(good)).toEqual({
      name: 'A',
      address: 'B',
      phone: '028 3822 1234',
      email: 'a@b.vn',
      taxCode: '0301234567-001',
      defaultDiscount: 30,
      paymentTermDays: undefined,
    });
    expect(percent(30)).toBe('30%');
    expect(percent(0)).toBe('—');
  });
});
