import { safeReturnUrl, validateChange } from './login-rules';

describe('Quy tắc đăng nhập (như máy quầy)', () => {
  it('kiểm biểu mẫu đổi mật khẩu theo thứ tự', () => {
    expect(validateChange('', 'a', 'b', 'b')).toBe('Vui lòng nhập mã nhân viên');
    expect(validateChange('NV1', '', 'b', 'b')).toBe('Vui lòng nhập mật khẩu cũ');
    expect(validateChange('NV1', 'a', '', 'b')).toBe('Vui lòng nhập mật khẩu mới');
    expect(validateChange('NV1', 'a', 'b', '')).toBe('Vui lòng nhập lại mật khẩu mới');
    expect(validateChange('NV1', 'a', 'b', 'c')).toBe('Mật khẩu nhập lại không khớp');
    expect(validateChange('NV1', 'a', 'b', 'b')).toBeNull();
  });

  it('tên đăng nhập không cần theo dạng mã nhân viên: tài khoản admin tạo ở lần chạy đầu', () => {
    expect(validateChange('admin', 'admin', 'MatKhauMoi2026', 'MatKhauMoi2026')).toBeNull();
    expect(validateChange('', 'admin', 'MatKhauMoi2026', 'MatKhauMoi2026')).toBe(
      'Vui lòng nhập mã nhân viên',
    );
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
