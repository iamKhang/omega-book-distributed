import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';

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
 * Gắn header nhận diện bản web và Bearer token cho mọi yêu cầu /api. Token không bao giờ gửi
 * tới địa chỉ khác nguồn.
 */
export const apiInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isApiUrl(request.url)) {
    return next(request);
  }
  const token = inject(AuthService).token();
  let headers = request.headers
    .set(CLIENT_HEADERS.app, CLIENT_APP)
    .set(CLIENT_HEADERS.version, CLIENT_VERSION);
  if (token && !isLoginUrl(request.url) && !headers.has('Authorization')) {
    headers = headers.set('Authorization', `Bearer ${token}`);
  }
  return next(request.clone({ headers }));
};
