import type {
  AccessAuditAction,
  EmployeeDetailDto,
  EmployeeRequest,
  LoginSessionDto,
  SessionEndReason,
} from '../../../core/api/model';
import { parseBirthday } from '../../../shared/utils/customer-form';
import type { Tone } from '../../../shared/utils/tone';

/** Kiểm hồ sơ nhân viên như EmployeeRules của máy quầy (máy chủ kiểm lại). */
export const MIN_AGE = 15;

export function digits(value: string | null | undefined): string {
  return (value ?? '').replace(/\s+/g, '');
}

export function nameError(value: string): string | null {
  const text = value.trim();
  if (text === '') {
    return 'Họ tên không được để trống';
  }
  return text.length > 100 ? 'Họ tên tối đa 100 kí tự' : null;
}

export function titleError(value: string): string | null {
  return value.trim().length > 100 ? 'Chức danh tối đa 100 kí tự' : null;
}

/** `value` dạng yyyy-MM-dd; `today` để test. */
export function birthError(value: string | null, today: Date = new Date()): string | null {
  if (!value) {
    return 'Vui lòng chọn ngày sinh';
  }
  const [y, m, d] = value.split('-').map(Number);
  const limit = new Date(today.getFullYear() - MIN_AGE, today.getMonth(), today.getDate());
  return new Date(y, m - 1, d) > limit ? 'Nhân viên phải đủ 15 tuổi' : null;
}

export function phoneError(value: string): string | null {
  return /^0\d{9}$/.test(digits(value)) ? null : 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 0';
}

export function citizenIdError(value: string): string | null {
  return /^\d{12}$/.test(digits(value)) ? null : 'Số CCCD gồm 12 chữ số';
}

export function addressError(value: string): string | null {
  return value.trim().length > 255 ? 'Địa chỉ tối đa 255 kí tự' : null;
}

/** Ô của biểu mẫu hồ sơ (chuỗi như người dùng gõ; ngày sinh dd/MM/yyyy). */
export interface EmployeeFormValue {
  name: string;
  title: string;
  male: boolean | null;
  dateOfBirth: string;
  phoneNumber: string;
  citizenId: string;
  storeId: string | null;
  address: string;
}

export type EmployeeField = keyof EmployeeFormValue;

export const EMPTY_EMPLOYEE: EmployeeFormValue = {
  name: '',
  title: '',
  male: null,
  dateOfBirth: '',
  phoneNumber: '',
  citizenId: '',
  storeId: null,
  address: '',
};

export function formOf(employee: EmployeeDetailDto): EmployeeFormValue {
  const [y, m, d] = (employee.dateOfBirth ?? '').split('-');
  return {
    name: employee.name ?? '',
    title: employee.title ?? '',
    male: employee.male ?? null,
    dateOfBirth: y && m && d ? `${d}/${m}/${y}` : '',
    phoneNumber: employee.phoneNumber ?? '',
    citizenId: employee.citizenId ?? '',
    storeId: employee.storeId ?? null,
    address: employee.address ?? '',
  };
}

/** Lỗi từng ô (rỗng: hợp lệ). */
export function employeeErrors(
  value: EmployeeFormValue,
  today: Date = new Date(),
): Partial<Record<EmployeeField, string>> {
  const errors: Partial<Record<EmployeeField, string>> = {};
  const add = (field: EmployeeField, error: string | null) => {
    if (error) {
      errors[field] = error;
    }
  };
  add('name', nameError(value.name));
  add('title', titleError(value.title));
  add('male', value.male === null ? 'Vui lòng chọn giới tính' : null);
  const birth = value.dateOfBirth.trim();
  const iso = birth === '' ? null : parseBirthday(birth);
  add(
    'dateOfBirth',
    birth !== '' && iso === null ? 'Ngày sinh không hợp lệ (dd/MM/yyyy)' : birthError(iso, today),
  );
  add('phoneNumber', phoneError(value.phoneNumber));
  add('citizenId', citizenIdError(value.citizenId));
  add('storeId', value.storeId ? null : 'Vui lòng chọn cửa hàng gốc');
  add('address', addressError(value.address));
  return errors;
}

/** Yêu cầu gửi máy chủ (đã kiểm hợp lệ). `active` giữ nguyên khi sửa. */
export function employeeRequest(value: EmployeeFormValue, active?: boolean): EmployeeRequest {
  const blank = (s: string) => (s.trim() === '' ? undefined : s.trim());
  return {
    name: value.name.trim(),
    title: blank(value.title),
    male: value.male ?? true,
    dateOfBirth: parseBirthday(value.dateOfBirth.trim()) ?? '',
    phoneNumber: digits(value.phoneNumber),
    citizenId: digits(value.citizenId),
    storeId: value.storeId ?? '',
    address: blank(value.address),
    ...(active === undefined ? {} : { active }),
  };
}

/** Hai chữ đầu của họ tên (Ui.initials): "Lê Hoàng Khang" → "LK". */
export function initials(name: string | null | undefined): string {
  const parts = (name ?? '').trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) {
    return '?';
  }
  const first = parts[0].charAt(0);
  const last = parts.length > 1 ? parts[parts.length - 1].charAt(0) : '';
  return (first + last).toLocaleUpperCase('vi');
}

export const AUDIT_ACTIONS: readonly {
  readonly value: AccessAuditAction;
  readonly label: string;
  readonly tone: Tone;
}[] = [
  { value: 'ROLE_CREATED', label: 'Tạo vai trò', tone: 'success' },
  { value: 'ROLE_UPDATED', label: 'Sửa vai trò', tone: 'info' },
  { value: 'ROLE_DELETED', label: 'Xoá vai trò', tone: 'danger' },
  { value: 'ACCESS_CHANGED', label: 'Đổi phân công, quyền lẻ', tone: undefined },
  { value: 'EMPLOYEE_CREATED', label: 'Thêm nhân viên', tone: 'success' },
  { value: 'EMPLOYEE_UPDATED', label: 'Sửa hồ sơ nhân viên', tone: 'info' },
  { value: 'EMPLOYEE_DEACTIVATED', label: 'Cho thôi việc', tone: 'danger' },
  { value: 'EMPLOYEE_REACTIVATED', label: 'Cho làm việc lại', tone: 'success' },
  { value: 'PASSWORD_RESET', label: 'Đặt lại mật khẩu', tone: 'warn' },
  { value: 'BOOTSTRAP_ADMIN', label: 'Gán Quản trị lần đầu', tone: 'warn' },
];

export function auditLabel(action: AccessAuditAction | null | undefined): string {
  return AUDIT_ACTIONS.find((a) => a.value === action)?.label ?? action ?? '';
}

export function auditTone(action: AccessAuditAction | null | undefined): Tone {
  return AUDIT_ACTIONS.find((a) => a.value === action)?.tone ?? 'info';
}

const END_REASONS: Record<SessionEndReason, string> = {
  LOGOUT: 'Đăng xuất',
  REPLACED: 'Đăng nhập ở máy khác',
  ENDED_BY_MANAGER: 'Quản lý đăng xuất từ xa',
  ACCOUNT_CHANGED: 'Thôi việc hoặc đặt lại mật khẩu',
  EXPIRED: 'Hết hạn',
};

export function endReasonLabel(reason: SessionEndReason | null | undefined): string {
  return reason ? (END_REASONS[reason] ?? reason) : '';
}

const PLATFORMS: Record<string, string> = {
  win: 'Windows',
  mac: 'macOS (Intel)',
  'mac-aarch64': 'macOS (Apple Silicon)',
  linux: 'Linux',
  'linux-aarch64': 'Linux (ARM)',
};

const APPS: Record<string, string> = { fx: 'JavaFX', swing: 'Swing', web: 'Web' };

/** "JavaFX 1.2 · Windows" (LoginSessionsView.clientText); không biết thì "". */
export function clientText(session: LoginSessionDto): string {
  const app = session.clientApp ? (APPS[session.clientApp] ?? session.clientApp) : '';
  const version = session.clientVersion ?? '';
  const platform = session.clientPlatform
    ? (PLATFORMS[session.clientPlatform] ?? session.clientPlatform)
    : '';
  const head = [app, version].filter(Boolean).join(' ');
  return [head, platform].filter(Boolean).join(' · ');
}

/** Trạng thái một phiên đăng nhập: chữ và màu (LoginSessionsView). */
export function sessionStatus(session: LoginSessionDto): { label: string; tone: Tone } {
  if (!session.endedAt) {
    return session.current
      ? { label: 'Đang đăng nhập (phiên của bạn)', tone: undefined }
      : { label: 'Đang đăng nhập', tone: 'success' };
  }
  const reason = session.endReason;
  if (!reason) {
    return { label: 'Đã kết thúc', tone: 'secondary' };
  }
  const tone: Tone =
    reason === 'ENDED_BY_MANAGER' || reason === 'ACCOUNT_CHANGED'
      ? 'warn'
      : reason === 'REPLACED' || reason === 'EXPIRED'
        ? 'info'
        : 'secondary';
  return { label: endReasonLabel(reason), tone };
}
