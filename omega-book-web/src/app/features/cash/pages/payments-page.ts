import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { PaymentTransactionDto } from '../../../core/api/model';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { NoteDialog, NoteQuestion } from '../../../shared/ui/note-dialog';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import {
  ATTEMPT_STATUSES,
  PROVIDERS,
  advice,
  attemptStatusLabel,
  attemptStatusTone,
  canRefund,
  eventKindLabel,
  eventOutcomeLabel,
  issueText,
  needsAttention,
  providerLabel,
  refundStatusLabel,
  refundable,
} from '../data/cash-rules';
import { PaymentFilters, PaymentsStore } from '../data/payments.store';

/** Đối soát thanh toán PayOS, MoMo (PaymentTransactionsView của máy quầy). */
@Component({
  selector: 'ob-payments-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    Badge,
    DetailHeader,
    DocFilters,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    NoteDialog,
    PageHeader,
  ],
  providers: [PaymentsStore],
  templateUrl: './payments-page.html',
  styleUrl: './cash-ui.css',
})
export class PaymentsPage {
  protected readonly store = inject(PaymentsStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly statuses = ATTEMPT_STATUSES.map((s) => ({ label: s.label, value: s.value }));
  protected readonly providerOptions = [
    { label: 'Cổng: Tất cả', value: null },
    ...PROVIDERS.map((p) => ({ label: p.label, value: p.value })),
  ];
  protected readonly issueOptions = [
    { label: 'Tất cả giao dịch', value: false },
    { label: 'Cần xử lí', value: true },
  ];
  protected readonly date = formatDate;
  protected readonly money = formatMoney;
  protected readonly providerLabel = providerLabel;
  protected readonly statusLabel = attemptStatusLabel;
  protected readonly statusTone = attemptStatusTone;
  protected readonly issueText = issueText;
  protected readonly needsAttention = needsAttention;
  protected readonly canRefund = canRefund;
  protected readonly advice = advice;
  protected readonly refundStatusLabel = refundStatusLabel;
  protected readonly eventKindLabel = eventKindLabel;
  protected readonly eventOutcomeLabel = eventOutcomeLabel;
  protected readonly question = signal<NoteQuestion | null>(null);
  private noteAction: ((note: string) => Promise<unknown>) | null = null;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<PaymentFilters>): void {
    void this.list.setFilters(patch);
  }

  protected paidDiffers(t: PaymentTransactionDto): boolean {
    return (
      t.paidAmount !== null && t.paidAmount !== undefined && Math.abs(t.paidAmount - t.amount) > 0.5
    );
  }

  private summary(t: PaymentTransactionDto): string {
    return (
      `${t.attemptId} · ${providerLabel(t.provider)} · ${formatMoney(t.amount)}` +
      (t.issue ? `\n${issueText(t)}` : '')
    );
  }

  protected askRefund(t: PaymentTransactionDto): void {
    const id = t.attemptId!;
    this.noteAction = (note) => this.store.refund(id, note);
    this.question.set({
      header: `Hoàn ${formatMoney(refundable(t))} qua MoMo`,
      summary: this.summary(t),
      label: 'Lí do hoàn tiền',
      placeholder: 'Ví dụ: khách trả sau khi mã đã huỷ',
      acceptLabel: 'Hoàn qua MoMo',
      required: 'Vui lòng nhập lí do hoàn tiền',
      maxLength: 200,
    });
  }

  protected askResolve(t: PaymentTransactionDto): void {
    const id = t.attemptId!;
    this.noteAction = (note) => this.store.resolve(id, note);
    this.question.set({
      header: 'Đánh dấu đã xử lí',
      summary: this.summary(t),
      label: 'Cách đã xử lí',
      placeholder: 'Ví dụ: đã chuyển khoản trả khách 30.000 ₫, mã FT123',
      acceptLabel: 'Đánh dấu đã xử lí',
      required: 'Vui lòng nhập cách đã xử lí',
    });
  }

  protected closeNote(): void {
    this.question.set(null);
    this.noteAction = null;
  }

  protected async noteGiven(note: string): Promise<void> {
    const action = this.noteAction;
    if (action && (await action(note))) {
      this.closeNote();
    }
  }
}
