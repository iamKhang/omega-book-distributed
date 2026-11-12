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

const CONNECTION = 'Mất kết nối';

function isProblem(body: unknown): body is ApiProblem {
  return typeof body === 'object' && body !== null && 'status' in body && 'title' in body;
}

/** Đọc lỗi HTTP thành tiêu đề, nội dung để hiển thị. */
export function toProblem(error: unknown): Problem {
  if (!(error instanceof HttpErrorResponse)) {
    const message = readableMessage(error);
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
      message: 'Kiểm tra kết nối mạng rồi thử lại.',
      fieldErrors: {},
      raw: {},
    };
  }
  const body: unknown = error.error;
  const problem = isProblem(body) ? body : null;
  const code = (problem?.code ?? null) as ApiErrorCode | null;
  const fieldErrors = problem?.errors ? stringRecord(problem.errors) : {};
  const message = problem?.detail ?? fallbackMessage(error.status);
  return {
    status: error.status,
    code,
    title: titleOf(error.status, code),
    message,
    fieldErrors,
    raw: problem ? (problem as Record<string, unknown>) : {},
  };
}

/** Lỗi trong trình duyệt: chỉ hiện câu tiếng Việt do ứng dụng viết, còn lại dùng câu chung. */
function readableMessage(error: unknown): string {
  const text = error instanceof Error ? error.message : '';
  return /[À-ỹ]/u.test(text) ? text : 'Có lỗi xảy ra, vui lòng thử lại.';
}

/** Câu thay cho lỗi không có nội dung: không hiện mã lỗi, mã HTTP cho người dùng. */
function fallbackMessage(status: number): string {
  if (status === 401) {
    return 'Vui lòng đăng nhập lại.';
  }
  if (status === 403) {
    return 'Tài khoản của bạn không thực hiện được thao tác này.';
  }
  if (status === 404) {
    return 'Không tìm thấy dữ liệu, có thể đã bị xoá hoặc đổi.';
  }
  if (status === 409) {
    return 'Dữ liệu vừa được người khác thay đổi. Tải lại rồi thử lại.';
  }
  if (status === 413) {
    return 'Tệp quá lớn.';
  }
  if (status === 426) {
    return 'Tải lại trang để dùng bản mới.';
  }
  if (status === 429) {
    return 'Thao tác quá nhanh, vui lòng thử lại sau ít phút.';
  }
  return 'Có lỗi xảy ra, vui lòng thử lại sau.';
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
