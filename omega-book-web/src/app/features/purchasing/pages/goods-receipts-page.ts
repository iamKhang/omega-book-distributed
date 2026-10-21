import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';

import { CanDirective } from '../../../core/access/can.directive';
import type { GoodsReceiptDto } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { blankZero, orDash } from '../../../shared/utils/stock-text';
import { OrderChooser } from '../components/order-chooser';
import { ReceiveGoodsDialog } from '../components/receive-goods-dialog';
import { GoodsReceiptsStore } from '../data/goods-receipts.store';
import { TagModule } from 'primeng/tag';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { initials } from '../../../shared/utils/text';

/**
 * Phiếu nhập kho (GoodsReceiptsView của máy quầy): xem các lần nhận hàng; "Nhận hàng theo đơn" cho
 * người có GOODS_RECEIPT_CREATE.
 */
@Component({
  selector: 'ob-goods-receipts-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    TagModule,
    DetailHeader,
    ErrorState,
    ButtonModule,
    DrawerModule,
    TableModule,
    CanDirective,
    DocFilters,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
    OrderChooser,
    ReceiveGoodsDialog,
  ],
  providers: [GoodsReceiptsStore],
  styleUrl: '../documents.css',
  template: `
    <ob-page-header
      title="Phiếu nhập kho"
      subtitle="Mỗi lần nhận hàng theo đơn là một phiếu: cộng kho, tính lại giá vốn, ghi nợ nhà cung cấp"
      icon="pi-download"
    >
      <p-button
        *obCan="'GOODS_RECEIPT_CREATE'"
        label="Nhận hàng theo đơn"
        icon="pi pi-download"
        data-testid="receipt-create"
        [loading]="store.loadingWaiting() || store.receive.opening()"
        (onClick)="store.chooseOrder()"
      />
    </ob-page-header>

    <ob-list-view
      [list]="list"
      searchHint="Mã phiếu hoặc mã đơn"
      emptyTitle="Chưa có phiếu nhập kho"
      emptyDetail="Phiếu được lập khi nhận hàng theo một đơn đặt hàng đã đặt."
      emptyIcon="pi-download"
    >
      <ng-container filters>
        <ob-doc-filters
          view="GOODS_RECEIPT_VIEW"
          [suppliers]="true"
          [value]="list.filters()"
          (changed)="setFilters($event)"
        />
      </ng-container>
      <p-table [value]="list.items()" dataKey="receiptId" styleClass="text-sm" [rowHover]="true">
        <ng-template #header>
          <tr>
            <th>Mã phiếu</th>
            <th>Đơn đặt hàng</th>
            <th>Nhà cung cấp</th>
            <th>Người nhận</th>
            <th class="ob-num">Giá trị</th>
            <th class="ob-num">Hỏng/thiếu</th>
          </tr>
        </ng-template>
        <ng-template #body let-r>
          <tr
            obListRow
            (rowOpen)="store.open(r)"
            [class.p-highlight]="detail.selectedId() === r.receiptId"
            [attr.data-testid]="'receipt-row-' + r.receiptId"
          >
            <td>
              <span class="ob-cell-code">{{ r.receiptId }}</span>
              <span class="ob-cell-sub">{{ date(r.receivedAt, 'datetime') }}</span>
            </td>
            <td class="whitespace-nowrap">{{ r.purchaseOrderId }}</td>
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
            <td class="ob-num ob-cell-strong">{{ money(r.total) }}</td>
            <td class="ob-num" [class.ob-tone-danger]="r.rejectedQuantity > 0">
              {{ blankZero(r.rejectedQuantity) }}
            </td>
          </tr>
        </ng-template>
      </p-table>
    </ob-list-view>

    <p-drawer
      position="right"
      [visible]="detail.open()"
      (visibleChange)="$event ? null : detail.close()"
      [header]="'Phiếu nhập kho ' + (detail.selectedId() ?? '')"
      styleClass="w-full md:w-[40rem]"
    >
      @if (detail.selected(); as r) {
        <div class="ob-doc" data-testid="receipt-detail">
          <div class="ob-doc-hero">
            <ob-detail-header
              icon="pi-download"
              [title]="r.receiptId ?? ''"
              [subtitle]="'Theo đơn ' + r.purchaseOrderId + ' · ' + r.supplierName"
            >
              <ng-container badges>
                @if (r.rejectedQuantity > 0) {
                  <p-tag value="Có hàng hỏng/thiếu" severity="warn" />
                } @else {
                  <p-tag value="Nhận đạt đủ" severity="success" />
                }
              </ng-container>
            </ob-detail-header>
            <ul class="ob-doc-meta" aria-label="Tóm tắt phiếu nhập kho">
              <li><i class="pi pi-building" aria-hidden="true"></i>{{ r.storeName }}</li>
              <li><i class="pi pi-user" aria-hidden="true"></i>{{ r.employeeName }}</li>
              <li>
                <i class="pi pi-calendar" aria-hidden="true"></i
                >{{ date(r.receivedAt, 'datetime') }}
              </li>
              @if (r.supplierDocument) {
                <li><i class="pi pi-file" aria-hidden="true"></i>{{ r.supplierDocument }}</li>
              }
            </ul>
          </div>
          <div class="ob-doc-figures">
            <ob-money-box
              label="Giá trị (ghi nợ NCC)"
              [value]="money(r.total)"
              testId="receipt-total"
            />
            <ob-money-box label="Nhận đạt" [value]="number(accepted(r)) + ' cái'" tone="success" />
            <ob-money-box
              label="Hỏng/thiếu"
              [value]="number(r.rejectedQuantity) + ' cái'"
              [tone]="r.rejectedQuantity > 0 ? 'danger' : 'secondary'"
            />
          </div>
          <section class="ob-doc-panel">
            <div class="ob-doc-panel-head">
              <h4 class="ob-section-title">Dòng hàng</h4>
              <span class="ob-doc-count">{{ (r.lines ?? []).length }}</span>
            </div>
            <div class="ob-doc-scroll">
              <table class="ob-mini-table" data-testid="receipt-lines">
                <thead>
                  <tr>
                    <th scope="col">Sản phẩm</th>
                    <th scope="col" class="ob-num">Nhận đạt</th>
                    <th scope="col" class="ob-num">Hỏng/thiếu</th>
                    <th scope="col" class="ob-num">Giá nhập</th>
                    <th scope="col" class="ob-num">Thành tiền</th>
                    <th scope="col">Ghi chú</th>
                  </tr>
                </thead>
                <tbody>
                  @for (line of r.lines ?? []; track $index) {
                    <tr>
                      <td>
                        {{ line.productName }}<span class="ob-mini-sub">{{ line.productId }}</span>
                      </td>
                      <td class="ob-num">{{ number(line.acceptedQuantity) }}</td>
                      <td class="ob-num" [class.ob-tone-danger]="line.rejectedQuantity > 0">
                        {{ blankZero(line.rejectedQuantity) }}
                      </td>
                      <td class="ob-num">{{ money(line.unitCost) }}</td>
                      <td class="ob-num">{{ money(line.lineTotal) }}</td>
                      <td>{{ line.note }}</td>
                    </tr>
                  }
                </tbody>
                <tfoot>
                  <tr>
                    <td>Tổng</td>
                    <td class="ob-num">{{ number(accepted(r)) }}</td>
                    <td class="ob-num">{{ blankZero(r.rejectedQuantity) }}</td>
                    <td></td>
                    <td class="ob-num">{{ money(r.total) }}</td>
                    <td></td>
                  </tr>
                </tfoot>
              </table>
            </div>
          </section>
          <section class="ob-doc-panel">
            <div class="ob-doc-panel-head"><h4 class="ob-section-title">Thông tin</h4></div>
            <div class="ob-doc-panel-body">
              <dl class="ob-detail-grid">
                <div>
                  <dt>Đơn đặt hàng</dt>
                  <dd>{{ r.purchaseOrderId }}</dd>
                </div>
                <div>
                  <dt>Nhà cung cấp</dt>
                  <dd>{{ r.supplierId }} - {{ r.supplierName }}</dd>
                </div>
                <div>
                  <dt>Cửa hàng</dt>
                  <dd>{{ r.storeName }}</dd>
                </div>
                <div>
                  <dt>Người nhận</dt>
                  <dd>{{ r.employeeName }} lúc {{ date(r.receivedAt, 'datetime') }}</dd>
                </div>
                <div>
                  <dt>Số chứng từ NCC</dt>
                  <dd>{{ orDash(r.supplierDocument) }}</dd>
                </div>
                <div class="ob-wide">
                  <dt>Ghi chú</dt>
                  <dd>{{ orDash(r.note) }}</dd>
                </div>
              </dl>
            </div>
          </section>
        </div>
      } @else if (detail.loadError(); as error) {
        <ob-error-state
          [compact]="true"
          title="Không tải được phiếu nhập kho"
          [message]="error"
          (retry)="retry()"
        />
      } @else {
        <ob-loading-state text="Đang tải phiếu nhập kho..." />
      }
    </p-drawer>

    <ob-order-chooser
      [orders]="store.waiting()"
      (chosen)="store.chosen($event)"
      (cancelled)="store.closeChooser()"
    />
    <ob-receive-goods-dialog
      [order]="store.receive.order()"
      (received)="store.received($event)"
      (cancelled)="store.receive.close()"
    />
  `,
})
export class GoodsReceiptsPage {
  protected readonly store = inject(GoodsReceiptsStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly blankZero = blankZero;
  protected readonly orDash = orDash;
  protected readonly initials = initials;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected accepted(receipt: GoodsReceiptDto): number {
    return (receipt.lines ?? []).reduce((sum, l) => sum + l.acceptedQuantity, 0);
  }

  protected retry(): void {
    const id = this.detail.selectedId();
    if (id) {
      void this.detail.show(id);
    }
  }
}
