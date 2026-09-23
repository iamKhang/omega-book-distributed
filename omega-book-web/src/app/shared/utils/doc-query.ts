/**
 * Bộ lọc chung của danh sách chứng từ Nhập hàng và Kho (DocFilters của máy quầy): trạng thái, nhà
 * cung cấp, cửa hàng, khoảng ngày `yyyy-MM-dd`. Giá trị là chuỗi nên PagedList so được bằng `===`.
 */
export interface DocFilterValue {
  readonly status: string | null;
  readonly supplierId: string | null;
  readonly storeId: string | null;
  readonly from: string | null;
  readonly to: string | null;
}

export const NO_DOC_FILTERS: DocFilterValue = {
  status: null,
  supplierId: null,
  storeId: null,
  from: null,
  to: null,
};

/** Tham số tìm gửi máy chủ (`q`, `status`, `supplierId`, `storeId`, `from`, `to`, trang). */
export function docParams(
  text: string | null,
  filters: DocFilterValue,
  page: number,
  size: number,
): {
  q?: string;
  status?: string;
  supplierId?: string;
  storeId?: string;
  from?: string;
  to?: string;
  page: number;
  size: number;
} {
  const params: ReturnType<typeof docParams> = { page, size };
  const q = (text ?? '').trim();
  if (q) params.q = q;
  if (filters.status) params.status = filters.status;
  if (filters.supplierId) params.supplierId = filters.supplierId;
  if (filters.storeId) params.storeId = filters.storeId;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}
