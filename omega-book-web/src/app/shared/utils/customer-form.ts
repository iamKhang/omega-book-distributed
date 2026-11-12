import type { CustomerDto, CustomerRequest, Gender } from '../../core/api/model';
import { formatDate } from '../pipes/format';

/** Quy tắc số điện thoại (CustomerRequest.PHONE_PATTERN): 10 chữ số, đầu 02, 03, 05, 07, 08, 09. */
export const PHONE = /^0[235789]\d{8}$/;
export const PHONE_MESSAGE = 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 02, 03, 05, 07, 08 hoặc 09';

/** Biểu mẫu khách hàng như người dùng gõ (CustomerForm của máy quầy). */
export interface CustomerFormValue {
  name: string;
  phoneNumber: string;
  gender: Gender | null;
  /** "dd/MM/yyyy" (hoặc "yyyy-MM-dd"). */
  dateOfBirth: string;
  address: string;
}

export function blankCustomer(phone = ''): CustomerFormValue {
  return { name: '', phoneNumber: phone, gender: null, dateOfBirth: '', address: '' };
}

export function customerFormOf(customer: CustomerDto): CustomerFormValue {
  return {
    name: customer.name ?? '',
    phoneNumber: customer.phoneNumber ?? '',
    gender: customer.gender ?? null,
    dateOfBirth: customer.dateOfBirth ? formatDate(customer.dateOfBirth, 'date') : '',
    address: customer.address ?? '',
  };
}

/** "dd/MM/yyyy" hoặc "yyyy-MM-dd" → "yyyy-MM-dd"; `null` nếu sai. */
export function parseBirthday(text: string): string | null {
  const value = text.trim();
  let y: number, m: number, d: number;
  const iso = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  const vn = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(value);
  if (iso) {
    [y, m, d] = [Number(iso[1]), Number(iso[2]), Number(iso[3])];
  } else if (vn) {
    [d, m, y] = [Number(vn[1]), Number(vn[2]), Number(vn[3])];
  } else {
    return null;
  }
  const date = new Date(y, m - 1, d);
  if (date.getFullYear() !== y || date.getMonth() !== m - 1 || date.getDate() !== d) {
    return null;
  }
  return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
}

/** Chỉ giữ chữ số (khách hay gõ số có dấu cách, chấm). */
export function phoneDigits(text: string): string {
  return text.replace(/\D/g, '');
}

export function phoneError(text: string): string | null {
  const phone = phoneDigits(text);
  if (phone === '') {
    return 'Chưa nhập số điện thoại';
  }
  return PHONE.test(phone) ? null : PHONE_MESSAGE;
}

/** @param today "yyyy-MM-dd" theo giờ máy */
export function birthdayError(text: string, today: string): string | null {
  if (text.trim() === '') {
    return 'Chưa chọn ngày sinh của khách hàng';
  }
  const value = parseBirthday(text);
  if (value === null) {
    return 'Ngày sinh không hợp lệ (ngày/tháng/năm)';
  }
  return value > today ? 'Ngày sinh không được sau ngày hiện tại' : null;
}

export function todayIso(now = new Date()): string {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

/** Lỗi theo khoá trường của máy chủ (name, phoneNumber, gender, dateOfBirth, address). */
export function validateCustomer(
  value: CustomerFormValue,
  today: string,
): Partial<Record<keyof CustomerFormValue, string>> {
  const errors: Partial<Record<keyof CustomerFormValue, string>> = {};
  if (!value.name.trim()) errors.name = 'Họ và tên không được để trống';
  const phone = phoneError(value.phoneNumber);
  if (phone) errors.phoneNumber = phone;
  if (!value.gender) errors.gender = 'Giới tính không được để trống';
  const birthday = birthdayError(value.dateOfBirth, today);
  if (birthday) errors.dateOfBirth = birthday;
  if (!value.address.trim()) errors.address = 'Địa chỉ không được để trống';
  return errors;
}

export function customerRequest(value: CustomerFormValue): CustomerRequest {
  return {
    name: value.name.trim(),
    phoneNumber: phoneDigits(value.phoneNumber),
    gender: value.gender!,
    dateOfBirth: parseBirthday(value.dateOfBirth)!,
    address: value.address.trim(),
  };
}
