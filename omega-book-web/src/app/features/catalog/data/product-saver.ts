import type { ProductDto, ProductRequest } from '../../../core/api/model';
import { toProblem } from '../../../core/errors/problem';
import { ImageSlot } from './gallery';

/** Lời gọi máy chủ cần để lưu (tách ra để test không cần HttpClient). */
export interface SaverApi {
  create(request: ProductRequest): Promise<ProductDto>;
  update(productId: string, request: ProductRequest): Promise<ProductDto>;
  deleteImage(productId: string, imageId: string): Promise<void>;
  addImage(productId: string, file: Blob): Promise<string>;
  reorder(productId: string, imageIds: string[]): Promise<void>;
  product(productId: string): Promise<ProductDto>;
}

export interface SaveResult {
  readonly product: ProductDto;
  /** Mã ảnh của từng ô theo thứ tự đã gửi (`null`: ảnh mới chưa tải lên được). */
  readonly imageIds: (string | null)[];
  /** Bước lưu ảnh bị lỗi ("xoá ảnh", "tải ảnh a.jpg lên", "sắp xếp ảnh"), `null` nếu xong. */
  readonly failedStep: string | null;
  readonly error: unknown;
}

export function complete(result: SaveResult): boolean {
  return result.failedStep === null;
}

/**
 * Lưu sản phẩm rồi lưu ảnh (ProductSaver của máy quầy): xoá ảnh bị bỏ, tải ảnh mới lên (máy chủ
 * thêm vào cuối), sắp xếp lại nếu thứ tự trên máy chủ khác thứ tự trên biểu mẫu. Xoá trước để thay
 * được ảnh khi sản phẩm đã đủ số ảnh. Lỗi khi thêm/sửa sản phẩm được ném ra (chưa lưu gì); lỗi ở
 * bước ảnh không huỷ phần đã lưu: kết quả ghi bước bị lỗi và sản phẩm được đọc lại từ máy chủ.
 */
export async function saveProduct(
  api: SaverApi,
  productId: string | null,
  request: ProductRequest,
  savedIds: readonly string[],
  images: readonly ImageSlot[],
): Promise<SaveResult> {
  const saved =
    productId === null ? await api.create(request) : await api.update(productId, request);
  const id = saved.productId!;
  const imageIds = images.map((slot) => slot.imageId);
  const kept = imageIds.filter((imageId): imageId is string => imageId !== null);
  const deleted = savedIds.filter((imageId) => !kept.includes(imageId));
  if (
    deleted.length === 0 &&
    kept.length === images.length &&
    kept.length === savedIds.length &&
    kept.every((imageId, i) => imageId === savedIds[i])
  ) {
    return { product: saved, imageIds, failedStep: null, error: null };
  }
  let step = 'xoá ảnh';
  try {
    for (const imageId of deleted) {
      try {
        await api.deleteImage(id, imageId);
      } catch (error) {
        // Ảnh đã bị xoá ở nơi khác thì coi như đã xoá xong
        if (toProblem(error).code !== 'PRODUCT_IMAGE_NOT_FOUND') {
          throw error;
        }
      }
    }
    // Thứ tự trên máy chủ sau khi xoá và tải lên: ảnh giữ lại theo thứ tự cũ, rồi ảnh mới
    const serverOrder = savedIds.filter((imageId) => !deleted.includes(imageId));
    for (let i = 0; i < images.length; i++) {
      if (imageIds[i] === null) {
        step = `tải ảnh ${images[i].fileName ?? ''} lên`;
        imageIds[i] = await api.addImage(id, images[i].file!);
        serverOrder.push(imageIds[i]!);
      }
    }
    const order = imageIds as string[];
    if (order.some((imageId, i) => imageId !== serverOrder[i])) {
      step = 'sắp xếp ảnh';
      await api.reorder(id, order);
    }
  } catch (error) {
    return { product: await reload(api, id, saved), imageIds, failedStep: step, error };
  }
  try {
    return { product: await api.product(id), imageIds, failedStep: null, error: null };
  } catch (error) {
    return { product: saved, imageIds, failedStep: 'tải lại sản phẩm', error };
  }
}

async function reload(api: SaverApi, productId: string, fallback: ProductDto): Promise<ProductDto> {
  try {
    return await api.product(productId);
  } catch {
    return fallback;
  }
}
