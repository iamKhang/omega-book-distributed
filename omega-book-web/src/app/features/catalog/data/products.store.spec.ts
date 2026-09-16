import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import type { ProductDto } from '../../../core/api/model';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { TableExporter } from '../../../shared/utils/table-export';
import { ProductsStore } from './products.store';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));

function product(id: string, partial: Partial<ProductDto> = {}): ProductDto {
  return {
    productId: id,
    kind: 'BOOK',
    name: `Sách ${id}`,
    price: 1000,
    vat: 5,
    costPrice: 0,
    hasImage: false,
    inventory: 0,
    storeInventory: 0,
    ...partial,
  };
}

describe('ProductsStore', () => {
  let http: HttpTestingController;
  let store: InstanceType<typeof ProductsStore>;
  let messages: MessageService;
  const printer = { print: vi.fn() };
  const exporter = { save: vi.fn() };

  beforeEach(async () => {
    printer.print.mockReset();
    exporter.save.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        ProductsStore,
        { provide: PdfPrinter, useValue: printer },
        { provide: TableExporter, useValue: exporter },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    store = TestBed.inject(ProductsStore);
    // Lúc mở: thương hiệu, giới hạn ảnh, trang đầu
    http.expectOne('/api/brands').flush([{ brandId: 'TH0001', name: 'Thiên Long' }]);
    http.expectOne('/api/catalog-limits').flush({ maxImagesPerProduct: 3, maxImageBytes: 1024 });
    http
      .expectOne((r) => r.url === '/api/products' && r.params.get('page') === '0')
      .flush({ content: [product('SP1')], page: 0, size: 50, totalElements: 1, totalPages: 1 });
    await flush();
  });

  afterEach(() => http.verify());

  it('tải dữ liệu tham chiếu và trang đầu', () => {
    expect(store.brands()).toEqual([{ brandId: 'TH0001', name: 'Thiên Long' }]);
    expect(store.limits().maxImagesPerProduct).toBe(3);
    expect(store.list.items().map((p) => p.productId)).toEqual(['SP1']);
  });

  it('mở chi tiết thì tải tồn theo cửa hàng; lỗi thì báo', async () => {
    store.open(product('SP1'));
    expect(store.detailOpen()).toBe(true);
    http
      .expectOne('/api/products/SP1/stock')
      .flush([{ storeId: 'ST001', onHand: 3, damaged: 0, minQuantity: 1 }]);
    await flush();
    expect(store.stock()?.[0].onHand).toBe(3);
    store.open(product('SP2'));
    http.expectOne('/api/products/SP2/stock').flush(null, { status: 500, statusText: 'x' });
    await flush();
    expect(store.stockError()).toBe(true);
  });

  it('thêm mới thì tìm theo mã mới (Lists.searchNow)', async () => {
    const done = store.saved(product('SP9'), true);
    http.expectOne('/api/products/SP9/stock').flush([]);
    http
      .expectOne((r) => r.url === '/api/products' && r.params.get('id') === 'SP9')
      .flush({ content: [product('SP9')], page: 0, size: 50, totalElements: 1, totalPages: 1 });
    await done;
    expect(store.list.text()).toBe('SP9');
    expect(store.list.items()[0].productId).toBe('SP9');
  });

  it('in tem mã vạch qua PDF máy chủ; lỗi khung in thì báo như máy quầy', async () => {
    printer.print.mockResolvedValueOnce(undefined);
    await store.printLabels(product('SP1'));
    expect(printer.print).toHaveBeenCalledWith('/api/products/SP1/barcode-labels');
    printer.print.mockRejectedValueOnce(new Error('Trình duyệt không mở được khung in'));
    await store.printLabels(product('SP1'));
    expect(messages.add).toHaveBeenCalledWith(
      expect.objectContaining({
        severity: 'error',
        summary:
          'Không thể tạo file mã vạch: Không thực hiện được: Trình duyệt không mở được khung in',
      }),
    );
  });

  it('xuất Excel lấy mọi trang theo loại; không có gì thì báo, không ghi file', async () => {
    const empty = store.exportProducts('STATIONERY', null);
    http
      .expectOne((r) => r.url === '/api/products' && r.params.get('kind') === 'STATIONERY')
      .flush({ content: [], page: 0, size: 200, totalElements: 0, totalPages: 0 });
    expect(await empty).toBe(0);
    expect(exporter.save).not.toHaveBeenCalled();

    exporter.save.mockResolvedValueOnce(undefined);
    const done = store.exportProducts(null, null);
    http
      .expectOne((r) => r.url === '/api/products' && r.params.get('size') === '200')
      .flush({ content: [product('SP1')], page: 0, size: 200, totalElements: 1, totalPages: 1 });
    expect(await done).toBe(1);
    expect(exporter.save).toHaveBeenCalledWith(
      expect.objectContaining({ title: 'Danh sách sản phẩm', fileName: 'DanhSachSanPham.xlsx' }),
      'DanhSachSanPham.xlsx',
    );
    expect(messages.add).toHaveBeenCalledWith(
      expect.objectContaining({ summary: 'Đã xuất 1 sản phẩm ra DanhSachSanPham.xlsx' }),
    );
  });
});
