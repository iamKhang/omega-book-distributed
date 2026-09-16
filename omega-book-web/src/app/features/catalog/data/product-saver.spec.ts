import { HttpErrorResponse } from '@angular/common/http';

import type { ProductDto, ProductRequest } from '../../../core/api/model';
import { GalleryModel } from './gallery';
import { SaverApi, complete, saveProduct } from './product-saver';

const request: ProductRequest = { name: 'Sách', kind: 'BOOK', price: 1000, vat: 5 };

function product(id: string, imageIds: string[] = []): ProductDto {
  return {
    productId: id,
    name: 'Sách',
    price: 1000,
    vat: 5,
    costPrice: 0,
    hasImage: imageIds.length > 0,
    imageIds,
    inventory: 0,
    storeInventory: 0,
  };
}

function fakeApi(overrides: Partial<SaverApi> = {}): SaverApi & { calls: string[] } {
  const calls: string[] = [];
  let next = 0;
  return {
    calls,
    create: async () => {
      calls.push('create');
      return product('SP9');
    },
    update: async (id) => {
      calls.push(`update ${id}`);
      return product(id, ['A', 'B']);
    },
    deleteImage: async (id, imageId) => {
      calls.push(`delete ${imageId}`);
    },
    addImage: async () => {
      const imageId = `N${++next}`;
      calls.push(`add ${imageId}`);
      return imageId;
    },
    reorder: async (_id, ids) => {
      calls.push(`reorder ${ids.join(',')}`);
    },
    product: async (id) => {
      calls.push(`get ${id}`);
      return product(id, ['final']);
    },
    ...overrides,
  };
}

const file = new Blob(['x']);

describe('saveProduct (như ProductSaver)', () => {
  it('không đổi ảnh thì chỉ lưu sản phẩm', async () => {
    const api = fakeApi();
    const result = await saveProduct(
      api,
      'SP1',
      request,
      ['A', 'B'],
      [
        { imageId: 'A', fileName: null, file: null },
        { imageId: 'B', fileName: null, file: null },
      ],
    );
    expect(api.calls).toEqual(['update SP1']);
    expect(complete(result)).toBe(true);
  });

  it('thêm mới có ảnh: tạo, tải ảnh lên theo thứ tự, không cần sắp xếp', async () => {
    const api = fakeApi();
    const gallery = new GalleryModel();
    gallery.setImages([]);
    gallery.add(
      [
        { fileName: 'a.png', file, url: 'blob:a' },
        { fileName: 'b.png', file, url: 'blob:b' },
      ],
      [],
      10,
    );
    const result = await saveProduct(api, null, request, gallery.saved(), gallery.slots());
    expect(api.calls).toEqual(['create', 'add N1', 'add N2', 'get SP9']);
    expect(result.imageIds).toEqual(['N1', 'N2']);
    expect(result.product.imageIds).toEqual(['final']);
  });

  it('xoá trước, thêm, rồi sắp xếp khi ảnh mới thành ảnh chính', async () => {
    const api = fakeApi();
    const gallery = new GalleryModel();
    gallery.setImages(['A', 'B']);
    gallery.remove(0);
    gallery.add([{ fileName: 'c.png', file, url: 'blob:c' }], [], 10);
    gallery.move(1, 0);
    expect(gallery.caption()).toBe('Ảnh 1/2 · ảnh chính · ảnh mới (chưa lưu, lưu khi bấm nút lưu)');
    await saveProduct(api, 'SP1', request, gallery.saved(), gallery.slots());
    expect(api.calls).toEqual(['update SP1', 'delete A', 'add N1', 'reorder N1,B', 'get SP1']);
  });

  it('ảnh đã bị xoá ở nơi khác thì bỏ qua; lỗi tải ảnh ghi bước lỗi, sản phẩm vẫn lưu', async () => {
    const api = fakeApi({
      deleteImage: async () => {
        throw new HttpErrorResponse({
          status: 404,
          error: { status: 404, title: 'x', code: 'PRODUCT_IMAGE_NOT_FOUND', detail: 'x' },
        });
      },
      addImage: async () => {
        throw new HttpErrorResponse({
          status: 409,
          error: { status: 409, title: 'x', code: 'TOO_MANY_IMAGES', detail: 'Đủ ảnh' },
        });
      },
    });
    const result = await saveProduct(
      api,
      'SP1',
      request,
      ['A', 'B'],
      [
        { imageId: 'B', fileName: null, file: null },
        { imageId: null, fileName: 'c.png', file },
      ],
    );
    expect(result.failedStep).toBe('tải ảnh c.png lên');
    expect(complete(result)).toBe(false);
    expect(result.product.imageIds).toEqual(['final']);
  });

  it('lỗi khi lưu sản phẩm được ném ra', async () => {
    const api = fakeApi({
      create: async () => {
        throw new Error('trùng ISBN');
      },
    });
    await expect(saveProduct(api, null, request, [], [])).rejects.toThrow('trùng ISBN');
  });
});

describe('GalleryModel', () => {
  it('đủ số ảnh thì bỏ qua, báo ảnh bị từ chối như máy quầy', () => {
    const gallery = new GalleryModel();
    gallery.setImages(['A']);
    expect(gallery.caption()).toBe('Ảnh 1/1 · ảnh chính');
    const result = gallery.add(
      [
        { fileName: 'b.png', file, url: 'u' },
        { fileName: 'c.png', file, url: 'u' },
      ],
      ['d.bmp: không phải ảnh JPEG, PNG hoặc GIF'],
      2,
    );
    expect(result).toEqual({ added: 1, skipped: 1 });
    expect(gallery.notice()).toBe(
      'Không thêm được 1 ảnh. d.bmp: không phải ảnh JPEG, PNG hoặc GIF\nMỗi sản phẩm có tối đa 2 ảnh, đã bỏ qua 1 ảnh',
    );
    expect(gallery.selected()).toBe(1);
    gallery.remove(1);
    expect(gallery.hasChanges()).toBe(false);
    gallery.remove(0);
    expect(gallery.caption()).toBe('Chưa có ảnh (chưa lưu, lưu khi bấm nút lưu)');
  });
});
