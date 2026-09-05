import { HttpContext, HttpContextToken } from '@angular/common/http';

/**
 * Yêu cầu tự hiển thị lỗi (lỗi theo trường ngay trên form...): interceptor không bật thông báo chung.
 * 401 và 426 vẫn được xử lý chung.
 */
export const SILENT_ERRORS = new HttpContextToken<boolean>(() => false);

export function silentErrors(context: HttpContext = new HttpContext()): HttpContext {
  return context.set(SILENT_ERRORS, true);
}
