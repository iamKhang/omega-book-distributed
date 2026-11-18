import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';

import { productImageUrl } from '../utils/product-images';

/**
 * Ảnh của sản phẩm trong danh sách, lưới bán hàng, giỏ hàng: ảnh `imageId` nếu biết (ảnh đầu tiên
 * trong `imageIds` của sản phẩm), không thì ảnh chính hiện tại. Địa chỉ ảnh đặt thẳng vào `src`
 * (cùng nguồn, cookie phiên tự đi kèm); khi máy chủ lưu ảnh trên S3 trình duyệt theo lời chuyển
 * hướng tới tên miền S3 (xem productImageUrl). Không có ảnh hoặc tải lỗi thì hiện biểu tượng.
 */
@Component({
  selector: 'ob-product-image',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let url = src();
    @if (url && failed() !== url) {
      <img
        [src]="url"
        [alt]="alt()"
        class="h-full w-full object-contain"
        loading="lazy"
        decoding="async"
        (error)="failed.set(url)"
      />
    } @else {
      <i class="pi {{ fallbackIcon() }} ob-muted text-2xl" aria-hidden="true"></i>
    }
  `,
  host: { class: 'flex items-center justify-center overflow-hidden' },
})
export class ProductImage {
  readonly productId = input.required<string>();
  readonly hasImage = input(true);
  /** Mã ảnh cần hiện (thường là ảnh chính: `imageIds[0]`); bỏ trống thì hỏi ảnh chính. */
  readonly imageId = input<string | null | undefined>(null);
  readonly alt = input('');
  readonly fallbackIcon = input('pi-book');

  protected readonly src = computed(() => {
    const id = this.productId();
    return id && this.hasImage() ? productImageUrl(id, this.imageId()) : null;
  });
  /** Địa chỉ vừa tải lỗi (đổi sản phẩm / ảnh thì thử lại). */
  protected readonly failed = signal<string | null>(null);
}
