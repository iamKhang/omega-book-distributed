import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { DrawerModule } from 'primeng/drawer';
import { InputTextModule } from 'primeng/inputtext';
import { TableModule } from 'primeng/table';
import { firstValueFrom } from 'rxjs';

import { CanDirective } from '../../../core/access/can.directive';
import { SupplierControllerService } from '../../../core/api/endpoints/supplier-controller/supplier-controller.service';
import type { SupplierDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { localPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import {
  FieldErrors,
  SupplierFormValue,
  percent,
  supplierFormOf,
  supplierRequest,
  validateSupplier,
} from '../data/reference-forms';

/**
 * Màn hình Nhà cung cấp (SuppliersView của máy quầy): liên hệ, chiết khấu sách mặc định, số ngày
 * nợ; thêm, sửa cần SUPPLIER_EDIT. Máy quầy không có xoá nhà cung cấp.
 */
@Component({
  selector: 'ob-suppliers-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DialogModule,
    DrawerModule,
    InputTextModule,
    TableModule,
    CanDirective,
    ListRow,
    ListView,
    PageHeader,
  ],
  templateUrl: './suppliers-page.html',
})
export class SuppliersPage {
  private readonly api = inject(SupplierControllerService);
  private readonly notifier = inject(Notifier);

  protected readonly list = new PagedList<SupplierDto, Record<string, never>>(
    async (query, page, size) =>
      localPage(
        await firstValueFrom(
          this.api.supplierList({ search: query.text ?? undefined }, { context: silentErrors() }),
        ),
        page,
        size,
      ),
    {},
  );

  protected readonly selected = signal<SupplierDto | null>(null);
  protected readonly detailOpen = signal(false);
  protected readonly formOpen = signal(false);
  protected readonly editing = signal<SupplierDto | null>(null);
  protected readonly value = signal<SupplierFormValue>(supplierFormOf(null));
  protected readonly errors = signal<FieldErrors>({});
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly number = formatNumber;
  protected readonly percent = percent;

  constructor() {
    void this.list.searchNow();
  }

  protected open(supplier: SupplierDto): void {
    this.selected.set(supplier);
    this.detailOpen.set(true);
  }

  protected openForm(supplier: SupplierDto | null): void {
    this.editing.set(supplier);
    this.value.set(supplierFormOf(supplier));
    this.errors.set({});
    this.error.set(null);
    this.formOpen.set(true);
  }

  protected patch(change: Partial<SupplierFormValue>): void {
    this.value.update((current) => ({ ...current, ...change }));
  }

  protected async submit(): Promise<void> {
    const errors = validateSupplier(this.value());
    this.errors.set(errors);
    if (Object.keys(errors).length > 0 || this.saving()) {
      return;
    }
    const editing = this.editing();
    const request = supplierRequest(this.value());
    this.saving.set(true);
    this.error.set(null);
    try {
      const supplier = await firstValueFrom(
        editing
          ? this.api.supplierUpdate(editing.supplierId!, request, { context: silentErrors() })
          : this.api.supplierCreate(request, { context: silentErrors() }),
      );
      this.formOpen.set(false);
      this.notifier.success(
        editing
          ? `Đã cập nhật nhà cung cấp ${supplier.supplierId}`
          : `Đã thêm nhà cung cấp ${supplier.supplierId}`,
      );
      if (editing) {
        await this.list.reload();
      } else {
        await this.list.searchFor(supplier.supplierId!);
      }
      this.open(supplier);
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
