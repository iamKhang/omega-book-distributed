/** Quy tắc của màn hình đăng nhập, chép từ LoginController của máy quầy JavaFX. */

export const REMEMBERED_ID_KEY = 'omega.login.employeeId';

export const MESSAGES = {
  employeeIdRequired: 'Vui lòng nhập mã nhân viên',
  passwordRequired: 'Vui lòng nhập mật khẩu',
  alreadyLoggedInTitle: 'Tài khoản đang được sử dụng',
  alreadyLoggedIn: 'Tài khoản đang đăng nhập ở thiết bị khác.',
  alreadyLoggedInDetail: 'Đăng nhập tại đây sẽ đăng xuất thiết bị đó.',
  loginHere: 'Đăng nhập tại đây',
  changed: 'Đổi mật khẩu thành công!',
  changeFailed: 'Không thể đổi mật khẩu: ',
} as const;

/** Kiểm tra biểu mẫu đổi mật khẩu như máy quầy; trả câu báo lỗi hoặc null. */
export function validateChange(
  id: string,
  current: string,
  next: string,
  confirm: string,
): string | null {
  if (id.length === 0) {
    return 'Mã đăng nhập không được bỏ trống!';
  }
  if (current.length === 0) {
    return 'Mật khẩu không được bỏ trống!';
  }
  if (next.length === 0) {
    return 'Mật khẩu mới không được bỏ trống!';
  }
  if (confirm.length === 0) {
    return 'Bạn chưa xác nhận mật khẩu mới';
  }
  if (next !== confirm) {
    return 'Mật khẩu xác nhận không trùng khớp!';
  }
  return null;
}

/** Trang quay lại sau đăng nhập: chỉ đường dẫn trong ứng dụng (chặn chuyển hướng ra ngoài). */
export function safeReturnUrl(value: string | null | undefined): string {
  if (!value || !value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\')) {
    return '/';
  }
  return value.startsWith('/login') ? '/' : value;
}

export function rememberedId(): string {
  try {
    return localStorage.getItem(REMEMBERED_ID_KEY) ?? '';
  } catch {
    return '';
  }
}

/** Nhớ mã nhân viên (không nhớ mật khẩu), như máy quầy. */
export function rememberId(id: string): void {
  try {
    localStorage.setItem(REMEMBERED_ID_KEY, id);
  } catch {
    // không nhớ được cũng không sao
  }
}
