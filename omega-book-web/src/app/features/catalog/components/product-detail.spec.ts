import { productSections } from './product-detail';

describe('productSections', () => {
  it('văn phòng phẩm: mã rỗng hiện sau, thương hiệu theo danh sách, trọng lượng gam', () => {
    const sections = productSections(
      {
        productId: 'SP2',
        kind: 'STATIONERY',
        price: 1,
        vat: 0,
        costPrice: 0,
        hasImage: false,
        inventory: 0,
        storeInventory: 0,
        stationery: {
          type: 'PEN',
          brandId: 'TH0001',
          color: 'Xanh',
          material: 'Nhựa',
          origin: 'VN',
          weight: 10.5,
        },
      },
      [{ brandId: 'TH0001', name: 'Thiên Long' }],
    );
    expect(sections.map((s) => s.title)).toEqual(['Mã', 'Chi tiết văn phòng phẩm']);
    expect(sections[0].fields[1]).toEqual({ label: 'ISBN', value: undefined });
    expect(sections[1].fields[0].value).toBe('Thiên Long');
    expect(sections[1].fields[4].value).toBe('10.5 g');
  });
});
