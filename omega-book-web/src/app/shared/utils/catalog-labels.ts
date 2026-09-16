import type {
  AgeGroup,
  BookCategory,
  BookOrigin,
  CustomerRank,
  Gender,
  ProductKind,
  StationeryType,
} from '../../core/api/model';

/**
 * Tên hiển thị của các enum danh mục (displayName() của enum Java trong omega-book-common), theo
 * đúng thứ tự khai báo để ô chọn có cùng thứ tự với máy quầy.
 */
export interface Choice<V> {
  readonly label: string;
  readonly value: V;
}

export const PRODUCT_KINDS: Choice<ProductKind>[] = [
  { label: 'Sách', value: 'BOOK' },
  { label: 'Văn phòng phẩm', value: 'STATIONERY' },
];

export const BOOK_CATEGORIES: Choice<BookCategory>[] = [
  { label: 'Văn học', value: 'LITERATURE' },
  { label: 'Kinh tế', value: 'ECONOMICS' },
  { label: 'Tâm lý - kỹ năng sống', value: 'PSYCHOLOGY' },
  { label: 'Thiếu nhi', value: 'CHILDRENS_BOOK' },
  { label: 'Nuôi dạy con', value: 'PARENTING' },
  { label: 'Tiểu sử - hồi ký', value: 'BIOGRAPHY' },
  { label: 'Sách giáo khoa - tham khảo', value: 'TEXTBOOK_REFERENCE' },
  { label: 'Sách học ngoại ngữ', value: 'LANGUAGE_LEARNING' },
];

export const STATIONERY_TYPES: Choice<StationeryType>[] = [
  { label: 'Bút - viết', value: 'PEN' },
  { label: 'Dụng cụ học sinh', value: 'SCHOOL_SUPPLIES' },
  { label: 'Dụng cụ văn phòng', value: 'OFFICE_SUPPLIES' },
  { label: 'Dụng cụ vẽ', value: 'DRAWING_TOOLS' },
  { label: 'Sản phẩm về giấy', value: 'PAPER_PRODUCTS' },
  { label: 'Sản phẩm khác', value: 'OTHER_PRODUCTS' },
];

export const BOOK_ORIGINS: Choice<BookOrigin>[] = [
  { label: 'Trong nước', value: 'LOCAL' },
  { label: 'Ngoài nước', value: 'FOREIGN' },
];

export const GENDERS: Choice<Gender>[] = [
  { label: 'Nam', value: 'MALE' },
  { label: 'Nữ', value: 'FEMALE' },
];

/** Hạng thành viên và điểm tối thiểu (CustomerRank.minScore). */
export const CUSTOMER_RANKS: (Choice<CustomerRank> & { readonly minScore: number })[] = [
  { label: 'Không', value: 'NOTHING', minScore: 0 },
  { label: 'Bạc', value: 'SILVER', minScore: 1_000 },
  { label: 'Vàng', value: 'GOLD', minScore: 10_000 },
  { label: 'Kim cương', value: 'DIAMOND', minScore: 30_000 },
];

export const AGE_GROUPS: Choice<AgeGroup>[] = [
  { label: 'Dưới 18 tuổi', value: 'UNDER_18' },
  { label: 'Từ 18 đến 40 tuổi', value: 'FROM_18_TO_40' },
  { label: 'Trên 40 tuổi', value: 'OVER_40' },
];

/** Tên hiển thị của một giá trị enum, rỗng nếu không có. */
export function labelOf<V>(choices: Choice<V>[], value: V | null | undefined): string {
  return choices.find((choice) => choice.value === value)?.label ?? '';
}
