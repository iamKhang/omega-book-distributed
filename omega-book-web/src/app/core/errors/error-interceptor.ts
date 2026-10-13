import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, catchError, from, switchMap, throwError } from 'rxjs';

import { AuthService } from '../auth/auth.service';
import { isApiUrl, isLoginUrl } from '../auth/api-interceptor';
import { SILENT_ERRORS } from './http-context';
import { Notifier } from './notifier';
import { toProblem } from './problem';
import { UpdateRequired } from './update-required';

/**
 * Lỗi của API:
 * - 401: phiên hết hạn hoặc bị đăng nhập ở máy khác, về trang đăng nhập;
 * - 426: bản web cũ, hiện thanh "tải lại trang";
 * - còn lại: thông báo nổi theo ProblemDetail, trừ khi yêu cầu tự hiển thị lỗi (SILENT_ERRORS).
 * Lỗi luôn được ném tiếp cho nơi gọi.
 */
export const errorInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isApiUrl(request.url)) {
    return next(request);
  }
  const auth = inject(AuthService);
  const notifier = inject(Notifier);
  const update = inject(UpdateRequired);
  return next(request).pipe(
    catchError((error: unknown) =>
      readBlobProblem(error).pipe(
        switchMap((readable) => {
          if (!(readable instanceof HttpErrorResponse)) {
            return throwError(() => readable);
          }
          const problem = toProblem(readable);
          if (readable.status === 401 && !isLoginUrl(request.url)) {
            if (auth.isAuthenticated()) {
              notifier.warn(problem.title, 'Vui lòng đăng nhập lại.');
              auth.expire();
            }
          } else if (readable.status === 426) {
            update.raise(problem.message);
          } else if (!request.context.get(SILENT_ERRORS)) {
            notifier.problem(problem);
          }
          return throwError(() => readable);
        }),
      ),
    ),
  );
};

/** Yêu cầu tải file (responseType blob): thân lỗi là Blob JSON, đọc ra để có ProblemDetail. */
function readBlobProblem(error: unknown): Observable<unknown> {
  if (
    error instanceof HttpErrorResponse &&
    error.error instanceof Blob &&
    error.error.type.includes('json')
  ) {
    return from(
      error.error.text().then(
        (text) => {
          try {
            return new HttpErrorResponse({
              error: JSON.parse(text) as unknown,
              headers: error.headers,
              status: error.status,
              statusText: error.statusText,
              url: error.url ?? undefined,
            });
          } catch {
            return error;
          }
        },
        () => error,
      ),
    );
  }
  return from([error]);
}
