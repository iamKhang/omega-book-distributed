import { HttpInterceptorFn } from '@angular/common/http';

import { CLIENT_APP, CLIENT_HEADERS, CLIENT_VERSION } from '../config/client-info';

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
  const headers = request.headers
    .set(CLIENT_HEADERS.app, CLIENT_APP)
    .set(CLIENT_HEADERS.version, CLIENT_VERSION);
  return next(request.clone({ headers }));
};
