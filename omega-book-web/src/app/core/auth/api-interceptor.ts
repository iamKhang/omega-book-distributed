import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { NEVER } from 'rxjs';

import { CLIENT_APP, CLIENT_HEADERS, CLIENT_VERSION } from '../config/client-info';
import { AuthService } from './auth.service';

/** Yêu cầu tới API của chính máy chủ (cùng nguồn, đường dẫn /api/...). */
export function isApiUrl(url: string): boolean {
  if (url.startsWith('/api/') || url === '/api') {
    return true;
  }
  if (typeof location === 'undefined') {
    return false;
  }
  try {
    const parsed = new URL(url, location.origin);
    return parsed.origin === location.origin && parsed.pathname.startsWith('/api/');
  } catch {
    return false;
  }
}

export function isLoginUrl(url: string): boolean {
  return /\/api\/auth\/login(\?|$)/.test(url);
}

/**
 * Gắn header nhận diện bản web cho mọi yêu cầu /api cùng nguồn. Không có token nào để gắn: phiên
 * đăng nhập là cookie HttpOnly `OMEGA_SESSION` (`Path=/api`) trình duyệt tự gửi, máy chủ chỉ nhận
 * cookie đó khi có header `X-Omega-Client-App: web`. Header chống CSRF `X-XSRF-TOKEN` do
 * interceptor XSRF có sẵn của Angular gắn (chỉ cho yêu cầu đổi dữ liệu cùng nguồn).
 */
export const apiInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isApiUrl(request.url)) {
    return next(request);
  }
  if (dropAfterSignOut(request.method, request.url) && inject(AuthService).signedOut()) {
    // Đã đăng xuất: yêu cầu đổi dữ liệu còn sót của trang vừa đóng không gửi đi (máy chủ chỉ trả
    // 401/403). Không bao giờ trả kết quả: trang đó đã huỷ, không còn ai chờ để báo lỗi.
    return NEVER;
  }
  const headers = request.headers
    .set(CLIENT_HEADERS.app, CLIENT_APP)
    .set(CLIENT_HEADERS.version, CLIENT_VERSION);
  return next(request.clone({ headers }));
};

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/** Yêu cầu đổi dữ liệu ngoài /api/auth (đăng nhập, đăng xuất, đổi mật khẩu vẫn phải gửi được). */
export function dropAfterSignOut(method: string, url: string): boolean {
  return !SAFE_METHODS.has(method.toUpperCase()) && !/\/api\/auth\//.test(url);
}
