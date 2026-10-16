import { fold, givenName, initials } from './text';

describe('text', () => {
  it('bỏ dấu, tên gọi, chữ viết tắt', () => {
    expect(fold(' Bán Hàng ')).toBe('ban hang');
    expect(givenName('Lê Hoàng Khang')).toBe('Khang');
    expect(initials('Lê Hoàng Khang')).toBe('LK');
    expect(initials('đạt')).toBe('Đ');
    expect(initials('  ')).toBe('?');
    expect(initials(null)).toBe('?');
  });
});
