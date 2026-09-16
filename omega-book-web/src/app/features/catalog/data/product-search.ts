import type {
  BookCategory,
  ProductDto,
  ProductKind,
  ProductSearchParams,
  StationeryType,
} from '../../../core/api/model';
import {
  BOOK_CATEGORIES,
  Choice,
  STATIONERY_TYPES,
  labelOf,
} from '../../../shared/utils/catalog-labels';

/** Bộ lọc của màn hình Sản phẩm: loại, danh mục (theo loại), thương hiệu, hết hàng ở cửa hàng. */
export interface ProductFilters {
  readonly kind: ProductKind | null;
  readonly category: BookCategory | StationeryType | null;
  readonly brandId: string | null;
  readonly outOfStock: boolean;
}

export const NO_PRODUCT_FILTERS: ProductFilters = {
  kind: null,
  category: null,
  brandId: null,
  outOfStock: false,
};

const PRODUCT_ID = /^SP\d*$/i;
const CODE = /^(ISBN(1[03])?:?)?[0-9\s-]*[0-9X]$/i;

/**
 * Chữ tìm trông như mã (như ProductSearch.isCode của máy quầy): bắt đầu bằng SP, hoặc toàn chữ
 * số/gạch với ít nhất 8 chữ số (ISBN, mã vạch) thì tìm theo mã; còn lại tìm theo tên.
 */
export function isCode(text: string | null | undefined): boolean {
  const value = (text ?? '').trim();
  if (value === '') {
    return false;
  }
  if (PRODUCT_ID.test(value)) {
    return true;
  }
  return CODE.test(value) && (value.match(/\d/g)?.length ?? 0) >= 8;
}

/** Tham số tìm sản phẩm của máy chủ từ ô tìm và bộ lọc (ProductSearch.query). */
export function productParams(
  text: string | null,
  filters: ProductFilters,
): Omit<ProductSearchParams, 'page' | 'size'> {
  const value = text?.trim() || null;
  const params: Omit<ProductSearchParams, 'page' | 'size'> = {};
  if (value) {
    if (isCode(value)) {
      params.id = value;
    } else {
      params.name = value;
    }
  }
  if (filters.kind) {
    params.kind = filters.kind;
  }
  if (filters.kind === 'BOOK' && BOOK_CATEGORIES.some((c) => c.value === filters.category)) {
    params.bookCategory = filters.category as BookCategory;
  }
  if (filters.kind === 'STATIONERY' && STATIONERY_TYPES.some((c) => c.value === filters.category)) {
    params.stationeryType = filters.category as StationeryType;
  }
  if (filters.brandId) {
    params.brandId = filters.brandId;
  }
  if (filters.outOfStock) {
    params.outOfStock = true;
  }
  return params;
}

/** Danh mục theo loại: thể loại sách, loại văn phòng phẩm; chưa chọn loại thì không có. */
export function categoriesOf(
  kind: ProductKind | null | undefined,
): readonly Choice<BookCategory | StationeryType>[] {
  return kind === 'BOOK' ? BOOK_CATEGORIES : kind === 'STATIONERY' ? STATIONERY_TYPES : [];
}

/** Tên danh mục (thể loại sách hoặc loại văn phòng phẩm) của sản phẩm. */
export function categoryOf(product: ProductDto): string {
  if (product.book?.category) {
    return labelOf(BOOK_CATEGORIES, product.book.category);
  }
  if (product.stationery?.type) {
    return labelOf(STATIONERY_TYPES, product.stationery.type);
  }
  return '';
}
