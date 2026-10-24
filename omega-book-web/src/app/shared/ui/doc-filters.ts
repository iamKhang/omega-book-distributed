import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { SelectModule } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { StockControllerService } from '../../core/api/endpoints/stock-controller/stock-controller.service';
import { SupplierControllerService } from '../../core/api/endpoints/supplier-controller/supplier-controller.service';
import type { Permission } from '../../core/api/model';
import { silentErrors } from '../../core/errors/http-context';
import { Notifier } from '../../core/errors/notifier';
import { toProblem } from '../../core/errors/problem';
import { Choice } from '../utils/catalog-labels';
import { DateRange } from '../utils/date-range';
import { DocFilterValue } from '../utils/doc-query';
import { StoreScope } from '../utils/store-scope';
import { DateRangeFilter } from './date-range-filter';

interface Option {
  readonly label: string;
  readonly value: string | null;
}

/**
 * Bộ lọc của danh sách chứng từ kho (DocFilters của máy quầy): trạng thái, nhà cung cấp, cửa hàng
 * (chỉ khi xem được ở hơn một cửa hàng), khoảng ngày. Nhà cung cấp, cửa hàng nạp từ máy chủ khi màn
 * hình mở, không chặn danh sách.
 */
@Component({
  selector: 'ob-doc-filters',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, SelectModule, DateRangeFilter],
  host: { class: 'contents' },
  template: `
    @if (statuses(); as list) {
      <p-select
        appendTo="body"
        inputId="filter-status"
        ariaLabel="Trạng thái"
        [options]="statusOptions()"
        optionLabel="label"
        optionValue="value"
        [ngModel]="value().status"
        (ngModelChange)="changed.emit({ status: $event })"
      />
    }
    @if (suppliers()) {
      <p-select
        appendTo="body"
        inputId="filter-supplier"
        ariaLabel="Nhà cung cấp"
        [options]="supplierOptions()"
        optionLabel="label"
        optionValue="value"
        [filter]="supplierOptions().length > 8"
        [ngModel]="value().supplierId"
        (ngModelChange)="changed.emit({ supplierId: $event })"
      />
    }
    @if (chooseStore) {
      <p-select
        appendTo="body"
        inputId="filter-store"
        ariaLabel="Cửa hàng"
        [options]="storeOptions()"
        optionLabel="label"
        optionValue="value"
        [ngModel]="value().storeId"
        (ngModelChange)="changed.emit({ storeId: $event })"
      />
    }
    @if (dates()) {
      <ob-date-range-filter
        [name]="dateName()"
        [from]="value().from"
        [to]="value().to"
        (rangeChange)="setDates($event)"
      />
    }
  `,
})
export class DocFilters implements OnInit {
  /** Quyền xem loại chứng từ (để biết các cửa hàng được lọc). */
  readonly view = input.required<Permission>();
  /** Các trạng thái để lọc (`null`: không có ô trạng thái). */
  readonly statuses = input<readonly Choice<string>[] | null>(null);
  /** Có lọc theo nhà cung cấp. */
  readonly suppliers = input(false);
  readonly dateName = input('Ngày');
  /** Có lọc theo khoảng ngày (danh sách nhân viên thì không). */
  readonly dates = input(true);
  readonly value = input.required<DocFilterValue>();
  readonly changed = output<Partial<DocFilterValue>>();

  private readonly scope = inject(StoreScope);
  private readonly supplierApi = inject(SupplierControllerService);
  private readonly stockApi = inject(StockControllerService);
  private readonly notifier = inject(Notifier);

  protected chooseStore = false;
  protected readonly supplierOptions = signal<Option[]>([
    { label: 'Nhà cung cấp: Tất cả', value: null },
  ]);
  protected readonly storeOptions = signal<Option[]>([{ label: 'Cửa hàng: Tất cả', value: null }]);

  protected statusOptions(): Option[] {
    return [{ label: 'Trạng thái: Tất cả', value: null }, ...(this.statuses() ?? [])];
  }

  ngOnInit(): void {
    this.chooseStore = this.scope.canChoose(this.view());
    if (this.suppliers()) {
      void this.loadSuppliers();
    }
    if (this.chooseStore) {
      void this.loadStores();
    }
  }

  protected setDates(range: DateRange): void {
    this.changed.emit({ from: range.from, to: range.to });
  }

  private async loadSuppliers(): Promise<void> {
    try {
      const list = await firstValueFrom(
        this.supplierApi.supplierList({}, { context: silentErrors() }),
      );
      this.supplierOptions.set([
        { label: 'Nhà cung cấp: Tất cả', value: null },
        ...list.map((s) => ({ label: `${s.supplierId} - ${s.name}`, value: s.supplierId ?? null })),
      ]);
    } catch (error) {
      this.notifier.error('Không tải được danh sách nhà cung cấp', toProblem(error).message);
    }
  }

  private async loadStores(): Promise<void> {
    try {
      const list = await firstValueFrom(this.stockApi.stockStores({ context: silentErrors() }));
      this.storeOptions.set([
        { label: 'Cửa hàng: Tất cả', value: null },
        ...this.scope.choices(this.view(), list),
      ]);
    } catch (error) {
      this.notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
    }
  }
}
