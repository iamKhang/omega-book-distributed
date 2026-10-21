import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { TransferDto, TransferLineDto } from '../../../core/api/model';
import { formatDate, formatNumber } from '../../../shared/pipes/format';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { ReasonDialog, ReasonQuestion } from '../../../shared/ui/reason-dialog';
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { StatusTimeline } from '../../../shared/ui/status-timeline';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import {
  TRANSFER_STATUSES,
  blankZero,
  orDash,
  signed,
  signedClass,
  transferStatusLabel,
  transferSteps,
  transferTone,
} from '../../../shared/utils/stock-text';
import { TransferCreateDialog } from '../components/transfer-create-dialog';
import { TransferReceiveDialog } from '../components/transfer-receive-dialog';
import { NOT_RECEIVER, NOT_SENDER, TransfersStore, inTransit } from '../data/transfers.store';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { initials } from '../../../shared/utils/text';

/** Chuyển kho (TransfersView của máy quầy). */
@Component({
  selector: 'ob-transfers-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DetailHeader,
    ErrorState,
    ButtonModule,
    DrawerModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    DocFilters,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
    ReasonDialog,
    StatusTimeline,
    TransferCreateDialog,
    TransferReceiveDialog,
  ],
  providers: [TransfersStore],
  templateUrl: './transfers-page.html',
  styleUrls: ['../documents.css', './transfers-page.css'],
})
export class TransfersPage {
  protected readonly store = inject(TransfersStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly statuses = TRANSFER_STATUSES;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly blankZero = blankZero;
  protected readonly orDash = orDash;
  protected readonly initials = initials;
  protected readonly signed = signed;
  protected readonly signedClass = signedClass;
  protected readonly statusLabel = transferStatusLabel;
  protected readonly statusTone = transferTone;
  protected readonly steps = transferSteps;
  protected readonly inTransit = inTransit;
  protected readonly NOT_RECEIVER = NOT_RECEIVER;
  protected readonly NOT_SENDER = NOT_SENDER;
  protected readonly cancelling = signal<TransferDto | null>(null);
  protected readonly question = signal<ReasonQuestion | null>(null);

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  /** Lệch giữa thực nhận và chuyển (chỉ khi đã nhận). */
  protected diff(line: TransferLineDto): number | null {
    return line.receivedQuantity === undefined || line.receivedQuantity === null
      ? null
      : line.receivedQuantity - line.quantity;
  }

  protected askCancel(transfer: TransferDto): void {
    this.cancelling.set(transfer);
    this.question.set({
      header: `Huỷ phiếu ${transfer.transferId}`,
      message: 'Hàng sẽ được nhập lại kho cửa hàng chuyển. Lí do huỷ:',
    });
  }

  protected closeReason(): void {
    this.cancelling.set(null);
    this.question.set(null);
  }

  protected async reasonGiven(reason: string): Promise<void> {
    const transfer = this.cancelling();
    if (transfer) {
      await this.store.cancel(transfer, reason);
    }
    this.closeReason();
  }

  /** Tổng thực nhận của các dòng (phiếu đã nhận). */
  protected received(transfer: TransferDto): number {
    return (transfer.lines ?? []).reduce((sum, line) => sum + (line.receivedQuantity ?? 0), 0);
  }

  protected retry(): void {
    const id = this.detail.selectedId();
    if (id) {
      void this.detail.show(id);
    }
  }
}
