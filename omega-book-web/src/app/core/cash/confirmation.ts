import type { Confirmation } from '../api/model';

/** Lỗi ô mã/mật khẩu người xác nhận (đồng kiểm, quản lý nhận tiền, duyệt). */
export interface ConfirmationErrors {
  employeeId?: string;
  password?: string;
}

export type ConfirmationCheck =
  | { readonly ok: true; readonly value: Confirmation }
  | { readonly ok: false; readonly errors: ConfirmationErrors };

/**
 * Kiểm tra người xác nhận tại quầy như `ConfirmationFields` của máy quầy JavaFX: có mã, không phải
 * chính mình, có mật khẩu.
 */
export function checkConfirmation(
  employeeId: string,
  password: string,
  me: string | null | undefined,
): ConfirmationCheck {
  const id = employeeId.trim();
  if (id === '') {
    return { ok: false, errors: { employeeId: 'Vui lòng nhập mã nhân viên người xác nhận' } };
  }
  if (me && id.toUpperCase() === me.toUpperCase()) {
    return { ok: false, errors: { employeeId: 'Người xác nhận phải là nhân viên khác' } };
  }
  if (password === '') {
    return { ok: false, errors: { password: 'Vui lòng nhập mật khẩu người xác nhận' } };
  }
  return { ok: true, value: { employeeId: id, password } };
}
