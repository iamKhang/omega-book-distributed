import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { BrandControllerService } from '../../../core/api/endpoints/brand-controller/brand-controller.service';
import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import type {
  BookCategory,
  ProductDto,
  ProductKind,
  ProductSearchParams,
  StationeryType,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import {
  BOOK_CATEGORIES,
  PRODUCT_KINDS,
  STATIONERY_TYPES,
} from '../../../shared/utils/catalog-labels';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';

interface Option<V> {
  readonly label: string;
  readonly value: V | null;
}

function withAll<V>(choices: readonly { label: string; value: V }[]): Option<V>[] {
  return [{ label: 'Tất cả', value: null }, ...choices];
}

/** Điều kiện lọc thành tham số tìm sản phẩm; `null` nếu không chọn điều kiện nào. */
export function filterParams(filter: {
  kind: ProductKind | null;
  name: string;
  category: BookCategory | null;
  publisher: string;
  stationery: StationeryType | null;
  brandId: string | null;
}): Omit<ProductSearchParams, 'page' | 'size'> | null {
  const params: Omit<ProductSearchParams, 'page' | 'size'> = {};
  if (filter.kind) params.kind = filter.kind;
  if (filter.name.trim()) params.name = filter.name.trim();
  if (filter.category) params.bookCategory = filter.category;
  if (filter.publisher.trim()) params.publisher = filter.publisher.trim();
  if (filter.stationery) params.stationeryType = filter.stationery;
  if (filter.brandId) params.brandId = filter.brandId;
  return Object.keys(params).length === 0 ? null : params;
}

/**
 * Thêm sản phẩm theo bộ lọc (ProductFilterDialog của máy quầy): loại, tên, danh mục sách, nhà xuất
 * bản, loại văn phòng phẩm, thương hiệu; lấy hết mọi trang khớp bộ lọc.
 */
@Component({
  selector: 'ob-product-filter-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, SelectModule],
  template: `
    <p-dialog
      header="Thêm sản phẩm theo bộ lọc"
      [visible]="visible()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(36rem, 95vw)' }"
    >
      @if (visible()) {
        <div class="grid gap-3 sm:grid-cols-2" data-testid="product-filter-dialog">
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="filter-kind">Loại sản phẩm</label>
            <p-select
              appendTo="body"
              inputId="filter-kind"
              ariaLabel="Loại sản phẩm"
              [options]="kinds"
              optionLabel="label"
              optionValue="value"
              [ngModel]="kind()"
              (ngModelChange)="kind.set($event)"
            />
          </div>
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="filter-name">Tên chứa</label>
            <input
              pInputText
              id="filter-name"
              autocomplete="off"
              [ngModel]="name()"
              (ngModelChange)="name.set($event)"
            />
          </div>
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="filter-category">Danh mục sách</label>
            <p-select
              appendTo="body"
              inputId="filter-category"
              ariaLabel="Danh mục sách"
              [options]="categories"
              optionLabel="label"
              optionValue="value"
              [ngModel]="category()"
              (ngModelChange)="category.set($event)"
            />
          </div>
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="filter-publisher">Nhà xuất bản chứa</label>
            <input
              pInputText
              id="filter-publisher"
              autocomplete="off"
              [ngModel]="publisher()"
              (ngModelChange)="publisher.set($event)"
            />
          </div>
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="filter-stationery">Loại văn phòng phẩm</label>
            <p-select
              appendTo="body"
              inputId="filter-stationery"
              ariaLabel="Loại văn phòng phẩm"
              [options]="stationeryTypes"
              optionLabel="label"
              optionValue="value"
              [ngModel]="stationery()"
              (ngModelChange)="stationery.set($event)"
            />
          </div>
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="filter-brand">Thương hiệu</label>
            <p-select
              appendTo="body"
              inputId="filter-brand"
              ariaLabel="Thương hiệu"
              [options]="brands()"
              optionLabel="label"
              optionValue="value"
              [filter]="brands().length > 8"
              [ngModel]="brandId()"
              (ngModelChange)="brandId.set($event)"
            />
          </div>
        </div>
        @if (error(); as message) {
          <p class="ob-field-error mt-2" role="alert" data-testid="product-filter-error">
            {{ message }}
          </p>
        }
      }
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="cancelled.emit()"
        />
        <p-button
          label="Thêm"
          icon="pi pi-plus"
          data-testid="product-filter-submit"
          [loading]="loading()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class ProductFilterDialog {
  readonly visible = input(false);
  readonly found = output<ProductDto[]>();
  readonly cancelled = output<void>();

  private readonly products = inject(ProductControllerService);
  private readonly brandsApi = inject(BrandControllerService);
  private readonly notifier = inject(Notifier);

  protected readonly kinds = withAll(PRODUCT_KINDS);
  protected readonly categories = withAll(BOOK_CATEGORIES);
  protected readonly stationeryTypes = withAll(STATIONERY_TYPES);
  protected readonly brands = signal<Option<string>[]>(withAll<string>([]));

  protected readonly kind = signal<ProductKind | null>(null);
  protected readonly name = signal('');
  protected readonly category = signal<BookCategory | null>(null);
  protected readonly publisher = signal('');
  protected readonly stationery = signal<StationeryType | null>(null);
  protected readonly brandId = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly loading = signal(false);
  private brandsLoaded = false;

  constructor() {
    effect(() => {
      if (this.visible()) {
        untracked(() => {
          this.kind.set(null);
          this.name.set('');
          this.category.set(null);
          this.publisher.set('');
          this.stationery.set(null);
          this.brandId.set(null);
          this.error.set(null);
          this.loading.set(false);
          if (!this.brandsLoaded) {
            void this.loadBrands();
          }
        });
      }
    });
  }

  private async loadBrands(): Promise<void> {
    try {
      const list = await firstValueFrom(this.brandsApi.brandList({}, { context: silentErrors() }));
      this.brandsLoaded = true;
      this.brands.set(
        withAll(list.map((b) => ({ label: b.name ?? b.brandId ?? '', value: b.brandId ?? '' }))),
      );
    } catch (error) {
      this.notifier.error('Không tải được thương hiệu', toProblem(error).message);
    }
  }

  protected async submit(): Promise<void> {
    if (this.loading()) {
      return;
    }
    const params = filterParams({
      kind: this.kind(),
      name: this.name(),
      category: this.category(),
      publisher: this.publisher(),
      stationery: this.stationery(),
      brandId: this.brandId(),
    });
    if (!params) {
      this.error.set('Hãy chọn ít nhất một điều kiện lọc');
      return;
    }
    this.error.set(null);
    this.loading.set(true);
    try {
      const all = await collectPages<ProductDto>(async (page) =>
        toPage(
          await firstValueFrom(
            this.products.productSearch(
              { ...params, page, size: MAX_PAGE_SIZE },
              { context: silentErrors() },
            ),
          ),
        ),
      );
      this.found.emit(all);
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.loading.set(false);
    }
  }
}
