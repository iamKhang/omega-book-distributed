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
import { LoadingState } from '../../../shared/ui/states';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { blankZero, orDash } from '../../../shared/utils/stock-text';
import { OrderChooser } from '../components/order-chooser';
import { ReceiveGoodsDialog } from '../components/receive-goods-dialog';
import { GoodsReceiptsStore } from '../data/goods-receipts.store';

/**
 * Phiếu nhập kho (GoodsReceiptsView của máy quầy): xem các lần nhận hàng; "Nhận hàng theo đơn" cho
 * người có GOODS_RECEIPT_CREATE.
 */
@Component({
  selector: 'ob-goods-receipts-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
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
  template: `
    <ob-page-header
      title="Phiếu nhập kho"
      subtitle="Mỗi lần nhận hàng theo đơn là một phiếu: cộng kho, tính lại giá vốn, ghi nợ nhà cung cấp"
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
            <th>Ngày nhận</th>
            <th>Đơn đặt hàng</th>
            <th>Nhà cung cấp</th>
            <th>Cửa hàng</th>
            <th>Người nhận</th>
            <th class="text-right">Giá trị</th>
            <th class="text-right">Hỏng/thiếu</th>
          </tr>
        </ng-template>
        <ng-template #body let-r>
          <tr
            obListRow
            (rowOpen)="store.open(r)"
            [class.p-highlight]="detail.selectedId() === r.receiptId"
            [attr.data-testid]="'receipt-row-' + r.receiptId"
          >
            <td class="whitespace-nowrap">{{ r.receiptId }}</td>
            <td class="whitespace-nowrap">{{ date(r.receivedAt, 'datetime') }}</td>
            <td class="whitespace-nowrap">{{ r.purchaseOrderId }}</td>
            <td>{{ r.supplierName }}</td>
            <td>{{ r.storeName }}</td>
            <td>{{ r.employeeName }}</td>
            <td class="text-right whitespace-nowrap">{{ money(r.total) }}</td>
            <td class="text-right">{{ blankZero(r.rejectedQuantity) }}</td>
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
        <div class="flex flex-col gap-4" data-testid="receipt-detail">
          <div>
            <h3 class="text-lg font-semibold">{{ r.receiptId }}</h3>
            <p class="ob-muted text-sm">Theo đơn {{ r.purchaseOrderId }} · {{ r.supplierName }}</p>
          </div>
          <div class="grid gap-2 md:grid-cols-3">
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
          <section>
            <h4 class="ob-section-title">Thông tin</h4>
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
          </section>
          <section>
            <h4 class="ob-section-title">Dòng hàng ({{ (r.lines ?? []).length }})</h4>
            <table class="ob-mini-table" data-testid="receipt-lines">
              <thead>
                <tr>
                  <th scope="col">Mã sản phẩm</th>
                  <th scope="col">Tên sản phẩm</th>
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
                    <td class="whitespace-nowrap">{{ line.productId }}</td>
                    <td>{{ line.productName }}</td>
                    <td class="ob-num">{{ number(line.acceptedQuantity) }}</td>
                    <td class="ob-num">{{ blankZero(line.rejectedQuantity) }}</td>
                    <td class="ob-num">{{ money(line.unitCost) }}</td>
                    <td class="ob-num">{{ money(line.lineTotal) }}</td>
                    <td>{{ line.note }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </section>
        </div>
      } @else if (detail.loadError(); as error) {
        <p class="ob-danger text-sm" role="alert">Không tải được phiếu nhập kho: {{ error }}</p>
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

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected accepted(receipt: GoodsReceiptDto): number {
    return (receipt.lines ?? []).reduce((sum, l) => sum + l.acceptedQuantity, 0);
  }
}
