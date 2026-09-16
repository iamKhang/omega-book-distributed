import {
  NO_PRODUCT_FILTERS,
  categoriesOf,
  categoryOf,
  isCode,
  productParams,
} from './product-search';

describe('product-search (như ProductSearch của máy quầy)', () => {
  it('nhận ra mã sản phẩm, ISBN, mã vạch', () => {
    expect(isCode('SP1102')).toBe(true);
    expect(isCode('sp')).toBe(true);
    expect(isCode('978-604-1-23456-7')).toBe(true);
    expect(isCode('ISBN 0306406152'.replace(' ', ''))).toBe(true);
    expect(isCode('8934974178637')).toBe(true);
    expect(isCode('1234567')).toBe(false);
    expect(isCode('Bút bi')).toBe(false);
    expect(isCode('  ')).toBe(false);
  });

  it('đổi ô tìm và bộ lọc thành tham số máy chủ', () => {
    expect(productParams('SP11', NO_PRODUCT_FILTERS)).toEqual({ id: 'SP11' });
    expect(productParams(' sách ', NO_PRODUCT_FILTERS)).toEqual({ name: 'sách' });
    expect(
      productParams(null, {
        kind: 'BOOK',
        category: 'LITERATURE',
        brandId: 'TH0001',
        outOfStock: true,
      }),
    ).toEqual({ kind: 'BOOK', bookCategory: 'LITERATURE', brandId: 'TH0001', outOfStock: true });
    // danh mục không khớp loại thì bỏ qua
    expect(
      productParams(null, { ...NO_PRODUCT_FILTERS, kind: 'STATIONERY', category: 'LITERATURE' }),
    ).toEqual({ kind: 'STATIONERY' });
  });

  it('danh mục theo loại, tên danh mục của sản phẩm', () => {
    expect(categoriesOf(null)).toEqual([]);
    expect(categoriesOf('BOOK')[0].label).toBe('Văn học');
    expect(categoriesOf('STATIONERY')[0].label).toBe('Bút - viết');
    expect(
      categoryOf({
        costPrice: 0,
        price: 1,
        vat: 0,
        hasImage: false,
        inventory: 0,
        storeInventory: 0,
        stationery: {
          type: 'PEN',
          brandId: 'TH0001',
          color: 'x',
          material: 'x',
          origin: 'x',
          weight: 1,
        },
      }),
    ).toBe('Bút - viết');
  });
});
