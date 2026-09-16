import type {
  BookCategory,
  ProductDto,
  ProductKind,
  StationeryType,
  TableExportRequest,
} from '../../../core/api/model';
import {
  BOOK_CATEGORIES,
  BOOK_ORIGINS,
  PRODUCT_KINDS,
  STATIONERY_TYPES,
  labelOf,
} from '../../../shared/utils/catalog-labels';
import { categoryOf } from './product-search';

/**
 * Bảng Excel của danh sách sản phẩm (ProductExcel và ProductExport của máy quầy): cùng tiêu đề, cột
 * và tên file; máy chủ dựng file theo mẫu chung.
 */
export function exportFileName(kind: ProductKind | null): string {
  return kind === null
    ? 'DanhSachSanPham.xlsx'
    : kind === 'BOOK'
      ? 'DanhSachSach.xlsx'
      : 'DanhSachVanPhongPham.xlsx';
}

const MONEY = 'MONEY' as const;
const DECIMAL = 'DECIMAL' as const;
const INTEGER = 'INTEGER' as const;

export function productTable(
  products: readonly ProductDto[],
  kind: ProductKind | null,
  category: BookCategory | StationeryType | null,
): TableExportRequest {
  const fileName = exportFileName(kind);
  if (kind === 'BOOK') {
    const label = labelOf(BOOK_CATEGORIES, category as BookCategory);
    return {
      title: 'Danh sách sách' + (label ? ` - ${label}` : ''),
      fileName,
      columns: [
        { name: 'Mã sản phẩm' },
        { name: 'Tên' },
        { name: 'Giá vốn', format: MONEY },
        { name: 'VAT (%)', format: DECIMAL },
        { name: 'Giá bán', format: MONEY },
        { name: 'Tồn toàn chuỗi', format: INTEGER },
        { name: 'Thể loại' },
        { name: 'Tác giả' },
        { name: 'Nhà xuất bản' },
        { name: 'Dịch giả' },
        { name: 'Năm xuất bản', format: INTEGER },
        { name: 'Loại bìa' },
        { name: 'Số trang', format: INTEGER },
        { name: 'Ngôn ngữ' },
        { name: 'Nguồn gốc' },
        { name: 'Tóm tắt' },
      ],
      rows: products
        .filter((p) => p.kind === 'BOOK' && p.book)
        .map((p) => {
          const book = p.book!;
          return [
            p.productId,
            p.name,
            p.costPrice,
            p.vat,
            p.price,
            p.inventory,
            labelOf(BOOK_CATEGORIES, book.category),
            book.author,
            book.publisher,
            book.translator ?? null,
            book.publishYear,
            book.hardCover ? 'Bìa cứng' : 'Bìa mềm',
            book.pageQuantity,
            book.language,
            labelOf(BOOK_ORIGINS, book.origin),
            book.description ?? null,
          ];
        }),
    };
  }
  if (kind === 'STATIONERY') {
    const label = labelOf(STATIONERY_TYPES, category as StationeryType);
    const items = products.filter((p) => p.kind === 'STATIONERY' && p.stationery);
    return {
      title: 'Danh sách văn phòng phẩm' + (label ? ` - ${label}` : ''),
      fileName,
      columns: [
        { name: 'STT', format: INTEGER },
        { name: 'Mã sản phẩm' },
        { name: 'Tên' },
        { name: 'Giá vốn', format: MONEY },
        { name: 'VAT (%)', format: DECIMAL },
        { name: 'Giá bán', format: MONEY },
        { name: 'Tồn toàn chuỗi', format: INTEGER },
        { name: 'Loại' },
        { name: 'Màu sắc' },
        { name: 'Xuất xứ' },
        { name: 'Trọng lượng (g)', format: DECIMAL },
        { name: 'Chất liệu' },
        { name: 'Thương hiệu' },
      ],
      rows: items.map((p, i) => {
        const item = p.stationery!;
        return [
          i + 1,
          p.productId,
          p.name,
          p.costPrice,
          p.vat,
          p.price,
          p.inventory,
          labelOf(STATIONERY_TYPES, item.type),
          item.color,
          item.origin,
          item.weight,
          item.material,
          item.brandName ?? null,
        ];
      }),
    };
  }
  return {
    title: 'Danh sách sản phẩm',
    fileName,
    columns: [
      { name: 'Mã sản phẩm' },
      { name: 'Tên' },
      { name: 'Giá vốn', format: MONEY },
      { name: 'VAT (%)', format: DECIMAL },
      { name: 'Giá bán', format: MONEY },
      { name: 'Tồn toàn chuỗi', format: INTEGER },
      { name: 'Loại' },
      { name: 'Danh mục' },
    ],
    rows: products.map((p) => [
      p.productId,
      p.name,
      p.costPrice,
      p.vat,
      p.price,
      p.inventory,
      labelOf(PRODUCT_KINDS, p.kind),
      categoryOf(p) || null,
    ]),
  };
}
