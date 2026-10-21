import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TextareaModule } from 'primeng/textarea';
import { firstValueFrom } from 'rxjs';

import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import { ProductImageControllerService } from '../../../core/api/endpoints/product-image-controller/product-image-controller.service';
import type { BrandDto, CatalogLimitsDto, ProductDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { Field } from '../../../shared/ui/field';
import {
  BOOK_CATEGORIES,
  BOOK_ORIGINS,
  PRODUCT_KINDS,
  STATIONERY_TYPES,
} from '../../../shared/utils/catalog-labels';
import { GalleryModel } from '../data/gallery';
import { DEFAULT_LIMITS } from '../data/image-check';
import {
  ProductErrors,
  ProductForm,
  emptyProductForm,
  productForm,
  productRequest,
  validateProduct,
} from '../data/product-form';
import { SaverApi, saveProduct } from '../data/product-saver';
import { ProductGallery } from './product-gallery';

/**
 * Hộp thoại thêm, sửa sản phẩm (ProductEditor của máy quầy): loại (khoá khi sửa), thông tin chung,
 * chi tiết theo loại, ảnh. Lưu theo thứ tự của ProductSaver; lưu xong một phần thì báo bước lỗi.
 */
@Component({
  selector: 'ob-product-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    CheckboxModule,
    DialogModule,
    InputTextModule,
    SelectModule,
    SelectButtonModule,
    TextareaModule,
    Field,
    ProductGallery,
  ],
  templateUrl: './product-editor.html',
  styles: `
    .ob-editor-images {
      align-self: start;
      padding: 1rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface-muted);
    }
    .ob-editor-fact {
      display: flex;
      flex-direction: column;
      gap: 0.15rem;
      padding: 0.65rem 0.85rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
      background: var(--ob-surface-muted);
    }
  `,
})
export class ProductEditor {
  private readonly products = inject(ProductControllerService);
  private readonly images = inject(ProductImageControllerService);
  private readonly notifier = inject(Notifier);

  readonly brands = input<BrandDto[]>([]);
  readonly limits = input<CatalogLimitsDto>(DEFAULT_LIMITS);
  readonly saved = output<{ product: ProductDto; created: boolean }>();

  protected readonly visible = signal(false);
  protected readonly editing = signal<ProductDto | null>(null);
  protected readonly value = signal<ProductForm>(emptyProductForm('BOOK'));
  protected readonly errors = signal<ProductErrors>({});
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly gallery = signal(new GalleryModel());

  protected readonly kinds = PRODUCT_KINDS;
  protected readonly categories = BOOK_CATEGORIES;
  protected readonly origins = BOOK_ORIGINS;
  protected readonly types = STATIONERY_TYPES;
  protected readonly covers = [
    { label: 'Bìa mềm', value: false },
    { label: 'Bìa cứng', value: true },
  ];
  protected readonly brandOptions = computed(() =>
    this.brands().map((b) => ({
      label: b.country ? `${b.name} (${b.country})` : (b.name ?? ''),
      value: b.brandId,
    })),
  );
  protected readonly title = computed(() => {
    const product = this.editing();
    return product ? `Sửa sản phẩm ${product.productId}` : 'Thêm sản phẩm';
  });
  protected readonly thisYear = new Date().getFullYear();
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;

  open(product: ProductDto | null): void {
    this.editing.set(product);
    this.value.set(product ? productForm(product) : emptyProductForm('BOOK'));
    this.gallery.set(new GalleryModel(product?.imageIds ?? []));
    this.errors.set({});
    this.error.set(null);
    this.visible.set(true);
  }

  protected patch(change: Partial<ProductForm>): void {
    this.value.update((current) => ({ ...current, ...change }));
  }

  protected err(key: string): string {
    return this.errors()[key] ?? '';
  }

  protected async submit(): Promise<void> {
    if (this.saving()) {
      return;
    }
    const value = this.value();
    const errors = validateProduct(value, this.thisYear);
    this.errors.set(errors);
    this.error.set(null);
    if (Object.keys(errors).length > 0) {
      this.error.set('Hãy sửa các ô báo lỗi trước khi lưu.');
      return;
    }
    const editing = this.editing();
    const gallery = this.gallery();
    this.saving.set(true);
    try {
      const result = await saveProduct(
        this.api(),
        editing?.productId ?? null,
        productRequest(value),
        gallery.saved(),
        gallery.slots(),
      );
      const id = result.product.productId!;
      this.visible.set(false);
      if (result.failedStep) {
        this.notifier.warn(
          `Đã lưu sản phẩm ${id} nhưng bước ${result.failedStep} bị lỗi: ${describe(toProblem(result.error))}`,
          'Hãy mở lại sản phẩm để kiểm tra ảnh.',
        );
      } else {
        this.notifier.success(editing ? `Đã cập nhật sản phẩm ${id}` : `Đã thêm sản phẩm ${id}`);
      }
      this.saved.emit({ product: result.product, created: !editing });
    } catch (error) {
      const problem = toProblem(error);
      if (error instanceof HttpErrorResponse && Object.keys(problem.fieldErrors).length > 0) {
        this.errors.set({ ...problem.fieldErrors });
        this.error.set(problem.message || 'Hãy sửa các ô báo lỗi trước khi lưu.');
      } else {
        this.error.set(describe(problem));
      }
    } finally {
      this.saving.set(false);
    }
  }

  private api(): SaverApi {
    const options = { context: silentErrors() };
    return {
      create: (request) => firstValueFrom(this.products.productCreate(request, options)),
      update: (id, request) => firstValueFrom(this.products.productUpdate(id, request, options)),
      deleteImage: (id, imageId) =>
        firstValueFrom(this.images.productImageDelete(id, imageId, options)),
      addImage: async (id, file) =>
        (await firstValueFrom(this.images.productImageAdd(id, file, options))).imageId!,
      reorder: async (id, imageIds) => {
        await firstValueFrom(this.images.productImageReorder(id, { imageIds }, options));
      },
      product: (id) => firstValueFrom(this.products.productProduct(id, options)),
    };
  }
}
