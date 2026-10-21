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
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { StockLines } from '../../../shared/ui/stock-lines';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { orDash } from '../../../shared/utils/stock-text';
import { SupplierReturnDialog } from '../components/supplier-return-dialog';
import { SupplierReturnsStore } from '../data/supplier-returns.store';
import { TagModule } from 'primeng/tag';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { initials } from '../../../shared/utils/text';

/** Trả hàng nhà cung cấp (SupplierReturnsView của máy quầy). */
@Component({
  selector: 'ob-supplier-returns-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    TagModule,
    DetailHeader,
    ErrorState,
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
  styleUrl: '../documents.css',
  template: `
    <ob-page-header
      title="Trả hàng nhà cung cấp"
      subtitle="Xuất kho ngay khi lập phiếu, trừ vào công nợ nhà cung cấp"
      icon="pi-reply"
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
            <th>Nhà cung cấp</th>
            <th>Người lập</th>
            <th>Lí do</th>
            <th class="ob-num">Giá trị</th>
          </tr>
        </ng-template>
        <ng-template #body let-r>
          <tr
            obListRow
            (rowOpen)="store.open(r)"
            [class.p-highlight]="detail.selectedId() === r.supplierReturnId"
            [attr.data-testid]="'supplier-return-row-' + r.supplierReturnId"
          >
            <td>
              <span class="ob-cell-code">{{ r.supplierReturnId }}</span>
              <span class="ob-cell-sub">{{ date(r.createdAt, 'datetime') }}</span>
            </td>
            <td>
              <span class="font-medium">{{ r.supplierName }}</span>
              <span class="ob-cell-sub">{{ r.storeName }}</span>
            </td>
            <td>
              <span class="ob-cell-person">
                <span class="ob-avatar ob-avatar-xs" aria-hidden="true">{{
                  initials(r.employeeName)
                }}</span>
                {{ r.employeeName }}
              </span>
            </td>
            <td class="max-w-80">{{ r.reason }}</td>
            <td class="ob-num ob-cell-strong">{{ money(r.total) }}</td>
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
        <div class="ob-doc" data-testid="supplier-return-detail">
          <div class="ob-doc-hero">
            <ob-detail-header
              icon="pi-reply"
              [title]="r.supplierReturnId ?? ''"
              [subtitle]="r.supplierName ?? ''"
            >
              <ng-container badges>
                <p-tag value="Đã xuất kho" severity="success" />
              </ng-container>
            </ob-detail-header>
            <ul class="ob-doc-meta" aria-label="Tóm tắt phiếu trả hàng">
              <li><i class="pi pi-building" aria-hidden="true"></i>{{ r.storeName }}</li>
              @if (r.employeeName) {
                <li><i class="pi pi-user" aria-hidden="true"></i>{{ r.employeeName }}</li>
              }
              <li>
                <i class="pi pi-calendar" aria-hidden="true"></i>{{ date(r.createdAt, 'datetime') }}
              </li>
            </ul>
            <ob-money-box
              label="Giá trị trừ công nợ"
              [value]="money(r.total)"
              testId="supplier-return-total"
            />
          </div>
          <section class="ob-doc-panel">
            <div class="ob-doc-panel-head">
              <h4 class="ob-section-title">Dòng hàng</h4>
              <span class="ob-doc-count">{{ (r.lines ?? []).length }}</span>
            </div>
            <div class="ob-doc-scroll px-2">
              <ob-stock-lines [lines]="r.lines ?? []" testId="supplier-return-lines" />
            </div>
          </section>
          <section class="ob-doc-panel">
            <div class="ob-doc-panel-head"><h4 class="ob-section-title">Thông tin</h4></div>
            <div class="ob-doc-panel-body">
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
            </div>
          </section>
        </div>
      } @else if (detail.loadError(); as error) {
        <ob-error-state
          [compact]="true"
          title="Không tải được phiếu trả hàng"
          [message]="error"
          (retry)="retry()"
        />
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
  protected readonly initials = initials;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected retry(): void {
    const id = this.detail.selectedId();
    if (id) {
      void this.detail.show(id);
    }
  }
}
