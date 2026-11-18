import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  ElementRef,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { Subscription } from 'rxjs';

import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import type { ProductDto, ProductKind } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatMoney } from '../../../shared/pipes/format';
import { ProductImage } from '../../../shared/ui/product-image';
import { EmptyState, ErrorState } from '../../../shared/ui/states';
import { productQuery } from '../data/sales.store';
import { badgeClass } from '../../../shared/ui/badge';
import { stockBadge, stockTone } from '../data/sales-text';

const PAGE_SIZE = 24;
export const SEARCH_DELAY_MS = 250;

/**
 * Lưới sản phẩm bên trái màn hình Bán hàng (ProductGrid của máy quầy): tìm theo chữ ô tìm (trễ
 * 250 ms), lọc loại, ảnh, giá, nhãn tồn kho; bấm ô hoặc Enter để thêm vào giỏ.
 */
@Component({
  selector: 'ob-product-grid',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './product-grid.css',
  imports: [ButtonModule, ProductImage, EmptyState, ErrorState],
  template: `
    <div class="ob-product-tiles" role="list" aria-label="Sản phẩm">
      @for (product of products(); track product.productId) {
        <button
          type="button"
          role="listitem"
          class="ob-product-tile"
          [class.ob-out-of-stock]="product.storeInventory <= 0"
          [attr.data-testid]="'product-' + product.productId"
          [attr.aria-label]="product.name + ', ' + money(product.price)"
          [title]="tooltip(product)"
          (click)="pick.emit(product)"
        >
          <span class="ob-product-thumb">
            <ob-product-image
              class="h-full w-full"
              [productId]="product.productId ?? ''"
              [hasImage]="product.hasImage"
              [imageId]="product.imageIds?.[0]"
              [fallbackIcon]="product.kind === 'STATIONERY' ? 'pi-pencil' : 'pi-book'"
            />
            <span class="ob-badge ob-stock-badge {{ badgeTone(tone(product)) }}">{{
              badge(product)
            }}</span>
            <span class="ob-product-add" aria-hidden="true"><i class="pi pi-plus"></i></span>
          </span>
          <span class="ob-product-body">
            <span class="ob-product-name">{{ product.name }}</span>
            <span class="ob-product-code">{{ product.productId }}</span>
            <span class="ob-product-price">{{ money(product.price) }}</span>
          </span>
        </button>
      }
      @if (loading()) {
        @for (i of placeholders(); track i) {
          <span class="ob-product-tile ob-product-ghost" aria-hidden="true">
            <span class="ob-product-thumb ob-skeleton"></span>
            <span class="ob-product-body">
              <span class="ob-skeleton ob-ghost-line"></span>
              <span class="ob-skeleton ob-ghost-line ob-ghost-short"></span>
            </span>
          </span>
        }
      }
    </div>
    @if (loading()) {
      <span class="ob-sr-only" role="status">Đang tải sản phẩm...</span>
    } @else if (error(); as message) {
      <ob-error-state title="Không tải được sản phẩm" [message]="message" />
    } @else if (products().length === 0) {
      <ob-empty-state
        icon="pi-search"
        title="Không có sản phẩm phù hợp"
        detail="Thử gõ tên khác, hoặc quét mã vạch trên sản phẩm."
      />
    }
    @if (hasNext() && !loading()) {
      <div class="mt-4 flex justify-center">
        <p-button
          label="Xem thêm sản phẩm"
          severity="secondary"
          [outlined]="true"
          (onClick)="more()"
        />
      </div>
    }
  `,
})
export class ProductGrid {
  private readonly api = inject(ProductControllerService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  readonly text = input('');
  readonly kind = input<ProductKind | null>(null);
  readonly pick = output<ProductDto>();
  /** Danh sách đang hiện (sau mỗi lần tải): trang Bán hàng nhớ ảnh / loại cho giỏ. */
  readonly loaded = output<readonly ProductDto[]>();

  protected readonly products = signal<ProductDto[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly hasNext = signal(false);
  private page = 0;
  private generation = 0;
  private subscription: Subscription | null = null;
  protected readonly money = formatMoney;
  protected readonly badge = stockBadge;
  protected readonly tone = stockTone;
  protected readonly badgeTone = badgeClass;
  /** Ô giả khi đang tải (lần đầu: đủ một màn; xem thêm: một hàng). */
  protected readonly placeholders = computed(() =>
    this.products().length === 0 ? [0, 1, 2, 3, 4, 5, 6, 7] : [0, 1, 2, 3],
  );

  constructor() {
    let timer: ReturnType<typeof setTimeout> | null = null;
    let first = true;
    effect(() => {
      const text = this.text();
      const kind = this.kind();
      if (timer) {
        clearTimeout(timer);
      }
      const delay = first ? 0 : SEARCH_DELAY_MS;
      first = false;
      timer = setTimeout(() => untracked(() => this.search(text, kind)), delay);
    });
    inject(DestroyRef).onDestroy(() => {
      if (timer) clearTimeout(timer);
      this.subscription?.unsubscribe();
    });
  }

  protected tooltip(product: ProductDto): string {
    return (
      `${product.name}\n${product.productId}` +
      (product.isbn ? ` · ISBN ${product.isbn}` : '') +
      (product.barcode ? ` · Mã vạch ${product.barcode}` : '')
    );
  }

  private search(text: string, kind: ProductKind | null): void {
    this.generation++;
    this.products.set([]);
    this.load(0, text, kind);
  }

  private lastText = '';
  private lastKind: ProductKind | null = null;

  private load(page: number, text: string, kind: ProductKind | null): void {
    const requested = this.generation;
    this.lastText = text;
    this.lastKind = kind;
    this.loading.set(true);
    this.error.set(null);
    this.subscription?.unsubscribe();
    this.subscription = this.api
      .productSearch(
        { ...productQuery(text, kind), page, size: PAGE_SIZE },
        { context: silentErrors() },
      )
      .subscribe({
        next: (result) => {
          if (requested !== this.generation) return;
          this.page = page;
          this.hasNext.set((result.page ?? page) + 1 < (result.totalPages ?? 0));
          this.products.update((list) => [...list, ...(result.content ?? [])]);
          this.loading.set(false);
          this.loaded.emit(this.products());
        },
        error: (error: unknown) => {
          if (requested !== this.generation) return;
          this.loading.set(false);
          this.error.set(describe(toProblem(error)));
        },
      });
  }

  protected more(): void {
    this.load(this.page + 1, this.lastText, this.lastKind);
  }

  /** Đưa con trỏ tới ô đầu của lưới (phím ↓ ở ô tìm). */
  focusFirst(): boolean {
    const tile = this.host.nativeElement.querySelector<HTMLButtonElement>('.ob-product-tile');
    tile?.focus();
    return !!tile;
  }
}
