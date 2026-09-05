import { HttpErrorResponse } from '@angular/common/http';

import type { ApiErrorCode, ApiProblem } from '../api/model';

/** Lỗi đã đọc từ ProblemDetail (hoặc lỗi mạng), sẵn để hiển thị. */
export interface Problem {
  /** 0 khi không tới được máy chủ. */
  readonly status: number;
  readonly code: ApiErrorCode | null;
  /** Tiêu đề ngắn như máy quầy (Errors.describe): "Không có quyền", "Hết phiên đăng nhập"... */
  readonly title: string;
  readonly message: string;
  /** Lỗi theo trường (VALIDATION_FAILED): tên trường → thông báo. */
  readonly fieldErrors: Readonly<Record<string, string>>;
  /** Toàn bộ thuộc tính của ProblemDetail (registerId, sessionId...). */
  readonly raw: Readonly<Record<string, unknown>>;
}

const CONNECTION = 'Không kết nối được máy chủ';

function isProblem(body: unknown): body is ApiProblem {
  return typeof body === 'object' && body !== null && 'status' in body && 'title' in body;
}

/** Đọc lỗi HTTP theo đúng cách máy quầy JavaFX hiển thị (Errors.describe). */
export function toProblem(error: unknown): Problem {
  if (!(error instanceof HttpErrorResponse)) {
    const message = error instanceof Error ? error.message : String(error);
    return {
      status: -1,
      code: null,
      title: 'Không thực hiện được',
      message,
      fieldErrors: {},
      raw: {},
    };
  }
  if (error.status === 0) {
    return {
      status: 0,
      code: null,
      title: CONNECTION,
      message: 'Kiểm tra mạng hoặc máy chủ rồi thử lại.',
      fieldErrors: {},
      raw: {},
    };
  }
  const body: unknown = error.error;
  const problem = isProblem(body) ? body : null;
  const code = (problem?.code ?? null) as ApiErrorCode | null;
  const fieldErrors = problem?.errors ? stringRecord(problem.errors) : {};
  const message =
    problem?.detail ??
    (typeof body === 'string' && body.length > 0 && body.length < 300 ? body : null) ??
    `Mã lỗi: ${code ?? 'UNKNOWN'} (HTTP ${error.status})`;
  return {
    status: error.status,
    code,
    title: titleOf(error.status, code),
    message,
    fieldErrors,
    raw: problem ? (problem as Record<string, unknown>) : {},
  };
}

function titleOf(status: number, code: ApiErrorCode | null): string {
  if (status === 401 || code === 'UNAUTHENTICATED') {
    return 'Hết phiên đăng nhập';
  }
  if (status === 403) {
    return 'Không có quyền';
  }
  if (status === 426) {
    return 'Cần tải lại trang';
  }
  return 'Không thực hiện được';
}

function stringRecord(value: object): Record<string, string> {
  const result: Record<string, string> = {};
  for (const [key, text] of Object.entries(value)) {
    if (text !== null && text !== undefined) {
      result[key] = String(text);
    }
  }
  return result;
}

/** "Tiêu đề: nội dung" như hộp thoại lỗi của máy quầy. */
export function describe(problem: Problem): string {
  return `${problem.title}: ${problem.message}`;
}
