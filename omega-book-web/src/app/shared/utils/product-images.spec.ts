import { productImageUrl } from './product-images';

describe('productImageUrl', () => {
  it('trỏ tới ảnh chính khi không có mã ảnh', () => {
    expect(productImageUrl('SP21010001')).toBe('/api/products/SP21010001/image');
    expect(productImageUrl('SP21010001', null)).toBe('/api/products/SP21010001/image');
    expect(productImageUrl('SP21010001', '')).toBe('/api/products/SP21010001/image');
  });

  it('trỏ tới đúng một ảnh khi có mã ảnh', () => {
    expect(productImageUrl('SP21010001', '2f0c9a4e-1b7d-4c53-9a50-0d3c5a1e7b11')).toBe(
      '/api/products/SP21010001/images/2f0c9a4e-1b7d-4c53-9a50-0d3c5a1e7b11',
    );
  });

  it('mã hoá kí tự đặc biệt, luôn là địa chỉ cùng nguồn', () => {
    expect(productImageUrl('SP 1/2', 'a b?c')).toBe('/api/products/SP%201%2F2/images/a%20b%3Fc');
    expect(productImageUrl('../x')).toBe('/api/products/..%2Fx/image');
  });
});
