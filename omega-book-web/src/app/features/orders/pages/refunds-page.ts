import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { DrawerModule } from 'primeng/drawer';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { RefundDto, RefundStatus } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { PageHeader } from '../../../shared/ui/page-header';
import { StatCard } from '../../../shared/ui/stat-card';
import { MoneyBox } from '../../../shared/ui/money-box';
import {
  REFUND_STATUSES,
  bankText,
  canComplete,
  canRetryGateway,
  channel,
  dueText,
  gatewayNote,
  referenceProblem,
  refundStatusLabel,
  refundTone,
} from '../data/order-text';
import { RefundsStore } from '../data/refunds.store';

/** Hoàn tiền (RefundsView của máy quầy): chuyển khoản cho khách rồi ghi mã giao dịch. */
@Component({
  selector: 'ob-refunds-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DialogModule,
    DrawerModule,
    InputTextModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    ListRow,
    ListView,
    DetailHeader,
    PageHeader,
    StatCard,
    MoneyBox,
  ],
  providers: [RefundsStore],
  templateUrl: './refunds-page.html',
  styleUrl: '../documents.css',
})
export class RefundsPage {
  protected readonly store = inject(RefundsStore);
  protected readonly list = this.store.list;
  protected readonly statuses = REFUND_STATUSES.filter((s) => s.value !== 'NONE');

  protected readonly reference = signal('');
  protected readonly referenceError = signal<string | null>(null);
  private readonly referenceInput = viewChild<ElementRef<HTMLInputElement>>('referenceInput');

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly channel = channel;
  protected readonly dueText = dueText;
  protected readonly bankText = bankText;
  protected readonly gatewayNote = gatewayNote;
  protected readonly refundStatusLabel = refundStatusLabel;
  protected readonly refundTone = refundTone;
  protected readonly canComplete = canComplete;
  protected readonly canRetryGateway = canRetryGateway;

  constructor() {
    void this.list.searchNow();
  }

  protected setStatus(status: RefundStatus): void {
    this.store.setStatus(status);
  }

  protected showComplete(refund: RefundDto): void {
    this.reference.set('');
    this.referenceError.set(null);
    this.store.showComplete(refund);
  }

  protected focusReference(): void {
    this.referenceInput()?.nativeElement.focus();
  }

  protected typeReference(value: string): void {
    this.reference.set(value);
    this.referenceError.set(null);
  }

  protected async complete(): Promise<void> {
    const problem = referenceProblem(this.reference());
    if (problem) {
      this.referenceError.set(problem);
      this.focusReference();
      return;
    }
    await this.store.complete(this.reference());
  }

  protected gatewayClass(refund: RefundDto): string {
    const tone = gatewayNote(refund)?.tone;
    return tone === 'success'
      ? 'ob-callout ob-callout-success'
      : tone === 'danger' || tone === 'warn'
        ? 'ob-callout ob-callout-warn'
        : 'ob-callout';
  }
}
