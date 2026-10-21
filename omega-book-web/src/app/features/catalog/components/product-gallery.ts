import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';
import { Subscription } from 'rxjs';

import { ProductImageControllerService } from '../../../core/api/endpoints/product-image-controller/product-image-controller.service';
import type { CatalogLimitsDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { GalleryModel } from '../data/gallery';
import { DEFAULT_LIMITS, dropzoneText, imageProblem } from '../data/image-check';

/** Đọc kích thước ảnh bằng trình duyệt; `null` nếu không giải mã được. */
async function imageSize(file: Blob): Promise<{ width: number; height: number } | null> {
  try {
    const bitmap = await createImageBitmap(file);
    const size = { width: bitmap.width, height: bitmap.height };
    bitmap.close();
    return size;
  } catch {
    return null;
  }
}

/**
 * Ảnh sản phẩm (ProductGallery của máy quầy): ảnh lớn đang chọn, dải ảnh nhỏ, ảnh đầu là ảnh
 * chính. Chế độ sửa: thêm ảnh (nút hoặc kéo thả, kiểm tra trước khi gửi), đổi thứ tự, đặt ảnh
 * chính, xoá; mọi thay đổi lưu khi bấm nút lưu của biểu mẫu.
 */
@Component({
  selector: 'ob-product-gallery',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, TagModule, TooltipModule],
  template: `
    <div class="flex flex-col gap-2">
      @if (editable()) {
        <div class="flex flex-wrap items-center gap-1">
          <p-button
            label="Thêm ảnh"
            icon="pi pi-image"
            size="small"
            severity="secondary"
            [outlined]="true"
            (onClick)="pick()"
          />
          <p-button
            label="Đặt làm ảnh chính"
            icon="pi pi-star"
            size="small"
            severity="secondary"
            [text]="true"
            [disabled]="model().selected() <= 0"
            (onClick)="model().move(model().selected(), 0)"
          />
          <span class="grow"></span>
          <p-button
            icon="pi pi-arrow-left"
            size="small"
            severity="secondary"
            [text]="true"
            ariaLabel="Chuyển ảnh đang chọn sang trái"
            pTooltip="Chuyển ảnh đang chọn sang trái"
            [disabled]="model().selected() <= 0"
            (onClick)="model().move(model().selected(), model().selected() - 1)"
          />
          <p-button
            icon="pi pi-arrow-right"
            size="small"
            severity="secondary"
            [text]="true"
            ariaLabel="Chuyển ảnh đang chọn sang phải"
            pTooltip="Chuyển ảnh đang chọn sang phải"
            [disabled]="model().selected() < 0 || model().selected() >= model().items().length - 1"
            (onClick)="model().move(model().selected(), model().selected() + 1)"
          />
          <p-button
            icon="pi pi-trash"
            size="small"
            severity="danger"
            [text]="true"
            ariaLabel="Xoá ảnh đang chọn"
            pTooltip="Xoá ảnh đang chọn"
            [disabled]="model().selected() < 0"
            (onClick)="remove()"
          />
          <input
            #file
            type="file"
            class="hidden"
            accept="image/jpeg,image/png,image/gif"
            multiple
            data-testid="gallery-file"
            (change)="onFiles($any($event.target))"
          />
        </div>
      }

      <div
        class="ob-gallery-main"
        [class.ob-gallery-tall]="!editable()"
        [class.ob-gallery-drop]="dragging()"
        (dragover)="onDragOver($event)"
        (dragleave)="dragging.set(false)"
        (drop)="onDrop($event)"
      >
        @if (model().current(); as current) {
          @if (current.url) {
            <img [src]="current.url" [alt]="alt()" class="h-full w-full object-contain" />
          } @else if (current.problem) {
            <span class="ob-danger text-sm">{{ current.problem }}</span>
          } @else {
            <i class="pi pi-spin pi-spinner ob-muted" aria-hidden="true"></i>
          }
        } @else if (editable()) {
          <div class="ob-gallery-empty">
            <span class="ob-gallery-empty-icon" aria-hidden="true"
              ><i class="pi pi-images"></i
            ></span>
            <div class="font-semibold">Kéo thả ảnh vào đây</div>
            <div class="ob-muted text-xs">{{ dropHint() }}</div>
          </div>
        } @else {
          <div class="ob-gallery-empty">
            <span class="ob-gallery-empty-icon" aria-hidden="true"
              ><i class="pi pi-image"></i
            ></span>
            <span class="ob-muted">Chưa có ảnh</span>
          </div>
        }
        @if (model().items().length > 1) {
          <button
            type="button"
            class="ob-gallery-nav ob-gallery-prev"
            aria-label="Xem ảnh trước"
            [disabled]="model().selected() <= 0"
            (click)="model().select(model().selected() - 1)"
          >
            <i class="pi pi-chevron-left" aria-hidden="true"></i>
          </button>
          <button
            type="button"
            class="ob-gallery-nav ob-gallery-next"
            aria-label="Xem ảnh sau"
            [disabled]="model().selected() >= model().items().length - 1"
            (click)="model().select(model().selected() + 1)"
          >
            <i class="pi pi-chevron-right" aria-hidden="true"></i>
          </button>
        }
      </div>

      @if (model().items().length > 1 || editable()) {
        <div class="flex flex-wrap gap-2" role="listbox" aria-label="Ảnh sản phẩm">
          @for (item of model().items(); track item.key; let i = $index) {
            <button
              type="button"
              role="option"
              class="ob-gallery-thumb"
              [class.ob-gallery-thumb-active]="i === model().selected()"
              [attr.aria-selected]="i === model().selected()"
              [attr.aria-label]="'Ảnh ' + (i + 1)"
              (click)="model().select(i)"
            >
              @if (item.url) {
                <img [src]="item.url" alt="" class="h-full w-full object-cover" />
              } @else {
                <i class="pi pi-image ob-muted" aria-hidden="true"></i>
              }
              @if (i === 0) {
                <span class="ob-gallery-badge">Chính</span>
              } @else if (item.imageId === null) {
                <span class="ob-gallery-badge">Mới</span>
              } @else if (item.problem) {
                <span class="ob-gallery-badge ob-gallery-badge-error">Lỗi</span>
              }
            </button>
          }
          @if (editable()) {
            <button
              type="button"
              class="ob-gallery-thumb ob-gallery-add"
              aria-label="Thêm ảnh"
              (click)="pick()"
            >
              <i class="pi pi-plus" aria-hidden="true"></i>
            </button>
          }
        </div>
      }
      @if (model().items().length > 0 || editable()) {
        <span class="ob-muted text-xs" data-testid="gallery-caption">{{ model().caption() }}</span>
      }
      @if (model().notice(); as notice) {
        <p class="ob-callout ob-callout-warn text-sm whitespace-pre-line" role="alert">
          <i class="pi pi-exclamation-triangle" aria-hidden="true"></i><span>{{ notice }}</span>
        </p>
      }
    </div>
  `,
  styles: `
    .ob-gallery-main {
      position: relative;
      display: grid;
      place-items: center;
      height: 14rem;
      overflow: hidden;
      border: 1px dashed var(--ob-border-strong);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface-muted);
      transition: border-color var(--ob-duration-fast) var(--ob-ease);
    }
    .ob-gallery-tall {
      height: 17rem;
      border-style: solid;
      border-color: var(--ob-border);
    }
    .ob-gallery-drop {
      border-color: var(--ob-accent);
      background: var(--ob-accent-softer);
    }
    .ob-gallery-empty {
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 0.35rem;
      padding: 1rem;
      text-align: center;
      font-size: var(--ob-text-sm);
    }
    .ob-gallery-empty-icon {
      display: grid;
      place-items: center;
      width: 2.75rem;
      height: 2.75rem;
      margin-bottom: 0.25rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-accent-soft);
      color: var(--ob-accent);
      font-size: 1.15rem;
    }
    .ob-gallery-nav {
      position: absolute;
      top: 50%;
      display: grid;
      place-items: center;
      width: 2.25rem;
      height: 2.25rem;
      margin-top: -1.125rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-full);
      background: var(--ob-surface);
      box-shadow: var(--ob-shadow-sm);
      color: var(--ob-text-primary);
      cursor: pointer;
    }
    .ob-gallery-nav:disabled {
      opacity: 0.45;
      cursor: default;
    }
    .ob-gallery-nav:not(:disabled):hover {
      border-color: var(--ob-border-strong);
    }
    .ob-gallery-prev {
      left: 0.6rem;
    }
    .ob-gallery-next {
      right: 0.6rem;
    }
    .ob-gallery-thumb {
      position: relative;
      display: grid;
      place-items: center;
      width: 3.75rem;
      height: 3.75rem;
      overflow: hidden;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
      background: var(--ob-surface);
      cursor: pointer;
      transition:
        border-color var(--ob-duration-fast) var(--ob-ease),
        box-shadow var(--ob-duration-fast) var(--ob-ease);
    }
    .ob-gallery-thumb:hover {
      border-color: var(--ob-border-strong);
    }
    .ob-gallery-thumb-active {
      border-color: var(--ob-accent);
      box-shadow: 0 0 0 2px var(--ob-accent-border);
    }
    .ob-gallery-add {
      border-style: dashed;
      color: var(--ob-text-secondary);
    }
    .ob-gallery-badge {
      position: absolute;
      left: 0;
      right: 0;
      bottom: 0;
      padding: 0.05rem 0;
      font-size: 0.625rem;
      font-weight: 600;
      text-align: center;
      color: var(--ob-accent-text);
      background: var(--ob-accent);
    }
    .ob-gallery-badge-error {
      color: var(--ob-surface);
      background: var(--ob-danger);
    }
  `,
})
export class ProductGallery {
  private readonly images = inject(ProductImageControllerService);
  /** Mã sản phẩm có ảnh (để tải ảnh đã lưu); `null` với sản phẩm mới. */
  readonly productId = input<string | null>(null);
  readonly model = input.required<GalleryModel>();
  readonly editable = input(false);
  readonly limits = input<CatalogLimitsDto>(DEFAULT_LIMITS);
  readonly alt = input('');

  private readonly file = viewChild<ElementRef<HTMLInputElement>>('file');
  protected readonly dragging = signal(false);
  protected readonly dropHint = computed(() => dropzoneText(this.limits()));

  /** URL blob: của ảnh (ảnh mới do thư viện tạo, ảnh đã lưu do khung này tải). */
  private readonly urls = new Set<string>();
  private loads: Subscription[] = [];

  constructor() {
    effect(() => {
      const productId = this.productId();
      const items = this.model().items();
      untracked(() => {
        for (const item of items) {
          if (productId && item.imageId && item.url === null && item.problem === null) {
            this.load(productId, item.imageId);
          }
        }
      });
    });
    inject(DestroyRef).onDestroy(() => {
      this.loads.forEach((s) => s.unsubscribe());
      this.urls.forEach((url) => URL.revokeObjectURL(url));
    });
  }

  private readonly loading = new Set<string>();

  private load(productId: string, imageId: string): void {
    if (this.loading.has(imageId)) {
      return;
    }
    this.loading.add(imageId);
    this.loads.push(
      this.images.productImageImage(productId, imageId, { context: silentErrors() }).subscribe({
        next: (blob) => {
          const url = URL.createObjectURL(blob);
          this.urls.add(url);
          this.model().loaded(imageId, url, null);
        },
        error: () => this.model().loaded(imageId, null, 'Không tải được ảnh'),
      }),
    );
  }

  pick(): void {
    const model = this.model();
    const max = this.limits().maxImagesPerProduct;
    if (model.room(max) === 0) {
      model.notice.set(model.full(max));
      return;
    }
    this.file()?.nativeElement.click();
  }

  protected remove(): void {
    const removed = this.model().remove(this.model().selected());
    if (removed?.imageId === null && removed.url) {
      URL.revokeObjectURL(removed.url);
      this.urls.delete(removed.url);
    }
  }

  protected onFiles(input: HTMLInputElement): void {
    const files = Array.from(input.files ?? []);
    input.value = '';
    void this.add(files);
  }

  protected onDragOver(event: DragEvent): void {
    if (this.editable()) {
      event.preventDefault();
      this.dragging.set(true);
    }
  }

  protected onDrop(event: DragEvent): void {
    if (!this.editable()) {
      return;
    }
    event.preventDefault();
    this.dragging.set(false);
    void this.add(Array.from(event.dataTransfer?.files ?? []));
  }

  /** Kiểm tra rồi thêm ảnh (cùng điều kiện máy chủ), như ProductGallery.addFiles. */
  async add(files: readonly File[]): Promise<void> {
    if (files.length === 0) {
      return;
    }
    const limits = this.limits();
    const model = this.model();
    if (model.room(limits.maxImagesPerProduct) === 0) {
      model.notice.set(model.full(limits.maxImagesPerProduct));
      return;
    }
    const accepted: { fileName: string; file: Blob; url: string }[] = [];
    const rejected: string[] = [];
    for (const file of files) {
      const head = new Uint8Array(await file.slice(0, 16).arrayBuffer());
      const size =
        file.size > 0 && file.size <= limits.maxImageBytes ? await imageSize(file) : null;
      const problem = imageProblem(file.size, head, size, limits);
      if (problem) {
        rejected.push(`${file.name}: ${problem}`);
      } else {
        const url = URL.createObjectURL(file);
        this.urls.add(url);
        accepted.push({ fileName: file.name, file, url });
      }
    }
    model.add(accepted, rejected, limits.maxImagesPerProduct);
  }
}
