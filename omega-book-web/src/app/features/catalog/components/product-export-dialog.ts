import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { SelectModule } from 'primeng/select';

import type { BookCategory, ProductKind, StationeryType } from '../../../core/api/model';
import { PRODUCT_KINDS } from '../../../shared/utils/catalog-labels';
import { categoriesOf } from '../data/product-search';

export interface ExportChoice {
  readonly kind: ProductKind | null;
  readonly category: BookCategory | StationeryType | null;
}

/**
 * Hộp thoại "Xuất danh sách sản phẩm" (ProductExport của máy quầy): chọn loại, danh mục (mặc định
 * theo bộ lọc đang chọn) rồi xuất mọi sản phẩm khớp ra Excel.
 */
@Component({
  selector: 'ob-product-export-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, SelectModule],
  template: `
    <p-dialog
      header="Xuất danh sách sản phẩm"
      [visible]="visible()"
      (visibleChange)="visible.set($event)"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(28rem, 95vw)' }"
    >
      <div class="mb-4 flex items-start gap-3">
        <span class="ob-tile-icon ob-tile-icon-success" aria-hidden="true">
          <i class="pi pi-file-excel"></i>
        </span>
        <p class="ob-note">Xuất mọi sản phẩm thuộc loại, danh mục đã chọn ra file Excel.</p>
      </div>
      <div class="ob-form">
        <div class="ob-field">
          <label class="ob-label" for="export-kind">Loại sản phẩm</label>
          <p-select
            inputId="export-kind"
            ariaLabel="Loại sản phẩm"
            appendTo="body"
            [options]="kinds"
            optionLabel="label"
            optionValue="value"
            [ngModel]="kind()"
            (ngModelChange)="setKind($event)"
          />
        </div>
        <div class="ob-field">
          <label class="ob-label" for="export-category">Danh mục</label>
          <p-select
            inputId="export-category"
            ariaLabel="Danh mục"
            appendTo="body"
            [options]="categories()"
            optionLabel="label"
            optionValue="value"
            [disabled]="kind() === null"
            [ngModel]="category()"
            (ngModelChange)="category.set($event)"
          />
          <small class="ob-help">Chọn loại sản phẩm để lọc theo danh mục</small>
        </div>
      </div>
      <ng-template #footer>
        <p-button label="Đóng" severity="secondary" [text]="true" (onClick)="visible.set(false)" />
        <p-button
          label="Xuất Excel"
          icon="pi pi-file-excel"
          [loading]="busy()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class ProductExportDialog {
  readonly busy = input(false);
  readonly exportTo = output<ExportChoice>();

  protected readonly visible = signal(false);
  protected readonly kind = signal<ProductKind | null>(null);
  protected readonly category = signal<BookCategory | StationeryType | null>(null);
  protected readonly kinds = [{ label: 'Tất cả sản phẩm', value: null }, ...PRODUCT_KINDS];
  protected readonly categories = computed(() => [
    { label: 'Tất cả danh mục', value: null },
    ...categoriesOf(this.kind()),
  ]);

  open(kind: ProductKind | null, category: BookCategory | StationeryType | null): void {
    this.kind.set(kind);
    this.category.set(kind ? category : null);
    this.visible.set(true);
  }

  close(): void {
    this.visible.set(false);
  }

  protected setKind(kind: ProductKind | null): void {
    this.kind.set(kind);
    this.category.set(null);
  }

  protected submit(): void {
    this.exportTo.emit({ kind: this.kind(), category: this.category() });
  }
}
