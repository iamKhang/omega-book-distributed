import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { DrawerModule } from 'primeng/drawer';
import { InputTextModule } from 'primeng/inputtext';
import { TableModule } from 'primeng/table';
import { firstValueFrom } from 'rxjs';

import { CanDirective } from '../../../core/access/can.directive';
import { BrandControllerService } from '../../../core/api/endpoints/brand-controller/brand-controller.service';
import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import type { BrandDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { Field } from '../../../shared/ui/field';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { localPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { initials } from '../../../shared/utils/text';
import {
  BrandFormValue,
  FieldErrors,
  brandFormOf,
  brandRequest,
  validateBrand,
} from '../data/reference-forms';

/**
 * Màn hình Thương hiệu (BrandsView của máy quầy): danh sách, chi tiết (số văn phòng phẩm của
 * thương hiệu), thêm, sửa (quyền BRAND_EDIT). Máy quầy không có xoá thương hiệu.
 */
@Component({
  selector: 'ob-brands-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DialogModule,
    DrawerModule,
    InputTextModule,
    TableModule,
    Badge,
    CanDirective,
    DetailHeader,
    Field,
    ListRow,
    ListView,
    PageHeader,
  ],
  templateUrl: './brands-page.html',
  styles: `
    .ob-brand-count {
      display: flex;
      align-items: center;
      gap: 0.875rem;
      padding: 1rem 1.25rem;
    }
    .ob-brand-count-value {
      color: var(--ob-text-primary);
      font-size: var(--ob-text-xl);
      font-weight: 700;
      line-height: 1.2;
    }
  `,
})
export class BrandsPage {
  private readonly api = inject(BrandControllerService);
  private readonly products = inject(ProductControllerService);
  private readonly notifier = inject(Notifier);

  protected readonly list = new PagedList<BrandDto, Record<string, never>>(
    async (query, page, size) =>
      localPage(
        await firstValueFrom(
          this.api.brandList({ search: query.text ?? undefined }, { context: silentErrors() }),
        ),
        page,
        size,
      ),
    {},
  );

  protected readonly selected = signal<BrandDto | null>(null);
  protected readonly detailOpen = signal(false);
  /** Số văn phòng phẩm của thương hiệu; -1 nếu không đếm được, `null` khi đang đếm. */
  protected readonly productCount = signal<number | null>(null);

  protected readonly formOpen = signal(false);
  protected readonly editing = signal<BrandDto | null>(null);
  protected readonly value = signal<BrandFormValue>(brandFormOf(null));
  protected readonly errors = signal<FieldErrors>({});
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly number = formatNumber;

  private countRequest = 0;

  constructor() {
    void this.list.searchNow();
  }

  protected open(brand: BrandDto): void {
    this.selected.set(brand);
    this.detailOpen.set(true);
    void this.count(brand.brandId!);
  }

  private async count(brandId: string): Promise<void> {
    const request = ++this.countRequest;
    this.productCount.set(null);
    try {
      const page = await firstValueFrom(
        this.products.productSearch(
          { kind: 'STATIONERY', brandId, page: 0, size: 1 },
          { context: silentErrors() },
        ),
      );
      if (request === this.countRequest) {
        this.productCount.set(page.totalElements ?? 0);
      }
    } catch {
      if (request === this.countRequest) {
        this.productCount.set(-1);
      }
    }
  }

  protected avatar(brand: BrandDto): string {
    return initials(brand.name) || '?';
  }

  protected openForm(brand: BrandDto | null): void {
    this.editing.set(brand);
    this.value.set(brandFormOf(brand));
    this.errors.set({});
    this.error.set(null);
    this.formOpen.set(true);
  }

  protected patch(change: Partial<BrandFormValue>): void {
    this.value.update((current) => ({ ...current, ...change }));
  }

  protected async submit(): Promise<void> {
    const errors = validateBrand(this.value());
    this.errors.set(errors);
    if (Object.keys(errors).length > 0 || this.saving()) {
      return;
    }
    const editing = this.editing();
    const request = brandRequest(this.value());
    this.saving.set(true);
    this.error.set(null);
    try {
      const brand = await firstValueFrom(
        editing
          ? this.api.brandUpdate(editing.brandId!, request, { context: silentErrors() })
          : this.api.brandCreate(request, { context: silentErrors() }),
      );
      this.formOpen.set(false);
      this.notifier.success(
        editing
          ? `Đã cập nhật thương hiệu ${brand.brandId}`
          : `Đã thêm thương hiệu ${brand.brandId}`,
      );
      if (editing) {
        await this.list.reload();
      } else {
        await this.list.searchFor(brand.brandId!);
      }
      this.open(brand);
    } catch (error) {
      const problem = toProblem(error);
      if (Object.keys(problem.fieldErrors).length > 0) {
        this.errors.set({ ...problem.fieldErrors });
      } else {
        this.error.set(describe(problem));
      }
    } finally {
      this.saving.set(false);
    }
  }
}
