import type { ProductDto } from '../../core/api/model';
import { LineDraft, effectiveCost, lineAmount, stockLines } from './line-draft';

const book: ProductDto = {
  productId: 'SP11020001',
  name: 'Sách có khuyến mãi',
  kind: 'BOOK',
  price: 100000,
  costPrice: 65000,
  hasImage: false,
  inventory: 10,
  storeInventory: 10,
  vat: 0,
};

describe('LineDraft', () => {
  it('thêm theo mã: trùng sản phẩm và loại hàng thì cộng dồn, chọn dòng vừa thêm', () => {
    const draft = new LineDraft();
    draft.addProduct(book);
    draft.addProduct(book, 2);
    expect(draft.rows()).toHaveLength(1);
    expect(draft.rows()[0].quantity).toBe(3);
    expect(draft.selected()).toBe(draft.rows()[0].key);
    expect(draft.totalText(false)).toBe('1 sản phẩm, 3 cái');
  });

  it('khác loại hàng (lấy từ) là dòng riêng; loại mặc định của bảng xuất huỷ là hàng lỗi', () => {
    const draft = new LineDraft({ defaultBucket: 'DAMAGED' });
    const first = draft.addProduct(book);
    expect(first.bucket).toBe('DAMAGED');
    draft.add({
      productId: 'SP11020001',
      name: 'x',
      kind: 'BOOK',
      price: 1,
      quantity: 1,
      bucket: 'SELLABLE',
    });
    expect(draft.rows()).toHaveLength(2);
    expect(stockLines(draft.rows(), true)).toEqual([
      { productId: 'SP11020001', quantity: 1, bucket: 'DAMAGED' },
      { productId: 'SP11020001', quantity: 1, bucket: 'SELLABLE' },
    ]);
    expect(stockLines(draft.rows(), false)[0]).toEqual({ productId: 'SP11020001', quantity: 1 });
  });

  it('bỏ dòng đang chọn rồi chọn dòng kế tiếp', () => {
    const draft = new LineDraft();
    const a = draft.add({ productId: 'A', name: 'A', kind: null, price: 0, quantity: 1 });
    const b = draft.add({ productId: 'B', name: 'B', kind: null, price: 0, quantity: 1 });
    draft.selected.set(a.key);
    draft.remove();
    expect(draft.rows().map((r) => r.productId)).toEqual(['B']);
    expect(draft.selected()).toBe(b.key);
    draft.remove();
    expect(draft.selected()).toBeNull();
    draft.remove();
    expect(draft.rows()).toEqual([]);
  });

  it('chiết khấu và giá nhập loại trừ nhau; ngoài khoảng thì từ chối', () => {
    const draft = new LineDraft();
    const row = draft.addProduct(book);
    expect(draft.setDiscount(row.key, 30)).toBe(true);
    expect(draft.rows()[0]).toMatchObject({ discount: 30, unitCost: null });
    expect(effectiveCost(draft.rows()[0])).toBe(70000);
    expect(draft.setUnitCost(row.key, 60000)).toBe(true);
    expect(draft.rows()[0]).toMatchObject({ discount: null, unitCost: 60000 });
    expect(draft.setDiscount(row.key, 101)).toBe(false);
    expect(draft.setUnitCost(row.key, -1)).toBe(false);
    expect(draft.totalText(true)).toContain('Tổng tiền dự kiến: 60.000');
  });

  it('giá nhập theo chiết khấu làm tròn tới đồng (nửa lên)', () => {
    expect(effectiveCost({ price: 12345, discount: 10, unitCost: null })).toBe(11111);
    expect(effectiveCost({ price: 15, discount: 50, unitCost: null })).toBe(8);
    expect(effectiveCost({ price: 1000, discount: null, unitCost: null })).toBeNull();
    const draft = new LineDraft();
    const row = draft.add({ productId: 'A', name: 'A', kind: null, price: 0, quantity: 2 });
    expect(lineAmount(draft.rows()[0])).toBeNull();
    draft.setUnitCost(row.key, 5000);
    expect(draft.total()).toBe(10000);
  });

  it('kiểm tra: chưa có dòng, số lượng không dương', () => {
    const draft = new LineDraft();
    expect(draft.validate()).toBe('Chưa có sản phẩm nào');
    const row = draft.addProduct(book);
    draft.setQuantity(row.key, 0);
    expect(draft.validate()).toBe('Số lượng của SP11020001 phải lớn hơn 0');
    draft.setQuantity(row.key, 2);
    expect(draft.validate()).toBeNull();
  });

  it('gọi onAdded cho dòng mới (giá mặc định), không gọi khi cộng dồn', () => {
    const onAdded = vi.fn(() => ({ discount: 25 }));
    const draft = new LineDraft({ onAdded });
    draft.addProduct(book);
    draft.addProduct(book);
    expect(onAdded).toHaveBeenCalledTimes(1);
    expect(draft.rows()[0].discount).toBe(25);
    expect(draft.contains('SP11020001')).toBe(true);
    draft.setAll([
      { productId: 'X', name: 'X', kind: 'BOOK', price: 10, quantity: 1, unitCost: 5 },
    ]);
    expect(draft.rows().map((r) => r.productId)).toEqual(['X']);
    expect(draft.selected()).toBeNull();
  });
});
