import type { CatalogLimitsDto } from '../../../core/api/model';

/**
 * Kiểm tra ảnh sản phẩm trước khi gửi (ImageCheck của máy quầy, cùng điều kiện máy chủ kiểm tra):
 * JPEG, PNG, GIF theo nội dung (không theo đuôi file), dung lượng và số ảnh theo Cài đặt hệ thống
 * (mặc định 5 MB, 10 ảnh), tối đa 40 triệu điểm ảnh.
 */
export const DEFAULT_LIMITS: CatalogLimitsDto = {
  maxImagesPerProduct: 10,
  maxImageBytes: 5 * 1024 * 1024,
};
export const MAX_PIXELS = 40_000_000;

/** Nội dung là ảnh JPEG, PNG hoặc GIF (theo các byte đầu). */
export function isSupported(head: Uint8Array): boolean {
  const starts = (...prefix: number[]) =>
    head.length >= prefix.length && prefix.every((value, i) => head[i] === value);
  const ascii = (text: string) => [...text].map((c) => c.charCodeAt(0));
  return (
    starts(0xff, 0xd8, 0xff) ||
    starts(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) ||
    starts(...ascii('GIF87a')) ||
    starts(...ascii('GIF89a'))
  );
}

export function megabytes(limits: CatalogLimitsDto): number {
  return Math.floor(limits.maxImageBytes / (1024 * 1024));
}

export function tooLarge(limits: CatalogLimitsDto): string {
  return `lớn hơn ${megabytes(limits)} MB`;
}

/**
 * Lí do máy chủ sẽ từ chối ảnh, `null` nếu hợp lệ.
 *
 * @param size kích thước đọc được khi giải mã, `null` nếu trình duyệt không đọc được ảnh
 */
export function imageProblem(
  bytes: number,
  head: Uint8Array,
  size: { width: number; height: number } | null,
  limits: CatalogLimitsDto,
): string | null {
  if (bytes === 0) {
    return 'file rỗng';
  }
  if (bytes > limits.maxImageBytes) {
    return tooLarge(limits);
  }
  if (!isSupported(head)) {
    return 'không phải ảnh JPEG, PNG hoặc GIF';
  }
  if (!size) {
    return 'không đọc được nội dung ảnh';
  }
  if (size.width * size.height > MAX_PIXELS) {
    return `ảnh quá lớn (${size.width} x ${size.height} điểm ảnh, tối đa ${MAX_PIXELS / 1_000_000} triệu điểm ảnh)`;
  }
  return null;
}

/** Chữ của ô thả ảnh khi chưa có ảnh. */
export function dropzoneText(limits: CatalogLimitsDto): string {
  return `hoặc bấm "Thêm ảnh" · JPEG, PNG, GIF tối đa ${megabytes(limits)} MB · tối đa ${limits.maxImagesPerProduct} ảnh, ảnh đầu là ảnh chính`;
}
