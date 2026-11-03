import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';
import { TextareaModule } from 'primeng/textarea';

import { AuthService } from '../auth/auth.service';
import { formatMoney } from '../../shared/pipes/format';
import { Field } from '../../shared/ui/field';
import { DENOMINATIONS, countLines, notesTotal } from '../../shared/utils/cash-notes';
import { CashCountEditor } from './cash-count-editor';
import {
  CashRegisterStore,
  closeSummary,
  describeSession,
  hasVariance,
  varianceText,
} from './cash-register.store';
import { ConfirmationErrors, checkConfirmation } from './confirmation';
import { PettyCashDialog } from './petty-cash-dialog';

const empty = () => DENOMINATIONS.map(() => 0);

/**
 * Hộp thoại ca thu ngân (CashDialogs của máy quầy): mở ca, chọn việc, nộp tiền giữa ca, kết ca đếm
 * mù có đồng kiểm, kết quả, giải trình chênh lệch, in phiếu; lập phiếu thu / chi (PettyCashDialog). Nạp lười cùng thanh ca. Bố cục theo
 * hệ thiết kế: hộp nhắc đầu hộp thoại, bảng đếm tờ tiền chung với Bán hàng, `ob-field` cho ô nhập.
 */
@Component({
  selector: 'ob-cash-dialogs',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    DialogModule,
    InputTextModule,
    MessageModule,
    TextareaModule,
    CashCountEditor,
    Field,
    PettyCashDialog,
  ],
  templateUrl: './cash-dialogs.html',
  styles: `
    .ob-cash-intro {
      display: flex;
      flex-direction: column;
      gap: 0.2rem;
      min-width: 0;
      font-size: var(--ob-text-sm);
    }
    .ob-cash-handover {
      align-self: flex-end;
      padding: 0.35rem 0.75rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-surface-muted);
      font-size: var(--ob-text-sm);
      font-variant-numeric: tabular-nums;
      font-weight: 600;
    }
    .ob-cash-result {
      display: flex;
      align-items: flex-start;
      gap: 1rem;
      padding: 1rem 1.125rem;
      border: 1px solid color-mix(in srgb, var(--ob-success) 30%, var(--ob-surface));
      border-radius: var(--ob-radius-lg);
      background: var(--ob-success-soft);
    }
    .ob-cash-result-variance {
      border-color: color-mix(in srgb, var(--ob-danger) 30%, var(--ob-surface));
      background: var(--ob-danger-soft);
    }
    .ob-cash-lines {
      display: flex;
      flex-direction: column;
      gap: 0.3rem;
      margin: 0;
      padding: 0.25rem 0 0;
      list-style: none;
      font-variant-numeric: tabular-nums;
      font-weight: 550;
    }
  `,
})
export class CashDialogs {
  protected readonly cash = inject(CashRegisterStore);
  private readonly auth = inject(AuthService);
  protected readonly money = formatMoney;
  protected readonly describeSession = describeSession;
  protected readonly varianceText = varianceText;

  protected readonly counts = signal<number[]>(empty());
  protected readonly note = signal('');
  protected readonly approverId = signal('');
  protected readonly approverPassword = signal('');
  protected readonly approverErrors = signal<ConfirmationErrors>({});
  protected readonly kept = signal('');
  protected readonly keptError = signal<string | null>(null);
  protected readonly formError = signal<string | null>(null);
  protected readonly confirming = signal(false);
  protected readonly saving = signal(false);
  protected readonly explanation = signal('');
  protected readonly explanationError = signal<string | null>(null);

  protected readonly dialog = this.cash.dialog;
  protected readonly total = computed(() => notesTotal(this.counts()));
  protected readonly keptValue = computed(() => parseMoney(this.kept()));
  protected readonly handOver = computed(() => {
    const kept = this.keptValue();
    return kept === null ? null : this.total() - kept;
  });
  protected readonly onBehalf = computed(() => !this.cash.closingMine());
  protected readonly closed = this.cash.closed;
  protected readonly closedLines = computed(() => {
    const closed = this.closed();
    return closed ? closeSummary(closed) : [];
  });
  protected readonly closedVariance = computed(() => hasVariance(this.closed()));

  constructor() {
    // Mỗi lần mở hộp thoại: xoá số đếm cũ; kết ca điền sẵn tiền để lại mặc định.
    effect(() => {
      const dialog = this.dialog();
      if (dialog === 'open' || dialog === 'drop' || dialog === 'close') {
        this.counts.set(empty());
        this.note.set('');
        this.approverId.set('');
        this.approverPassword.set('');
        this.approverErrors.set({});
        this.formError.set(null);
        this.keptError.set(null);
        this.confirming.set(false);
        this.saving.set(false);
      }
      if (dialog === 'explain') {
        this.explanation.set(this.closed()?.explanation ?? '');
        this.explanationError.set(null);
      }
    });
    effect(() => {
      const value = this.cash.defaultFloat();
      if (this.dialog() === 'close') {
        this.kept.set(value === null ? '' : String(value));
      }
    });
    // Ca đang mở thì tải chi tiết (người mở, giờ mở) cho thanh ca.
    effect(() => {
      if (this.cash.openSessionId()) {
        void this.cash.loadSession();
      }
    });
  }

  protected visible(name: string): boolean {
    return this.dialog() === name;
  }

  protected hide(name: string): void {
    if (this.dialog() === name) {
      if (name === 'result') {
        this.cash.finishClose();
      } else {
        this.cash.closeDialog();
      }
    }
  }

  protected focus(editor: CashCountEditor | undefined): void {
    setTimeout(() => editor?.focusFirst(), 0);
  }

  protected async submitOpen(): Promise<void> {
    if (this.saving()) {
      return;
    }
    this.saving.set(true);
    await this.cash.open(countLines(this.counts()), this.note().trim() || null);
    this.saving.set(false);
  }

  private approver() {
    const check = checkConfirmation(
      this.approverId(),
      this.approverPassword(),
      this.auth.employee()?.employeeId,
    );
    this.approverErrors.set(check.ok ? {} : check.errors);
    return check.ok ? check.value : null;
  }

  protected async submitDrop(): Promise<void> {
    if (this.saving()) {
      return;
    }
    const lines = countLines(this.counts());
    if (lines.length === 0) {
      this.formError.set('Vui lòng nhập số tiền nộp');
      return;
    }
    this.formError.set(null);
    const approver = this.approver();
    if (!approver) {
      return;
    }
    this.saving.set(true);
    await this.cash.drop(lines, this.note().trim() || null, approver);
    this.saving.set(false);
  }

  /** Bước 1 của kết ca: kiểm tra rồi hỏi lại "Kết ca với số tiền đếm được ...?". */
  protected checkClose(): void {
    const kept = this.keptValue();
    if (kept === null || kept < 0) {
      this.keptError.set('Tiền để lại không hợp lệ');
      return;
    }
    if (kept > this.total() + 1e-6) {
      this.keptError.set(
        `Tiền để lại không được lớn hơn số tiền đếm được (${formatMoney(this.total())})`,
      );
      return;
    }
    this.keptError.set(null);
    if (!this.approver()) {
      return;
    }
    this.confirming.set(true);
  }

  protected async submitClose(): Promise<void> {
    const approver = this.approver();
    const kept = this.keptValue();
    if (!approver || kept === null || this.saving()) {
      return;
    }
    this.saving.set(true);
    await this.cash.close({
      counts: countLines(this.counts()),
      keptFloat: kept,
      note: this.note().trim() || undefined,
      witness: approver,
    });
    this.saving.set(false);
    this.confirming.set(false);
  }

  protected async submitExplain(): Promise<void> {
    const text = this.explanation().trim();
    if (text === '') {
      this.explanationError.set('Vui lòng nhập nội dung');
      return;
    }
    this.saving.set(true);
    await this.cash.explain(text);
    this.saving.set(false);
  }

  protected print(): void {
    const id = this.closed()?.sessionId;
    if (id) {
      void this.cash.print(id);
    }
  }
}

/** "1.500.000", "1500000", "1,500,000đ" → 1500000; `null` khi không đọc được. */
export function parseMoney(text: string): number | null {
  const digits = text.replace(/[\s.,₫đ]/gi, '');
  if (digits === '' || !/^\d+$/.test(digits)) {
    return null;
  }
  return Number(digits);
}
