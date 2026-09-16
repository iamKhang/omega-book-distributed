import type { ProductDto } from '../../../core/api/model';
import {
  emptyProductForm,
  productForm,
  productRequest,
  publishYearError,
  validateProduct,
} from './product-form';

describe('product-form (kiểm tra như ProductEditor)', () => {
  it('sách mới trống: lỗi đúng lời nhắn dưới từng ô của phần sách', () => {
    const errors = validateProduct(emptyProductForm('BOOK'), 2026);
    expect(errors).toEqual({
      name: 'Tên sản phẩm không được rỗng',
      price: 'Giá bán phải là số lớn hơn 0 (VD: 86000). Sách nhập đúng giá bìa',
      vat: 'VAT phải là số từ 0 đến 100 (VD: 5, 10)',
      'book.author': 'Tác giả sách không được rỗng',
      'book.publisher': 'Nhà xuất bản sách không được rỗng',
      'book.publishYear': 'Năm xuất bản phải là số từ 1900 đến 2026',
      'book.pageQuantity': 'Số trang sách phải là số nguyên lớn hơn 0',
      'book.language': 'Ngôn ngữ sách không được rỗng',
    });
    expect(publishYearError('2027', 2026)).toBe('Năm xuất bản phải là số từ 1900 đến 2026');
  });

  it('văn phòng phẩm: chưa chọn thương hiệu, ISBN sai', () => {
    const form = {
      ...emptyProductForm('STATIONERY'),
      name: 'Bút',
      price: '5000',
      vat: '8',
      isbn: '123',
      color: 'Xanh',
      material: 'Nhựa',
      weight: '10,5',
      madeIn: 'Việt Nam',
    };
    expect(validateProduct(form, 2026)).toEqual({
      isbn: 'ISBN phải có 10 hoặc 13 chữ số (đang có 3)',
      'stationery.brandId': 'Chưa chọn thương hiệu (thêm thương hiệu ở mục "Quản lí thương hiệu")',
    });
    const request = productRequest({ ...form, isbn: '', brandId: 'TH0001' });
    expect(request).toEqual({
      name: 'Bút',
      kind: 'STATIONERY',
      price: 5000,
      vat: 8,
      isbn: undefined,
      barcode: undefined,
      stationery: {
        color: 'Xanh',
        weight: 10.5,
        material: 'Nhựa',
        origin: 'Việt Nam',
        type: 'PEN',
        brandId: 'TH0001',
      },
    });
  });

  it('điền từ sản phẩm có sẵn rồi gửi lại đúng như cũ', () => {
    const product: ProductDto = {
      productId: 'SP1',
      kind: 'BOOK',
      name: 'Mắt biếc',
      price: 120000,
      vat: 5,
      costPrice: 0,
      hasImage: false,
      inventory: 0,
      storeInventory: 0,
      isbn: '9786040000019',
      book: {
        author: 'Nguyễn Nhật Ánh',
        publisher: 'NXB Trẻ',
        publishYear: 2020,
        pageQuantity: 220,
        hardCover: true,
        language: 'Tiếng Việt',
        origin: 'LOCAL',
        category: 'LITERATURE',
      },
    };
    const form = productForm(product);
    expect(form.vat).toBe('5');
    expect(validateProduct(form, 2026)).toEqual({});
    expect(productRequest(form).book).toEqual({
      ...product.book,
      description: undefined,
      translator: undefined,
    });
  });
});
