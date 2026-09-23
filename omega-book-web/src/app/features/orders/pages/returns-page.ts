import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { PaymentMethod, ReturnOrderDto } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DateRangeFilter } from '../../../shared/ui/date-range-filter';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { DateRange } from '../../../shared/utils/date-range';
import { ApproveDialog } from '../components/approve-dialog';
import { Breakdown, MoneyBox } from '../../../shared/ui/money-box';
import { ReturnFilters } from '../data/order-queries';
import {
  REFUND_STATUSES,
  RETURN_STATUSES,
  RETURN_TYPES,
  bankText,
  customerText,
  decidedText,
  orderHeadline,
  points,
  refundDetail,
  refundStatusLabel,
  refundTone,
  statusLabel,
  statusTone,
  typeLabel,
  typeTone,
} from '../data/order-text';
import { ReturnsStore, approvable, pending } from '../data/returns.store';

/**
 * Quản lí đơn đổi trả (ReturnsView của máy quầy, thay ReturnOrderManagemant_GUI): xác nhận đơn để
 * nhập lại kho, xuất hàng đổi và mở khoản hoàn tiền; từ chối; in phiếu. Xác nhận, từ chối cần
 * RETURN_APPROVE; người chỉ có RETURN_VIEW (kế toán) chỉ xem.
 */
@Component({
  selector: 'ob-returns-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    DateRangeFilter,
    ListRow,
    ListView,
    LoadingState,
    PageHeader,
    ApproveDialog,
    Breakdown,
    MoneyBox,
  ],
  providers: [ReturnsStore, ConfirmationService],
  templateUrl: './returns-page.html',
})
export class ReturnsPage {
  protected readonly store = inject(ReturnsStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly list = this.store.list;

  protected readonly types = [{ label: 'Loại: Tất cả', value: null }, ...RETURN_TYPES];
  protected readonly statuses = [{ label: 'Trạng thái: Tất cả', value: null }, ...RETURN_STATUSES];
  protected readonly refunds = [
    { label: 'Hoàn tiền: Tất cả', value: null },
    ...REFUND_STATUSES.filter((s) => s.value !== 'NONE'),
  ];

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly typeLabel = typeLabel;
  protected readonly typeTone = typeTone;
  protected readonly statusLabel = statusLabel;
  protected readonly statusTone = statusTone;
  protected readonly refundStatusLabel = refundStatusLabel;
  protected readonly refundTone = refundTone;
  protected readonly customerText = customerText;
  protected readonly decidedText = decidedText;
  protected readonly refundDetail = refundDetail;
  protected readonly bankText = bankText;
  protected readonly points = points;
  protected readonly headline = orderHeadline;
  protected readonly pending = pending;
  protected readonly approvable = approvable;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilter(patch: Partial<ReturnFilters>): void {
    void this.list.setFilters(patch);
  }

  protected setDates(range: DateRange): void {
    void this.list.setFilters({ from: range.from, to: range.to });
  }

  protected totals(order: ReturnOrderDto): [string, string][] {
    const rows: [string, string][] = [['Tiền hàng trả', formatMoney(order.returnValue)]];
    if (order.type === 'EXCHANGE') {
      rows.push(['Tiền hàng đổi', formatMoney(order.exchangeValue)]);
    }
    return rows;
  }

  protected approve(method: PaymentMethod | null): void {
    void this.store.approve(method);
  }

  protected async reject(order: ReturnOrderDto): Promise<void> {
    if (!pending(order)) {
      return;
    }
    const yes = await ask(this.confirmation, {
      header: 'Từ chối đơn đổi trả',
      message: `Từ chối đơn ${order.returnOrderId}? Kho, điểm và tiền không thay đổi. Số lượng của đơn được trả lại cho hoá đơn.`,
      acceptLabel: 'Từ chối đơn',
      danger: true,
    });
    if (yes) {
      await this.store.reject(order);
    }
  }
}
