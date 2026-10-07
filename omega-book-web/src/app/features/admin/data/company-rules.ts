import type { CompanyInfoDto, CompanyInfoRequest } from '../../../core/api/model';
import { text, textOrNull } from '../../../shared/utils/inputs';
import type { FieldErrors } from './store-rules';

/** Mã số thuế, hotline, website như CompanyInfoView của máy quầy. */
export const TAX_CODE = /^(\d{10}(-\d{3})?|\d{12})$/;
export const HOTLINE = /^[0-9 .+()-]{4,20}$/;
export const WEBSITE = /^(https?:\/\/)?[A-Za-z0-9.-]+\.[A-Za-z]{2,}(\/\S*)?$/;

export const COMPANY_FIELDS = [
  'name',
  'slogan',
  'taxCode',
  'address',
  'hotline',
  'website',
  'receiptFooter',
] as const;
export type CompanyField = (typeof COMPANY_FIELDS)[number];
export type CompanyFormValue = Record<CompanyField, string>;

/** Khi chưa có thông tin trên máy chủ (CompanyInfoDto.DEFAULT, như bản in của các bản trước). */
export const DEFAULT_COMPANY: Required<Pick<CompanyInfoDto, 'name'>> & CompanyInfoDto = {
  name: 'Omega Book',
  slogan: 'Hãy xem sách như là một loại Vitamin',
  address: '12 Nguyễn Văn Bảo, Phường 4, Gò Vấp, Hồ Chí Minh',
  hotline: '1800 0000',
  receiptFooter: 'Cảm ơn quý khách. Hẹn gặp lại',
};

export function companyFormOf(company: CompanyInfoDto | null): CompanyFormValue {
  const c = company ?? DEFAULT_COMPANY;
  return {
    name: c.name ?? '',
    slogan: c.slogan ?? '',
    taxCode: c.taxCode ?? '',
    address: c.address ?? '',
    hotline: c.hotline ?? '',
    website: c.website ?? '',
    receiptFooter: c.receiptFooter ?? '',
  };
}

const max = (value: string, length: number, label: string) =>
  text(value).length > length ? `${label} tối đa ${length} kí tự` : null;
const pattern = (value: string, regex: RegExp, message: string) =>
  text(value) === '' || regex.test(text(value)) ? null : message;

/** Kiểm từng ô như CompanyInfoView; rỗng là hợp lệ. */
export function validateCompany(value: CompanyFormValue): FieldErrors {
  const checks: [CompanyField, string | null][] = [
    [
      'name',
      text(value.name) === ''
        ? 'Tên doanh nghiệp không được để trống'
        : max(value.name, 100, 'Tên doanh nghiệp'),
    ],
    ['slogan', max(value.slogan, 150, 'Khẩu hiệu')],
    [
      'taxCode',
      pattern(value.taxCode, TAX_CODE, 'Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số'),
    ],
    [
      'hotline',
      pattern(
        value.hotline,
        HOTLINE,
        'Hotline chỉ gồm chữ số, dấu cách, dấu chấm, gạch nối (4-20 kí tự)',
      ),
    ],
    ['address', max(value.address, 255, 'Địa chỉ')],
    ['website', pattern(value.website, WEBSITE, 'Website không hợp lệ, ví dụ omegabook.vn')],
    ['receiptFooter', max(value.receiptFooter, 200, 'Lời chào')],
  ];
  const errors: FieldErrors = {};
  for (const [key, message] of checks) {
    if (message) {
      errors[key] = message;
    }
  }
  return errors;
}

/** Thông tin đang gõ đã chuẩn hoá (CompanyInfoView.edited): ô trống là `null`. */
export function editedCompany(value: CompanyFormValue): CompanyInfoRequest {
  const request: CompanyInfoRequest = { name: text(value.name) };
  for (const key of COMPANY_FIELDS) {
    if (key !== 'name') {
      const v = textOrNull(value[key]);
      if (v !== null) {
        request[key] = v;
      }
    }
  }
  return request;
}

/** Có thay đổi so với bản đã lưu (so sau khi chuẩn hoá như máy quầy). */
export function companyDirty(saved: CompanyInfoDto | null, value: CompanyFormValue): boolean {
  if (!saved) {
    return false;
  }
  const a = editedCompany(companyFormOf(saved));
  const b = editedCompany(value);
  return COMPANY_FIELDS.some((key) => (a[key] ?? null) !== (b[key] ?? null));
}

/** Gửi lên máy chủ: ô trống gửi `null` rõ ràng (như CompanyInfoRequest của máy quầy). */
export function companyRequest(value: CompanyFormValue): CompanyInfoRequest {
  const edited = editedCompany(value);
  const request = { name: edited.name } as Record<string, string | null>;
  for (const key of COMPANY_FIELDS) {
    if (key !== 'name') {
      request[key] = edited[key] ?? null;
    }
  }
  return request as unknown as CompanyInfoRequest;
}

const blank = (v: string | null | undefined) => v === null || v === undefined || v.trim() === '';

/** Đầu, cuối phiếu in (Letterhead của omega-book-documents): dòng nào trống thì không in. */
export interface Letterhead {
  readonly name: string;
  readonly heading: string;
  readonly slogan: string | null;
  readonly legalLine: string | null;
  readonly address: string | null;
  readonly hotlineLine: string | null;
  readonly footer: string | null;
}

export function letterhead(company: CompanyInfoRequest | CompanyInfoDto): Letterhead {
  const name = blank(company.name) ? DEFAULT_COMPANY.name : company.name!.trim();
  const legal: string[] = [];
  if (!blank(company.taxCode)) {
    legal.push(`MST: ${company.taxCode!.trim()}`);
  }
  if (!blank(company.website)) {
    legal.push(company.website!.trim());
  }
  return {
    name,
    heading: name.toLocaleUpperCase('vi'),
    slogan: blank(company.slogan) ? null : `"${company.slogan!.trim()}"`,
    legalLine: legal.length > 0 ? legal.join('  ·  ') : null,
    address: blank(company.address) ? null : company.address!.trim(),
    hotlineLine: blank(company.hotline)
      ? null
      : `Tổng đài góp ý/khiếu nại: ${company.hotline!.trim()}`,
    footer: blank(company.receiptFooter) ? null : company.receiptFooter!.trim(),
  };
}

/** Dòng trạng thái của biểu mẫu: "Đang tải…", "Có thay đổi chưa lưu", "Đã lưu". */
export function companyStatus(loading: boolean, dirty: boolean): string {
  return loading ? 'Đang tải…' : dirty ? 'Có thay đổi chưa lưu' : 'Đã lưu';
}
