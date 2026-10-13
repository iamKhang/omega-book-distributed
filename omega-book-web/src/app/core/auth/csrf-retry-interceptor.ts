import { HttpErrorResponse, HttpInterceptorFn, HttpXsrfTokenExtractor } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';

import { isApiUrl } from './api-interceptor';
import { XSRF_HEADER } from './auth.service';

/**
 * Máy chủ từ chối yêu cầu đổi dữ liệu vì thiếu / sai token chống CSRF (403 `CSRF_TOKEN_INVALID`,
 * ví dụ cookie `XSRF-TOKEN` vừa bị xoá) thì đã đặt cookie mới trong chính câu trả lời: gửi lại một
 * lần với token mới. Đặt trong cùng (sau errorInterceptor) để lần đầu không bật thông báo lỗi.
 */
export const csrfRetryInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isApiUrl(request.url) || request.method === 'GET' || request.method === 'HEAD') {
    return next(request);
  }
  const tokens = inject(HttpXsrfTokenExtractor);
  const sent = request.headers.get(XSRF_HEADER);
  return next(request).pipe(
    catchError((error: unknown) =>
      from(isCsrfRejection(error)).pipe(
        switchMap((csrf) => {
          const token = tokens.getToken();
          if (!csrf || !token || token === sent) {
            return throwError(() => error);
          }
          return next(request.clone({ headers: request.headers.set(XSRF_HEADER, token) }));
        }),
      ),
    ),
  );
};

async function isCsrfRejection(error: unknown): Promise<boolean> {
  if (!(error instanceof HttpErrorResponse) || error.status !== 403) {
    return false;
  }
  let body: unknown = error.error;
  if (body instanceof Blob) {
    try {
      body = JSON.parse(await body.text()) as unknown;
    } catch {
      return false;
    }
  }
  return (
    typeof body === 'object' &&
    body !== null &&
    (body as { code?: unknown }).code === 'CSRF_TOKEN_INVALID'
  );
}
