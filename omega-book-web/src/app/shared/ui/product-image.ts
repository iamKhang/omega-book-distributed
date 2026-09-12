import { HttpClient } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { Subscription } from 'rxjs';

import { silentErrors } from '../../core/errors/http-context';

/**
 * Ảnh chính của sản phẩm. Ảnh cần token đăng nhập nên không đặt thẳng vào `src`: tải bằng
 * HttpClient (có Bearer) thành blob rồi hiện qua URL `blob:` (CSP img-src cho phép). Không có ảnh
 * hoặc tải lỗi thì hiện biểu tượng.
 */
@Component({
  selector: 'ob-product-image',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (url(); as src) {
      <img [src]="src" [alt]="alt()" class="h-full w-full object-contain" />
    } @else {
      <i class="pi {{ fallbackIcon() }} ob-muted text-2xl" aria-hidden="true"></i>
    }
  `,
  host: { class: 'flex items-center justify-center overflow-hidden' },
})
export class ProductImage {
  private readonly http = inject(HttpClient);
  readonly productId = input.required<string>();
  readonly hasImage = input(true);
  readonly alt = input('');
  readonly fallbackIcon = input('pi-book');
  protected readonly url = signal<string | null>(null);

  constructor() {
    let subscription: Subscription | null = null;
    let current: string | null = null;
    const release = () => {
      subscription?.unsubscribe();
      if (current) {
        URL.revokeObjectURL(current);
        current = null;
      }
    };
    effect(() => {
      const id = this.productId();
      const has = this.hasImage();
      release();
      this.url.set(null);
      if (!id || !has) {
        return;
      }
      subscription = this.http
        .get(`/api/products/${encodeURIComponent(id)}/image`, {
          responseType: 'blob',
          context: silentErrors(),
        })
        .subscribe({
          next: (blob) => {
            current = URL.createObjectURL(blob);
            this.url.set(current);
          },
          error: () => this.url.set(null),
        });
    });
    inject(DestroyRef).onDestroy(release);
  }
}
