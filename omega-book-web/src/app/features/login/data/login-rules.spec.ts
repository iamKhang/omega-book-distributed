import { safeReturnUrl, validateChange } from './login-rules';

describe('Quy tắc đăng nhập (như máy quầy)', () => {
  it('kiểm biểu mẫu đổi mật khẩu theo thứ tự', () => {
    expect(validateChange('', 'a', 'b', 'b')).toBe('Mã đăng nhập không được bỏ trống!');
    expect(validateChange('NV1', '', 'b', 'b')).toBe('Mật khẩu không được bỏ trống!');
    expect(validateChange('NV1', 'a', '', 'b')).toBe('Mật khẩu mới không được bỏ trống!');
    expect(validateChange('NV1', 'a', 'b', '')).toBe('Bạn chưa xác nhận mật khẩu mới');
    expect(validateChange('NV1', 'a', 'b', 'c')).toBe('Mật khẩu xác nhận không trùng khớp!');
    expect(validateChange('NV1', 'a', 'b', 'b')).toBeNull();
  });

  it('chỉ quay lại trang trong ứng dụng', () => {
    expect(safeReturnUrl('/admin/devices')).toBe('/admin/devices');
    expect(safeReturnUrl('https://evil.example')).toBe('/');
    expect(safeReturnUrl('//evil.example')).toBe('/');
    expect(safeReturnUrl('/\\evil.example')).toBe('/');
    expect(safeReturnUrl('/login')).toBe('/');
    expect(safeReturnUrl(null)).toBe('/');
  });
});
