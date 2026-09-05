import { fileNameOf } from './files';
import { fold, givenName } from './text';

describe('Tên file tải về', () => {
  it('ưu tiên filename* UTF-8 có dấu', () => {
    expect(
      fileNameOf(
        `attachment; filename="San pham.xlsx"; filename*=UTF-8''S%E1%BA%A3n%20ph%E1%BA%A9m.xlsx`,
        'x.xlsx',
      ),
    ).toBe('Sản phẩm.xlsx');
    expect(fileNameOf('inline; filename="HD001.pdf"', 'x.pdf')).toBe('HD001.pdf');
    expect(fileNameOf(null, 'x.pdf')).toBe('x.pdf');
  });

  it('bỏ dấu để tìm, tên gọi', () => {
    expect(fold('  Đổi Trả  ')).toBe('doi tra');
    expect(givenName('Lê Hoàng Khang')).toBe('Khang');
    expect(givenName(null)).toBe('');
  });
});
