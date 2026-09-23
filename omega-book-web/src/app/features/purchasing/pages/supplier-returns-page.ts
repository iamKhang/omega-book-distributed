import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';

import { CanDirective } from '../../../core/access/can.directive';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { StockLines } from '../../../shared/ui/stock-lines';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { orDash } from '../../../shared/utils/stock-text';
import { SupplierReturnDialog } from '../components/supplier-return-dialog';
import { SupplierReturnsStore } from '../data/supplier-returns.store';

/** Trả hàng nhà cung cấp (SupplierReturnsView của máy quầy). */
@Component({
  selector: 'ob-supplier-returns-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    TableModule,
    CanDirective,
    DocFilters,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
    StockLines,
    SupplierReturnDialog,
  ],
  providers: [SupplierReturnsStore, ConfirmationService],
  template: `
    <ob-page-header
      title="Trả hàng nhà cung cấp"
      subtitle="Xuất kho ngay khi lập phiếu, trừ vào công nợ nhà cung cấp"
    >
      <p-button
        *obCan="'SUPPLIER_RETURN_CREATE'"
        label="Lập phiếu trả hàng"
        icon="pi pi-plus"
        data-testid="supplier-return-create"
        [loading]="store.opening()"
        (onClick)="store.startCreate()"
      />
    </ob-page-header>

    <ob-list-view
      [list]="list"
      searchHint="Mã phiếu trả hàng"
      emptyTitle="Chưa có phiếu trả hàng"
      emptyDetail="Trả hàng lỗi hoặc sách hết thời vụ cho nhà cung cấp; công nợ được trừ tương ứng."
      emptyIcon="pi-reply"
    >
      <ng-container filters>
        <ob-doc-filters
          view="SUPPLIER_RETURN_VIEW"
          [suppliers]="true"
          [value]="list.filters()"
          (changed)="setFilters($event)"
        />
      </ng-container>
      <p-table
        [value]="list.items()"
        dataKey="supplierReturnId"
        styleClass="text-sm"
        [rowHover]="true"
      >
        <ng-template #header>
          <tr>
            <th>Mã phiếu</th>
            <th>Ngày lập</th>
            <th>Nhà cung cấp</th>
            <th>Cửa hàng</th>
            <th>Người lập</th>
            <th>Lí do</th>
            <th class="text-right">Giá trị</th>
          </tr>
        </ng-template>
        <ng-template #body let-r>
          <tr
            obListRow
            (rowOpen)="store.open(r)"
            [class.p-highlight]="detail.selectedId() === r.supplierReturnId"
            [attr.data-testid]="'supplier-return-row-' + r.supplierReturnId"
          >
            <td class="whitespace-nowrap">{{ r.supplierReturnId }}</td>
            <td class="whitespace-nowrap">{{ date(r.createdAt, 'datetime') }}</td>
            <td>{{ r.supplierName }}</td>
            <td>{{ r.storeName }}</td>
            <td>{{ r.employeeName }}</td>
            <td>{{ r.reason }}</td>
            <td class="text-right whitespace-nowrap">{{ money(r.total) }}</td>
          </tr>
        </ng-template>
      </p-table>
    </ob-list-view>

    <p-drawer
      position="right"
      [visible]="detail.open()"
      (visibleChange)="$event ? null : detail.close()"
      [header]="'Phiếu trả hàng ' + (detail.selectedId() ?? '')"
      styleClass="w-full md:w-[38rem]"
    >
      @if (detail.selected(); as r) {
        <div class="flex flex-col gap-4" data-testid="supplier-return-detail">
          <div>
            <h3 class="text-lg font-semibold">{{ r.supplierReturnId }}</h3>
            <p class="ob-muted text-sm">
              {{ r.supplierName }} · {{ date(r.createdAt, 'datetime') }}
            </p>
          </div>
          <ob-money-box
            label="Giá trị trừ công nợ"
            [value]="money(r.total)"
            testId="supplier-return-total"
          />
          <section>
            <h4 class="ob-section-title">Thông tin</h4>
            <dl class="ob-detail-grid">
              <div>
                <dt>Nhà cung cấp</dt>
                <dd>{{ r.supplierId }} - {{ r.supplierName }}</dd>
              </div>
              <div>
                <dt>Cửa hàng</dt>
                <dd>{{ r.storeName }}</dd>
              </div>
              <div>
                <dt>Người lập</dt>
                <dd>{{ orDash(r.employeeName) }}</dd>
              </div>
              <div class="ob-wide">
                <dt>Lí do</dt>
                <dd>{{ orDash(r.reason) }}</dd>
              </div>
            </dl>
          </section>
          <section>
            <h4 class="ob-section-title">Dòng hàng ({{ (r.lines ?? []).length }})</h4>
            <ob-stock-lines [lines]="r.lines ?? []" testId="supplier-return-lines" />
          </section>
        </div>
      } @else if (detail.loadError(); as error) {
        <p class="ob-danger text-sm" role="alert">Không tải được phiếu trả hàng: {{ error }}</p>
      } @else {
        <ob-loading-state text="Đang tải phiếu trả hàng..." />
      }
    </p-drawer>

    <ob-supplier-return-dialog
      [suppliers]="store.creating()"
      (created)="store.created($event)"
      (cancelled)="store.closeCreate()"
    />
    <p-confirmdialog />
  `,
})
export class SupplierReturnsPage {
  protected readonly store = inject(SupplierReturnsStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly money = formatMoney;
  protected readonly date = formatDate;
  protected readonly orDash = orDash;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }
}
