import type {
  BookCategory,
  BookOrigin,
  ProductDto,
  ProductKind,
  ProductRequest,
  StationeryType,
} from '../../../core/api/model';
import { decimal, integer, plain, text, textOrNull } from '../../../shared/utils/inputs';
import { barcodeError, isbnError } from '../../../shared/utils/product-codes';

/**
 * Biểu mẫu thêm, sửa sản phẩm (ProductEditor của máy quầy): giá trị như người dùng gõ, kiểm tra
 * với đúng lời nhắn của máy quầy (bản Swing), khoá lỗi trùng tên trường máy chủ trả về
 * (`book.author`, `stationery.brandId`...) để lỗi của máy chủ hiện đúng dưới ô.
 */
export interface ProductForm {
  kind: ProductKind;
  name: string;
  isbn: string;
  barcode: string;
  price: string;
  vat: string;
  author: string;
  publisher: string;
  publishYear: string;
  pages: string;
  language: string;
  translator: string;
  origin: BookOrigin | null;
  category: BookCategory | null;
  hardCover: boolean;
  description: string;
  type: StationeryType | null;
  brandId: string | null;
  color: string;
  material: string;
  weight: string;
  madeIn: string;
}

export type ProductErrors = Partial<Record<string, string>>;

export function emptyProductForm(kind: ProductKind): ProductForm {
  return {
    kind,
    name: '',
    isbn: '',
    barcode: '',
    price: '',
    vat: '',
    author: '',
    publisher: '',
    publishYear: '',
    pages: '',
    language: '',
    translator: '',
    origin: 'LOCAL',
    category: 'LITERATURE',
    hardCover: false,
    description: '',
    type: 'PEN',
    brandId: null,
    color: '',
    material: '',
    weight: '',
    madeIn: '',
  };
}

/** Điền biểu mẫu từ sản phẩm đã có. */
export function productForm(product: ProductDto): ProductForm {
  const form = emptyProductForm(product.kind ?? 'BOOK');
  form.name = product.name ?? '';
  form.isbn = product.isbn ?? '';
  form.barcode = product.barcode ?? '';
  form.price = plain(product.price);
  form.vat = plain(product.vat);
  const book = product.book;
  if (book) {
    form.author = book.author ?? '';
    form.publisher = book.publisher ?? '';
    form.publishYear = book.publishYear ? String(book.publishYear) : '';
    form.pages = book.pageQuantity ? String(book.pageQuantity) : '';
    form.language = book.language ?? '';
    form.translator = book.translator ?? '';
    form.description = book.description ?? '';
    form.origin = book.origin ?? 'LOCAL';
    form.category = book.category ?? 'LITERATURE';
    form.hardCover = !!book.hardCover;
  }
  const item = product.stationery;
  if (item) {
    form.type = item.type ?? 'PEN';
    form.brandId = item.brandId ?? null;
    form.color = item.color ?? '';
    form.material = item.material ?? '';
    form.weight = item.weight ? plain(item.weight) : '';
    form.madeIn = item.origin ?? '';
  }
  return form;
}

// ---------------------------------------------------------------- kiểm tra (giống bản Swing)

export function nameError(value: string): string | null {
  const name = value.trim();
  if (name === '') {
    return 'Tên sản phẩm không được rỗng';
  }
  return name.length > 500 ? 'Tên sản phẩm tối đa 500 kí tự' : null;
}

export function priceError(value: string): string | null {
  const price = decimal(value);
  return price === null || !(price > 0)
    ? 'Giá bán phải là số lớn hơn 0 (VD: 86000). Sách nhập đúng giá bìa'
    : null;
}

export function vatError(value: string): string | null {
  const vat = decimal(value);
  return vat === null || vat < 0 || vat > 100 ? 'VAT phải là số từ 0 đến 100 (VD: 5, 10)' : null;
}

export function publishYearError(value: string, thisYear: number): string | null {
  const year = integer(value);
  return year === null || year < 1900 || year > thisYear
    ? `Năm xuất bản phải là số từ 1900 đến ${thisYear}`
    : null;
}

export function pagesError(value: string): string | null {
  const pages = integer(value);
  return pages === null || pages <= 0 ? 'Số trang sách phải là số nguyên lớn hơn 0' : null;
}

export function colorError(value: string): string | null {
  const color = value.trim();
  return color === '' || color.length > 255
    ? 'Màu sắc văn phòng phẩm không được rỗng và tối đa 255 kí tự'
    : null;
}

export function weightError(value: string): string | null {
  const weight = decimal(value);
  return weight === null || weight <= 0 ? 'Trọng lượng phải là số lớn hơn 0 (VD: 5, 10.5)' : null;
}

const blank = (value: string, message: string) => (value.trim() === '' ? message : null);

/** Lỗi của từng ô (chỉ phần của loại đang chọn); rỗng nếu hợp lệ. */
export function validateProduct(form: ProductForm, thisYear: number): ProductErrors {
  const errors: ProductErrors = {};
  const put = (key: string, message: string | null) => {
    if (message) {
      errors[key] = message;
    }
  };
  put('name', nameError(form.name));
  put('isbn', isbnError(form.isbn));
  put('barcode', barcodeError(form.barcode));
  put('price', priceError(form.price));
  put('vat', vatError(form.vat));
  if (form.kind === 'BOOK') {
    put('book.author', blank(form.author, 'Tác giả sách không được rỗng'));
    put('book.publisher', blank(form.publisher, 'Nhà xuất bản sách không được rỗng'));
    put('book.publishYear', publishYearError(form.publishYear, thisYear));
    put('book.pageQuantity', pagesError(form.pages));
    put('book.language', blank(form.language, 'Ngôn ngữ sách không được rỗng'));
    put('book.category', form.category ? null : 'Thể loại không được để trống');
    put('book.origin', form.origin ? null : 'Nguồn gốc không được để trống');
  } else {
    put('stationery.type', form.type ? null : 'Loại văn phòng phẩm không được để trống');
    put(
      'stationery.brandId',
      form.brandId ? null : 'Chưa chọn thương hiệu (thêm thương hiệu ở mục "Quản lí thương hiệu")',
    );
    put('stationery.color', colorError(form.color));
    put('stationery.material', blank(form.material, 'Chất liệu văn phòng phẩm không được rỗng'));
    put('stationery.weight', weightError(form.weight));
    put('stationery.origin', blank(form.madeIn, 'Xuất xứ văn phòng phẩm không được rỗng'));
  }
  return errors;
}

/** Yêu cầu gửi máy chủ (gọi sau khi {@link validateProduct} không còn lỗi). */
export function productRequest(form: ProductForm): ProductRequest {
  const base = {
    name: form.name.trim(),
    kind: form.kind,
    price: decimal(form.price) ?? 0,
    vat: decimal(form.vat) ?? 0,
    isbn: textOrNull(form.isbn) ?? undefined,
    barcode: textOrNull(form.barcode) ?? undefined,
  };
  if (form.kind === 'BOOK') {
    return {
      ...base,
      book: {
        author: text(form.author),
        publisher: text(form.publisher),
        publishYear: integer(form.publishYear) ?? 0,
        description: textOrNull(form.description) ?? undefined,
        pageQuantity: integer(form.pages) ?? 0,
        hardCover: form.hardCover,
        language: text(form.language),
        translator: textOrNull(form.translator) ?? undefined,
        origin: form.origin!,
        category: form.category!,
      },
    };
  }
  return {
    ...base,
    stationery: {
      color: text(form.color),
      weight: decimal(form.weight) ?? 0,
      material: text(form.material),
      origin: text(form.madeIn),
      type: form.type!,
      brandId: form.brandId!,
    },
  };
}
