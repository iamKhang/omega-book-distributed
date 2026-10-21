import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { PurchaseOrderDto } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { ProgressCell } from '../../../shared/ui/progress-cell';
import { ReasonDialog, ReasonQuestion } from '../../../shared/ui/reason-dialog';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { StatusTimeline } from '../../../shared/ui/status-timeline';
import { ask } from '../../../shared/utils/ask';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import {
  PURCHASE_ORDER_STATUSES,
  blankZero,
  orDash,
  orderStatusLabel,
  orderTone,
  purchaseOrderSteps,
} from '../../../shared/utils/stock-text';
import { PurchaseOrderEditor } from '../components/purchase-order-editor';
import { ReceiveGoodsDialog } from '../components/receive-goods-dialog';
import {
  NOT_MINE,
  NOT_MINE_RECEIVE,
  PurchaseOrdersStore,
  RECEIVED_NO_CANCEL,
  is,
  remaining,
} from '../data/purchase-orders.store';

interface ReasonAction {
  readonly kind: 'cancel' | 'close';
  readonly order: PurchaseOrderDto;
}

/**
 * Đơn đặt hàng (PurchaseOrdersView của máy quầy): lập nháp, đặt hàng, nhận nhiều đợt; đóng hoặc huỷ
 * theo trạng thái. Nút theo quyền (PURCHASE_ORDER_MANAGE, GOODS_RECEIPT_CREATE) và chỉ dùng được
 * trên đơn của cửa hàng mình; máy chủ kiểm tra lại.
 */
@Component({
  selector: 'ob-purchase-orders-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    DocFilters,
    ListRow,
    ListView,
    DetailHeader,
    ErrorState,
    LoadingState,
    MoneyBox,
    PageHeader,
    ProgressCell,
    ReasonDialog,
    StatusTimeline,
    PurchaseOrderEditor,
    ReceiveGoodsDialog,
  ],
  providers: [PurchaseOrdersStore, ConfirmationService],
  templateUrl: './purchase-orders-page.html',
  styleUrl: '../documents.css',
})
export class PurchaseOrdersPage {
  protected readonly store = inject(PurchaseOrdersStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;

  protected readonly statuses = PURCHASE_ORDER_STATUSES;
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly blankZero = blankZero;
  protected readonly orDash = orDash;
  protected readonly statusLabel = orderStatusLabel;
  protected readonly statusTone = orderTone;
  protected readonly steps = purchaseOrderSteps;
  protected readonly is = is;
  protected readonly remaining = remaining;
  protected readonly NOT_MINE = NOT_MINE;
  protected readonly NOT_MINE_RECEIVE = NOT_MINE_RECEIVE;
  protected readonly RECEIVED_NO_CANCEL = RECEIVED_NO_CANCEL;

  protected readonly reasonAction = signal<ReasonAction | null>(null);
  protected readonly reasonQuestion = signal<ReasonQuestion | null>(null);

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected sum<T>(rows: readonly T[] | undefined, key: keyof T): number {
    return (rows ?? []).reduce((total, row) => total + (Number(row[key]) || 0), 0);
  }

  /** "60% giá trị đơn" dưới cột Đã nhận. */
  protected percent(part: number, whole: number): string {
    return whole > 0 ? `${formatNumber(Math.round((part / whole) * 100))}% giá trị đơn` : '';
  }

  protected retry(): void {
    const id = this.detail.selectedId();
    if (id) {
      void this.detail.show(id);
    }
  }

  protected receivedCount(order: PurchaseOrderDto): string {
    const lines = order.lines ?? [];
    const received = lines.reduce((sum, l) => sum + l.receivedQuantity, 0);
    const ordered = lines.reduce((sum, l) => sum + l.quantity, 0);
    return `${formatNumber(received)}/${formatNumber(ordered)}`;
  }

  protected async place(order: PurchaseOrderDto): Promise<void> {
    const yes = await ask(this.confirmation, {
      header: 'Đặt hàng',
      message: this.store.placeQuestion(order),
      acceptLabel: 'Đặt hàng',
    });
    if (yes) {
      await this.store.place(order);
    }
  }

  protected askCancel(order: PurchaseOrderDto): void {
    this.reasonAction.set({ kind: 'cancel', order });
    this.reasonQuestion.set({
      header: `Huỷ đơn ${order.purchaseOrderId}`,
      message: 'Lí do huỷ đơn:',
    });
  }

  protected askClose(order: PurchaseOrderDto): void {
    this.reasonAction.set({ kind: 'close', order });
    this.reasonQuestion.set({
      header: `Đóng đơn ${order.purchaseOrderId}`,
      message: this.store.closeMessage(order),
    });
  }

  protected closeReason(): void {
    this.reasonAction.set(null);
    this.reasonQuestion.set(null);
  }

  protected async reasonGiven(reason: string): Promise<void> {
    const action = this.reasonAction();
    if (!action) {
      return;
    }
    if (action.kind === 'cancel') {
      await this.store.cancel(action.order, reason);
    } else {
      await this.store.close(action.order, reason);
    }
    this.closeReason();
  }
}
