import type { BrandDto, BrandRequest, SupplierDto, SupplierRequest } from '../../../core/api/model';
import { decimal, integer, plain, text, textOrNull } from '../../../shared/utils/inputs';

/** Lỗi theo khoá trường của máy chủ. */
export type FieldErrors = Partial<Record<string, string>>;

const required = (label: string, value: string) =>
  text(value) === '' ? `${label} không được để trống` : null;

function collect(entries: [string, string | null][]): FieldErrors {
  const errors: FieldErrors = {};
  for (const [key, message] of entries) {
    if (message) {
      errors[key] = message;
    }
  }
  return errors;
}

// ---------------------------------------------------------------- thương hiệu (BrandForm)

export interface BrandFormValue {
  name: string;
  country: string;
}

export function brandFormOf(brand: BrandDto | null): BrandFormValue {
  return { name: brand?.name ?? '', country: brand?.country ?? '' };
}

export function validateBrand(value: BrandFormValue): FieldErrors {
  return collect([
    ['name', required('Tên thương hiệu', value.name)],
    ['country', required('Quốc gia', value.country)],
  ]);
}

export function brandRequest(value: BrandFormValue): BrandRequest {
  return { name: text(value.name), country: text(value.country) };
}

// ---------------------------------------------------------------- nhà cung cấp (SupplierForm)

export const SUPPLIER_PHONE = /^\+?[0-9 .-]{8,20}$/;
export const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
export const TAX_CODE = /^\d{10}(-\d{3})?$|^\d{12}$/;

export interface SupplierFormValue {
  name: string;
  address: string;
  phone: string;
  email: string;
  taxCode: string;
  defaultDiscount: string;
  paymentTermDays: string;
}

export function supplierFormOf(supplier: SupplierDto | null): SupplierFormValue {
  return {
    name: supplier?.name ?? '',
    address: supplier?.address ?? '',
    phone: supplier?.phone ?? '',
    email: supplier?.email ?? '',
    taxCode: supplier?.taxCode ?? '',
    defaultDiscount: supplier ? plain(supplier.defaultDiscount) : '',
    paymentTermDays: supplier ? String(supplier.paymentTermDays) : '',
  };
}

/** Trống là hợp lệ (trường không bắt buộc). */
function matches(pattern: RegExp, value: string): boolean {
  const trimmed = text(value);
  return trimmed === '' || pattern.test(trimmed);
}

export function discountError(value: string): string | null {
  if (text(value) === '') {
    return null;
  }
  const discount = decimal(value);
  return discount === null || discount < 0 || discount > 100
    ? 'Chiết khấu phải là số từ 0 đến 100'
    : null;
}

export function termError(value: string): string | null {
  if (text(value) === '') {
    return null;
  }
  const days = integer(value);
  if (days === null) {
    return 'Số ngày nợ phải là số nguyên';
  }
  return days < 0 || days > 365 ? 'Số ngày nợ từ 0 đến 365' : null;
}

export function validateSupplier(value: SupplierFormValue): FieldErrors {
  return collect([
    ['name', required('Tên nhà cung cấp', value.name)],
    ['address', required('Địa chỉ', value.address)],
    ['phone', matches(SUPPLIER_PHONE, value.phone) ? null : 'Số điện thoại không hợp lệ'],
    ['email', matches(EMAIL, value.email) ? null : 'Email không hợp lệ'],
    [
      'taxCode',
      matches(TAX_CODE, value.taxCode)
        ? null
        : 'Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số',
    ],
    ['defaultDiscount', discountError(value.defaultDiscount)],
    ['paymentTermDays', termError(value.paymentTermDays)],
  ]);
}

export function supplierRequest(value: SupplierFormValue): SupplierRequest {
  return {
    name: text(value.name),
    address: text(value.address),
    phone: textOrNull(value.phone) ?? undefined,
    email: textOrNull(value.email) ?? undefined,
    taxCode: textOrNull(value.taxCode) ?? undefined,
    defaultDiscount: decimal(value.defaultDiscount) ?? undefined,
    paymentTermDays: integer(value.paymentTermDays) ?? undefined,
  };
}

/** "30%" hoặc "—" (SuppliersView.percent). */
export function percent(value: number | null | undefined): string {
  return value && value > 0 ? `${plain(value)}%` : '—';
}
