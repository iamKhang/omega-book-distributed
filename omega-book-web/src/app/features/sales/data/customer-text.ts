import type {
  AgeGroup,
  CustomerDto,
  CustomerRank,
  CustomerSearchParams,
  Gender,
  TableExportRequest,
} from '../../../core/api/model';
import { formatDate, formatNumber } from '../../../shared/pipes/format';
import { CUSTOMER_RANKS, GENDERS, labelOf } from '../../../shared/utils/catalog-labels';

/** Bộ lọc của màn hình Khách hàng (CustomersView): giới tính, hạng, độ tuổi. */
export interface CustomerFilters {
  readonly gender: Gender | null;
  readonly rank: CustomerRank | null;
  readonly ageGroup: AgeGroup | null;
}

export const NO_CUSTOMER_FILTERS: CustomerFilters = { gender: null, rank: null, ageGroup: null };

/**
 * Tham số tìm khách hàng. Máy chủ có hai hàm cùng đường dẫn (tra theo số điện thoại và tìm), nên
 * OpenAPI ghi `phone` là bắt buộc; tìm thì không gửi `phone`.
 */
export function customerParams(
  text: string | null,
  filters: CustomerFilters,
  page: number,
  size: number,
): CustomerSearchParams {
  const params: Omit<CustomerSearchParams, 'phone'> = { page, size };
  if (text) params.search = text;
  if (filters.gender) params.gender = filters.gender;
  if (filters.rank) params.rank = filters.rank;
  if (filters.ageGroup) params.ageGroup = filters.ageGroup;
  return params as CustomerSearchParams;
}

export function rankLabel(rank: CustomerRank | null | undefined): string {
  return labelOf(CUSTOMER_RANKS, rank);
}

export function rankTone(
  rank: CustomerRank | null | undefined,
): 'secondary' | 'info' | 'warn' | 'contrast' {
  switch (rank) {
    case 'SILVER':
      return 'info';
    case 'GOLD':
      return 'warn';
    case 'DIAMOND':
      return 'contrast';
    default:
      return 'secondary';
  }
}

export function nextRank(rank: CustomerRank | null | undefined) {
  const index = CUSTOMER_RANKS.findIndex((r) => r.value === (rank ?? 'NOTHING'));
  return index >= 0 && index + 1 < CUSTOMER_RANKS.length ? CUSTOMER_RANKS[index + 1] : null;
}

/** Tiến độ tới hạng sau (0..1), `null` nếu đã ở hạng cao nhất. */
export function rankProgress(customer: CustomerDto): number | null {
  const next = nextRank(customer.rank);
  if (!next) {
    return null;
  }
  const from = CUSTOMER_RANKS.find((r) => r.value === (customer.rank ?? 'NOTHING'))!.minScore;
  const progress = (customer.score - from) / (next.minScore - from);
  return Math.max(0, Math.min(1, progress));
}

export function toNextRank(customer: CustomerDto): string {
  const next = nextRank(customer.rank);
  return next
    ? `Còn ${formatNumber(Math.max(0, next.minScore - customer.score))} điểm để lên hạng ${next.label}`
    : 'Đã ở hạng cao nhất.';
}

/** "01/02/1990 · 35 tuổi". */
export function birthdayText(date: string | null | undefined, today = new Date()): string {
  if (!date) {
    return '';
  }
  const [y, m, d] = date.split('-').map(Number);
  let age = today.getFullYear() - y;
  if (today.getMonth() + 1 < m || (today.getMonth() + 1 === m && today.getDate() < d)) {
    age--;
  }
  return `${formatDate(date, 'date')} · ${age} tuổi`;
}

export function genderLabel(gender: Gender | null | undefined): string {
  return labelOf(GENDERS, gender);
}

/** Bảng Excel "Danh sách khách hàng" (CustomersView.excelTable). */
export function customerTable(customers: readonly CustomerDto[]): TableExportRequest {
  return {
    title: 'Danh sách khách hàng',
    fileName: 'DanhSachKhachHang.xlsx',
    columns: [
      { name: 'Mã khách hàng' },
      { name: 'Tên' },
      { name: 'Điểm tích lũy', format: 'INTEGER' },
      { name: 'Giới tính' },
      { name: 'Ngày sinh', format: 'DATE' },
      { name: 'Số điện thoại' },
      { name: 'Hạng' },
      { name: 'Địa chỉ' },
    ],
    rows: customers.map((c) => [
      c.customerId,
      c.name,
      c.score,
      genderLabel(c.gender),
      c.dateOfBirth ?? null,
      c.phoneNumber,
      rankLabel(c.rank),
      c.address ?? null,
    ]),
  };
}
