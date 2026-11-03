import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { CashSessionDto } from '../../../core/api/model';
import { kindLabel, signedAmount } from '../../../core/cash/petty-cash-rules';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { NoteDialog, NoteQuestion } from '../../../shared/ui/note-dialog';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { initials } from '../../../shared/utils/text';
import {
  atmIn,
  attention,
  closedWithVariance,
  countsText,
  differs,
  handling,
  handlingTone,
  moneyOrDash,
  openingText,
  pendingReview,
  statusLabel,
  varianceText,
  varianceTone,
} from '../data/cash-rules';
import {
  CLOSE_HINT,
  CashSessionsStore,
  EXPLAIN_HINT,
  REVIEW_HINT,
  SESSION_STATUSES,
} from '../data/cash-sessions.store';

interface Step {
  readonly title: string;
  readonly icon: string;
  readonly at: string | undefined;
  readonly by: string | undefined;
  readonly confirmedBy: string | undefined;
  readonly amount: number | null | undefined;
  /** Chữ số tiền thay cho `amount` (phiếu chi "−50.000 ₫"). */
  readonly amountText?: string;
  readonly voided?: boolean;
  readonly counts: string;
  readonly note: string | undefined;
}

/** Ca thu ngân (CashSessionsView của máy quầy). */
@Component({
  selector: 'ob-cash-sessions-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    DrawerModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    DetailHeader,
    DocFilters,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    NoteDialog,
    PageHeader,
  ],
  providers: [CashSessionsStore],
  templateUrl: './cash-sessions-page.html',
  styleUrl: './cash-ui.css',
})
export class CashSessionsPage {
  protected readonly store = inject(CashSessionsStore);
  private readonly cash = inject(CashRegisterStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly statuses = SESSION_STATUSES;
  protected readonly date = formatDate;
  protected readonly money = formatMoney;
  protected readonly initials = initials;
  protected readonly moneyOrDash = moneyOrDash;
  protected readonly statusLabel = statusLabel;
  protected readonly varianceText = varianceText;
  protected readonly varianceTone = varianceTone;
  protected readonly handling = handling;
  protected readonly handlingTone = handlingTone;
  protected readonly attention = attention;
  protected readonly closedWithVariance = closedWithVariance;
  protected readonly pendingReview = pendingReview;
  protected readonly differs = differs;
  protected readonly openingText = openingText;
  protected readonly atmIn = atmIn;
  protected readonly EXPLAIN_HINT = EXPLAIN_HINT;
  protected readonly REVIEW_HINT = REVIEW_HINT;
  protected readonly CLOSE_HINT = CLOSE_HINT;
  protected readonly question = signal<NoteQuestion | null>(null);
  private noteAction: ((note: string) => Promise<unknown>) | null = null;

  constructor() {
    void this.list.searchNow();
    // Hộp thoại kết ca (ở khung ứng dụng) vừa kết hoặc giải trình một ca: cập nhật màn hình.
    effect(() => {
      const closed = this.cash.closed();
      if (closed) {
        untracked(() => this.store.closedElsewhere(closed));
      }
    });
    // Ca đang xem: tải phiếu thu / chi của ca.
    effect(() => {
      const id = this.detail.selected()?.sessionId;
      untracked(() => void this.store.loadPetty(id ? this.detail.selected() : null));
    });
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected steps(s: CashSessionDto): Step[] {
    const steps: Step[] = [
      {
        title: 'Mở ca',
        icon: 'pi-lock-open',
        at: s.openedAt,
        by: s.openedByName,
        confirmedBy: '',
        amount: s.openingCounted,
        counts: countsText(s.openingCounts),
        note: s.openingNote,
      },
    ];
    const middle: Step[] = [];
    for (const slip of this.store.petty()) {
      if (slip.sessionId !== s.sessionId) {
        continue;
      }
      const voided = slip.status === 'VOIDED';
      middle.push({
        title: `${kindLabel(slip.kind)} ${slip.pettyCashId}${voided ? ' (đã huỷ)' : ''}`,
        icon: slip.kind === 'CASH_IN' ? 'pi-arrow-down-left' : 'pi-money-bill',
        at: slip.createdAt,
        by: slip.createdByName,
        confirmedBy: slip.approvedByName,
        amount: slip.amount,
        amountText: signedAmount(slip),
        voided,
        counts: '',
        note:
          `${slip.categoryLabel}: ${slip.reason}` + (voided ? ` · Huỷ: ${slip.voidReason}` : ''),
      });
    }
    for (const drop of s.drops ?? []) {
      middle.push({
        title: `Nộp tiền ${drop.dropId}`,
        icon: 'pi-arrow-up-right',
        at: drop.createdAt,
        by: drop.createdByName,
        confirmedBy: drop.approvedByName,
        amount: drop.amount,
        counts: countsText(drop.counts),
        note: drop.note,
      });
    }
    middle.sort((a, b) => (a.at ?? '').localeCompare(b.at ?? ''));
    steps.push(...middle);
    if (s.status === 'CLOSED') {
      steps.push({
        title: s.closedOnBehalf ? 'Kết ca (kết hộ)' : 'Kết ca',
        icon: 'pi-lock',
        at: s.closedAt,
        by: s.closedByName,
        confirmedBy: s.witnessName,
        amount: s.counted,
        counts: countsText(s.closingCounts),
        note: s.closingNote,
      });
    }
    return steps;
  }

  protected askExplain(s: CashSessionDto): void {
    this.noteAction = (note) => this.store.explain(s, note);
    this.question.set({
      header: 'Giải trình chênh lệch',
      summary: `Ca ${s.sessionId} · ${s.registerName}\nChênh lệch: ${varianceText(s.variance)}`,
      label: 'Lí do chênh lệch',
      acceptLabel: 'Lưu',
      required: 'Vui lòng nhập lí do chênh lệch',
      initial: s.explanation ?? '',
    });
  }

  protected askReview(s: CashSessionDto): void {
    this.noteAction = (note) => this.store.review(s, note);
    this.question.set({
      header: 'Xác nhận chênh lệch',
      summary:
        `Ca ${s.sessionId} - ${s.registerName} - ${s.openedByName}\n` +
        `Chênh lệch: ${varianceText(s.variance)}\nLí do của thu ngân: ${s.explanation ?? ''}`,
      label: 'Ý kiến xử lí',
      acceptLabel: 'Xác nhận',
      required: 'Vui lòng nhập ý kiến xử lí',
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
