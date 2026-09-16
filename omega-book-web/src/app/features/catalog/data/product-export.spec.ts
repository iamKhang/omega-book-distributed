import type { ProductDto } from '../../../core/api/model';
import { exportFileName, productTable } from './product-export';

const book: ProductDto = {
  productId: 'SP1',
  kind: 'BOOK',
  name: 'Mắt biếc',
  price: 100,
  vat: 5,
  costPrice: 80,
  hasImage: false,
  inventory: 3,
  storeInventory: 1,
  book: {
    author: 'A',
    publisher: 'P',
    publishYear: 2020,
    pageQuantity: 10,
    hardCover: false,
    language: 'Tiếng Việt',
    origin: 'LOCAL',
    category: 'LITERATURE',
  },
};
const pen: ProductDto = {
  ...book,
  productId: 'SP2',
  kind: 'STATIONERY',
  name: 'Bút',
  book: undefined,
  stationery: {
    type: 'PEN',
    brandId: 'TH0001',
    brandName: 'Thiên Long',
    color: 'Xanh',
    material: 'Nhựa',
    origin: 'VN',
    weight: 5,
  },
};

describe('productTable (như ProductExcel)', () => {
  it('tất cả sản phẩm: loại và danh mục', () => {
    const table = productTable([book, pen], null, null);
    expect(table.title).toBe('Danh sách sản phẩm');
    expect(table.fileName).toBe('DanhSachSanPham.xlsx');
    expect(table.rows).toEqual([
      ['SP1', 'Mắt biếc', 80, 5, 100, 3, 'Sách', 'Văn học'],
      ['SP2', 'Bút', 80, 5, 100, 3, 'Văn phòng phẩm', 'Bút - viết'],
    ]);
  });

  it('sách theo thể loại, văn phòng phẩm có STT', () => {
    const books = productTable([book, pen], 'BOOK', 'LITERATURE');
    expect(books.title).toBe('Danh sách sách - Văn học');
    expect(books.rows).toHaveLength(1);
    expect(books.rows[0][11]).toBe('Bìa mềm');
    expect(books.rows[0][14]).toBe('Trong nước');
    const items = productTable([book, pen], 'STATIONERY', null);
    expect(items.title).toBe('Danh sách văn phòng phẩm');
    expect(items.rows).toEqual([
      [1, 'SP2', 'Bút', 80, 5, 100, 3, 'Bút - viết', 'Xanh', 'VN', 5, 'Nhựa', 'Thiên Long'],
    ]);
    expect(exportFileName('STATIONERY')).toBe('DanhSachVanPhongPham.xlsx');
  });
});
