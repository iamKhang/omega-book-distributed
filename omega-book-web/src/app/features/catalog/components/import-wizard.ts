import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { Subscription } from 'rxjs';

import { ProductImportControllerService } from '../../../core/api/endpoints/product-import-controller/product-import-controller.service';
import type { ProductImportRowDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import {
  BOOK_SHEET,
  FILTERS,
  STATIONERY_SHEET,
  code,
  commitTextFor,
  hint,
  importStatusLabel,
  importStatusTone,
  messageSummary,
  messages,
  priceText,
  resultText,
  rowStatus,
  statusText,
  statusTone,
  summary,
} from '../data/import-preview';
import { ImportStore, provideImportAsk } from '../data/import.store';

/** Một ảnh của dòng đang chọn (ảnh tạm trên máy chủ, cần token nên tải thành blob). */
@Component({
  selector: 'ob-import-image',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (url(); as src) {
      <img [src]="src" [alt]="'Ảnh ' + (position() + 1)" class="h-full w-full object-contain" />
    } @else {
      <i class="pi pi-image ob-muted" aria-hidden="true"></i>
    }
  `,
  host: { class: 'ob-import-image' },
})
export class ImportImage {
  private readonly api = inject(ProductImportControllerService);
  readonly importId = input.required<string>();
  readonly row = input.required<ProductImportRowDto>();
  readonly position = input.required<number>();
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
      const row = this.row();
      const importId = this.importId();
      const position = this.position();
      release();
      this.url.set(null);
      subscription = this.api
        .productImportImage(
          importId,
          row.sheet!,
          row.rowNumber,
          position,
          { size: 320 },
          {
            context: silentErrors(),
          },
        )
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

/**
 * Hộp thoại "Nhập sản phẩm từ Excel" (ImportWizard của máy quầy): ba bước Chuẩn bị file → Kiểm tra
 * và xem trước → Kết quả.
 */
@Component({
  selector: 'ob-import-wizard',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, TableModule, TagModule, ImportImage],
  providers: [ImportStore, provideImportAsk()],
  templateUrl: './import-wizard.html',
  styles: `
    .ob-dropzone {
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: 0.5rem;
      min-height: 14rem;
      padding: 1.5rem;
      text-align: center;
      border: 2px dashed var(--ob-border);
      border-radius: 0.75rem;
      background: var(--ob-surface-muted);
    }
    .ob-dropzone-over {
      border-color: var(--ob-accent);
      background: color-mix(in srgb, var(--ob-accent) 8%, transparent);
    }
    .ob-steps {
      display: flex;
      gap: 1rem;
      margin-bottom: 1rem;
      font-size: 0.85rem;
    }
    .ob-step-active {
      font-weight: 600;
      color: var(--ob-accent);
    }
    .ob-counter {
      padding: 0.35rem 0.6rem;
      border: 1px solid var(--ob-border);
      border-radius: 0.5rem;
      background: var(--ob-surface);
      cursor: pointer;
    }
    .ob-counter-active {
      border-color: var(--ob-accent);
      background: color-mix(in srgb, var(--ob-accent) 10%, transparent);
    }
    :host ::ng-deep .ob-import-image {
      display: grid;
      place-items: center;
      width: 6rem;
      height: 6rem;
      overflow: hidden;
      border: 1px solid var(--ob-border);
      border-radius: 0.4rem;
    }
  `,
})
export class ImportWizard {
  protected readonly store = inject(ImportStore);
  /** Đóng trình nhập; `createdAny`: đã thêm sản phẩm (màn hình tải lại danh sách). */
  readonly closed = output<boolean>();

  private readonly file = viewChild<ElementRef<HTMLInputElement>>('file');
  protected readonly visible = signal(false);
  protected readonly dragging = signal(false);

  protected readonly filters = FILTERS;
  protected readonly bookSheet = BOOK_SHEET;
  protected readonly stationerySheet = STATIONERY_SHEET;
  protected readonly steps = [
    { id: 'FILE', label: '1. Chuẩn bị file' },
    { id: 'PREVIEW', label: '2. Kiểm tra và xem trước' },
    { id: 'RESULT', label: '3. Kết quả' },
  ];
  protected readonly summaryText = computed(() => {
    const current = this.store.current();
    return current ? summary(current) : '';
  });
  protected readonly hintText = computed(() => {
    const current = this.store.current();
    return current ? hint(current) : '';
  });
  protected readonly resultMessage = computed(() => {
    const current = this.store.current();
    return current?.status === 'COMMITTED' ? resultText(current) : '';
  });
  protected readonly commitLabel = computed(() => commitTextFor(this.store.current()));
  protected readonly rows = computed(() =>
    this.store.sheet() === STATIONERY_SHEET ? this.store.stationeryRows() : this.store.bookRows(),
  );
  protected readonly selectedMessages = computed(() => {
    const row = this.store.selected();
    return row ? messages(row) : [];
  });

  protected readonly statusText = statusText;
  protected readonly statusTone = (row: ProductImportRowDto) => statusTone(rowStatus(row));
  protected readonly code = code;
  protected readonly priceText = priceText;
  protected readonly messageSummary = messageSummary;
  protected readonly importStatusLabel = importStatusLabel;
  protected readonly importStatusTone = importStatusTone;

  open(): void {
    this.store.reset();
    this.visible.set(true);
  }

  protected async requestClose(): Promise<void> {
    if (await this.store.mayClose()) {
      this.visible.set(false);
      this.closed.emit(this.store.createdAny());
    }
  }

  protected async choose(): Promise<void> {
    if (await this.store.confirmReplace()) {
      this.file()?.nativeElement.click();
    }
  }

  protected onFile(input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    if (file) {
      void this.store.upload(file);
    }
  }

  protected onDragOver(event: DragEvent): void {
    if (!this.store.busy()) {
      event.preventDefault();
      this.dragging.set(true);
    }
  }

  protected async onDrop(event: DragEvent): Promise<void> {
    event.preventDefault();
    this.dragging.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file && (await this.store.confirmReplace())) {
      void this.store.upload(file);
    }
  }

  protected done(): void {
    this.visible.set(false);
    this.closed.emit(this.store.createdAny());
  }

  protected positions(row: ProductImportRowDto): number[] {
    return (row.images ?? []).map((image) => image.position);
  }
}
