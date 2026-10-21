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
    .ob-wizard-steps {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.5rem 0;
      margin: 0 0 1.25rem;
      padding: 0;
      list-style: none;
      font-size: var(--ob-text-sm);
    }
    .ob-wizard-step {
      display: flex;
      flex: 1 1 12rem;
      align-items: center;
      gap: 0.6rem;
      color: var(--ob-text-secondary);
    }
    .ob-wizard-step:not(:last-child)::after {
      content: '';
      flex: 1;
      height: 2px;
      margin: 0 0.75rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-border);
    }
    .ob-wizard-step-done:not(:last-child)::after {
      background: var(--ob-accent);
    }
    .ob-wizard-step-index {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 1.75rem;
      height: 1.75rem;
      border: 1px solid var(--ob-border-strong);
      border-radius: var(--ob-radius-full);
      background: var(--ob-surface);
      font-size: var(--ob-text-xs);
      font-weight: 650;
    }
    .ob-wizard-step-active {
      color: var(--ob-text-primary);
      font-weight: 600;
    }
    .ob-wizard-step-active .ob-wizard-step-index {
      border-color: var(--ob-accent);
      box-shadow: 0 0 0 4px var(--ob-accent-soft);
      color: var(--ob-accent);
    }
    .ob-wizard-step-done .ob-wizard-step-index {
      border-color: var(--ob-accent);
      background: var(--ob-accent);
      color: var(--ob-accent-text);
    }
    .ob-wizard-title {
      font-size: var(--ob-text-base);
      font-weight: 650;
    }
    .ob-wizard-rules {
      display: flex;
      flex-direction: column;
      gap: 0.6rem;
      margin: 0;
      padding: 0;
      list-style: none;
      font-size: var(--ob-text-sm);
    }
    .ob-wizard-rules li,
    .ob-wizard-message {
      display: flex;
      align-items: baseline;
      gap: 0.5rem;
    }
    .ob-wizard-rules .pi {
      color: var(--ob-accent);
    }
    .ob-wizard-message .pi {
      color: var(--ob-warning);
    }
    .ob-wizard-message-error,
    .ob-wizard-message-error .pi {
      color: var(--ob-danger);
    }
    .ob-dropzone {
      display: flex;
      flex: 1;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: 0.6rem;
      min-height: 16rem;
      padding: 2rem 1.5rem;
      text-align: center;
      border: 2px dashed var(--ob-border-strong);
      border-radius: var(--ob-radius-xl);
      background: var(--ob-surface-muted);
      transition:
        border-color var(--ob-duration-fast) var(--ob-ease),
        background-color var(--ob-duration-fast) var(--ob-ease);
    }
    .ob-dropzone-over {
      border-color: var(--ob-accent);
      background: var(--ob-accent-softer);
    }
    .ob-dropzone-icon {
      display: grid;
      place-items: center;
      width: 3.5rem;
      height: 3.5rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-accent-soft);
      color: var(--ob-accent);
      font-size: 1.5rem;
    }
    .ob-wizard-counters {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(9rem, 1fr));
      gap: 0.6rem;
    }
    .ob-counter {
      display: flex;
      flex-direction: column;
      align-items: flex-start;
      gap: 0.1rem;
      padding: 0.6rem 0.85rem;
      border: 1px solid var(--ob-border);
      border-left: 3px solid var(--ob-counter-tone, var(--ob-accent));
      border-radius: var(--ob-radius-md);
      background: var(--ob-surface);
      color: var(--ob-text-primary);
      font: inherit;
      text-align: left;
      cursor: pointer;
    }
    .ob-counter:hover {
      border-color: var(--ob-border-strong);
      border-left-color: var(--ob-counter-tone, var(--ob-accent));
    }
    .ob-counter-success {
      --ob-counter-tone: var(--ob-success);
    }
    .ob-counter-danger {
      --ob-counter-tone: var(--ob-danger);
    }
    .ob-counter-warn {
      --ob-counter-tone: var(--ob-warning);
    }
    .ob-counter-secondary {
      --ob-counter-tone: var(--ob-text-secondary);
    }
    .ob-counter-active {
      border-color: var(--ob-accent);
      background: var(--ob-accent-soft);
    }
    .ob-counter-value {
      font-size: var(--ob-text-lg);
      font-weight: 700;
      font-variant-numeric: tabular-nums;
    }
    .ob-counter-label {
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-xs);
    }
    .ob-wizard-tabs {
      display: flex;
      gap: 0.25rem;
      margin-bottom: 0.5rem;
    }
    .ob-wizard-side {
      align-self: start;
    }
    :host ::ng-deep .ob-import-image {
      display: grid;
      place-items: center;
      width: 6rem;
      height: 6rem;
      overflow: hidden;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
      background: var(--ob-surface-muted);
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
    { id: 'FILE', label: 'Chuẩn bị file' },
    { id: 'PREVIEW', label: 'Kiểm tra và xem trước' },
    { id: 'RESULT', label: 'Kết quả' },
  ];
  protected readonly stepIndex = computed(() =>
    this.steps.findIndex((step) => step.id === this.store.step()),
  );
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
