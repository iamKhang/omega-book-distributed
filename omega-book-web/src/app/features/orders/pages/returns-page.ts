import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { PaymentMethod, ReturnLineDto, ReturnOrderDto } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DateRangeFilter } from '../../../shared/ui/date-range-filter';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { StatusTimeline } from '../../../shared/ui/status-timeline';
import { ask } from '../../../shared/utils/ask';
import { DateRange } from '../../../shared/utils/date-range';
import { initials } from '../../../shared/utils/text';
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
  returnSteps,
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
    DetailHeader,
    ErrorState,
    LoadingState,
    PageHeader,
    StatusTimeline,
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
  protected readonly steps = returnSteps;
  protected readonly initials = initials;

  constructor() {
    // ?q=DT...: mở từ nơi khác (Lịch sử mua hàng của khách): tìm đúng đơn đó và mở chi tiết
    const wanted = inject(ActivatedRoute).snapshot.queryParamMap.get('q')?.trim();
    if (wanted) {
      void this.list.searchFor(wanted).then(() => {
        const found = this.list.items();
        if (found.length === 1 && found[0].returnOrderId === wanted) {
          void this.store.open(found[0]);
        }
      });
    } else {
      void this.list.searchNow();
    }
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

  protected damaged(line: ReturnLineDto): number {
    return Math.max(0, line.quantity - line.restockQuantity);
  }

  protected totalDamaged(order: ReturnOrderDto): number {
    return (order.lines ?? []).reduce((total, line) => total + this.damaged(line), 0);
  }

  protected sum<T>(rows: readonly T[] | undefined, key: keyof T): number {
    return (rows ?? []).reduce((total, row) => total + (Number(row[key]) || 0), 0);
  }

  /** Tải lại đơn đang mở sau lỗi. */
  protected retry(): void {
    const id = this.store.selectedId();
    const summary = this.list.items().find((row) => row.returnOrderId === id);
    if (summary) {
      void this.store.open(summary);
    }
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
