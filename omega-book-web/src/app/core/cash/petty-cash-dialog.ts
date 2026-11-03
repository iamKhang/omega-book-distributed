import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { SelectButtonModule } from 'primeng/selectbutton';

import type { PettyCashCategory, PettyCashKind } from '../api/model';
import { AuthService } from '../auth/auth.service';
import { formatMoney } from '../../shared/pipes/format';
import { Field } from '../../shared/ui/field';
import { CashRegisterStore, describeSession } from './cash-register.store';
import { ConfirmationErrors, checkConfirmation } from './confirmation';
import {
  PETTY_KINDS,
  PettyErrors,
  categoriesOf,
  checkPettyForm,
  kindLabel,
  needsApprover,
  overLimit,
  parseAmount,
} from './petty-cash-rules';

/**
 * Hộp thoại lập phiếu thu / phiếu chi tại quầy (chỉ ở web, docs/quy-tien-mat.md): loại phiếu, khoản
 * mục, số tiền, lí do, người nhận / nộp, chứng từ kèm theo. Phiếu chi vượt hạn mức mà người lập
 * không có quyền duyệt thì quản lí nhập mã, mật khẩu ngay tại đây. Lập xong hỏi in phiếu.
 */
@Component({
  selector: 'ob-petty-cash-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DialogModule,
    InputTextModule,
    SelectModule,
    SelectButtonModule,
    Field,
  ],
  template: `
    <p-dialog
      [header]="
        created() ? 'Đã lập ' + kindName(created()?.kind).toLowerCase() : 'Lập phiếu thu / chi'
      "
      [visible]="cash.dialog() === 'petty'"
      (visibleChange)="!$event && cash.closeDialog()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(36rem, 95vw)' }"
      data-testid="petty-dialog"
    >
      @if (created(); as slip) {
        <div class="ob-form">
          <div class="ob-callout ob-callout-success" data-testid="petty-created">
            <i class="pi pi-check-circle" aria-hidden="true"></i>
            <div class="ob-petty-intro">
              <p class="font-semibold">
                {{ kindName(slip.kind) }} {{ slip.pettyCashId }}: {{ money(slip.amount) }}
              </p>
              <p>{{ slip.categoryLabel }} · {{ slip.reason }}</p>
              @if (slip.approvedByName) {
                <p class="ob-muted">Duyệt chi vượt hạn mức: {{ slip.approvedByName }}</p>
              }
            </div>
          </div>
          <p class="ob-note">In phiếu để người nhận / nộp tiền và quản lí kí?</p>
          <div class="ob-form-actions">
            <p-button
              label="Đóng"
              severity="secondary"
              [text]="true"
              (onClick)="cash.closeDialog()"
            />
            <p-button
              label="Lập phiếu khác"
              severity="secondary"
              [outlined]="true"
              icon="pi pi-plus"
              (onClick)="again()"
            />
            <p-button
              label="In phiếu"
              icon="pi pi-print"
              data-testid="petty-print"
              (onClick)="cash.printPetty(slip.pettyCashId!)"
            />
          </div>
        </div>
      } @else {
        <form class="ob-form" (submit)="$event.preventDefault(); submit()">
          <div class="ob-callout">
            <i class="pi pi-money-bill" aria-hidden="true"></i>
            <div class="ob-petty-intro">
              @if (cash.session(); as session) {
                <p class="font-semibold">{{ describeSession(session) }}</p>
              }
              <p class="ob-muted">
                Tiền chi ra, thu vào két ngoài bán hàng. Phiếu chi trên
                {{ money(policy()?.approvalLimit ?? 0) }} cần quản lí duyệt.
              </p>
            </div>
          </div>
          <p-selectbutton
            [options]="kinds"
            optionLabel="label"
            optionValue="value"
            [allowEmpty]="false"
            ariaLabel="Loại phiếu"
            data-testid="petty-kind"
            [ngModel]="kind()"
            (ngModelChange)="setKind($event)"
          />
          <div class="ob-form-grid">
            <ob-field
              label="Khoản mục"
              inputId="petty-category"
              [error]="errors().category"
              required
            >
              <p-select
                appendTo="body"
                inputId="petty-category"
                [options]="categories()"
                optionLabel="label"
                optionValue="value"
                placeholder="Chọn khoản mục"
                styleClass="w-full"
                [ngModel]="category()"
                (ngModelChange)="category.set($event)"
              />
            </ob-field>
            <ob-field label="Số tiền" inputId="petty-amount" [error]="errors().amount" required>
              <input
                pInputText
                id="petty-amount"
                class="ob-tabular"
                inputmode="numeric"
                autocomplete="off"
                aria-describedby="petty-amount-error"
                [value]="amount()"
                (input)="amount.set($any($event.target).value)"
                (blur)="formatAmount()"
              />
            </ob-field>
            <ob-field
              [label]="kind() === 'CASH_OUT' ? 'Lí do chi' : 'Lí do thu'"
              inputId="petty-reason"
              [wide]="true"
              [error]="errors().reason"
              required
            >
              <input
                pInputText
                id="petty-reason"
                maxlength="500"
                aria-describedby="petty-reason-error"
                [value]="reason()"
                (input)="reason.set($any($event.target).value)"
              />
            </ob-field>
            <ob-field
              [label]="kind() === 'CASH_OUT' ? 'Người nhận tiền' : 'Người nộp tiền'"
              inputId="petty-counterparty"
              [reserveError]="false"
            >
              <input
                pInputText
                id="petty-counterparty"
                maxlength="150"
                [value]="counterparty()"
                (input)="counterparty.set($any($event.target).value)"
              />
            </ob-field>
            <ob-field
              label="Chứng từ kèm theo"
              inputId="petty-reference"
              help="Số hoá đơn, biên nhận (nếu có)"
              [reserveError]="false"
            >
              <input
                pInputText
                id="petty-reference"
                maxlength="100"
                [value]="reference()"
                (input)="reference.set($any($event.target).value)"
              />
            </ob-field>
          </div>
          @if (overLimit()) {
            @if (needsApprover()) {
              <div class="ob-callout ob-callout-warn" data-testid="petty-approval">
                <i class="pi pi-shield" aria-hidden="true"></i>
                <p class="text-sm">
                  Phiếu chi vượt hạn mức {{ money(policy()?.approvalLimit ?? 0) }}: quản lí nhập mã
                  nhân viên và mật khẩu để duyệt.
                </p>
              </div>
              <div class="ob-form-grid">
                <ob-field
                  label="Mã quản lí duyệt"
                  inputId="petty-approver-id"
                  [error]="approverErrors().employeeId"
                >
                  <input
                    pInputText
                    id="petty-approver-id"
                    autocomplete="off"
                    [value]="approverId()"
                    (input)="approverId.set($any($event.target).value)"
                  />
                </ob-field>
                <ob-field
                  label="Mật khẩu"
                  inputId="petty-approver-password"
                  [error]="approverErrors().password"
                >
                  <input
                    pInputText
                    type="password"
                    id="petty-approver-password"
                    autocomplete="off"
                    [value]="approverPassword()"
                    (input)="approverPassword.set($any($event.target).value)"
                  />
                </ob-field>
              </div>
            } @else {
              <p class="ob-callout text-sm" data-testid="petty-self-approved">
                <i class="pi pi-shield" aria-hidden="true"></i>
                <span
                  >Vượt hạn mức {{ money(policy()?.approvalLimit ?? 0) }}: bạn có quyền duyệt chi,
                  phiếu được duyệt ngay khi lập.</span
                >
              </p>
            }
          }
          @if (formError(); as error) {
            <p class="ob-callout ob-callout-danger text-sm" role="alert" data-testid="petty-error">
              <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
              <span>{{ error }}</span>
            </p>
          }
          <div class="ob-form-actions">
            <p-button
              label="Đóng"
              severity="secondary"
              [text]="true"
              (onClick)="cash.closeDialog()"
            />
            <p-button
              type="submit"
              [label]="'Lập ' + kindName(kind()).toLowerCase()"
              icon="pi pi-check"
              [loading]="saving()"
              data-testid="petty-submit"
            />
          </div>
        </form>
      }
    </p-dialog>
  `,
  styles: `
    .ob-petty-intro {
      display: flex;
      flex-direction: column;
      gap: 0.2rem;
      min-width: 0;
      font-size: var(--ob-text-sm);
    }
  `,
})
export class PettyCashDialog {
  protected readonly cash = inject(CashRegisterStore);
  private readonly auth = inject(AuthService);
  protected readonly money = formatMoney;
  protected readonly kindName = kindLabel;
  protected readonly describeSession = describeSession;
  protected readonly kinds = [...PETTY_KINDS];

  protected readonly policy = this.cash.pettyPolicy;
  protected readonly created = this.cash.pettyCreated;
  protected readonly kind = signal<PettyCashKind>('CASH_OUT');
  protected readonly category = signal<PettyCashCategory | null>(null);
  protected readonly amount = signal('');
  protected readonly reason = signal('');
  protected readonly counterparty = signal('');
  protected readonly reference = signal('');
  protected readonly approverId = signal('');
  protected readonly approverPassword = signal('');
  protected readonly approverErrors = signal<ConfirmationErrors>({});
  protected readonly errors = signal<PettyErrors>({});
  protected readonly formError = signal<string | null>(null);
  protected readonly saving = signal(false);
  /** Máy chủ vừa báo cần duyệt (hạn mức vừa đổi): hiện ô người duyệt dù chính sách cũ bảo không. */
  private readonly approvalAsked = signal(false);

  protected readonly categories = computed(() => categoriesOf(this.policy(), this.kind()));
  private readonly amountValue = computed(() => parseAmount(this.amount()));
  protected readonly overLimit = computed(
    () => this.approvalAsked() || overLimit(this.kind(), this.amountValue(), this.policy()),
  );
  protected readonly needsApprover = computed(
    () => this.approvalAsked() || needsApprover(this.kind(), this.amountValue(), this.policy()),
  );

  constructor() {
    // Mỗi lần mở hộp thoại: xoá ô cũ, chọn loại phiếu được yêu cầu.
    effect(() => {
      if (this.cash.dialog() === 'petty' && !this.created()) {
        const kind = this.cash.pettyKind();
        untracked(() => this.reset(kind));
      }
    });
  }

  private reset(kind: PettyCashKind): void {
    this.kind.set(kind);
    this.category.set(null);
    this.amount.set('');
    this.reason.set('');
    this.counterparty.set('');
    this.reference.set('');
    this.approverId.set('');
    this.approverPassword.set('');
    this.approverErrors.set({});
    this.errors.set({});
    this.formError.set(null);
    this.saving.set(false);
    this.approvalAsked.set(false);
  }

  protected setKind(kind: PettyCashKind): void {
    this.kind.set(kind);
    if (!this.categories().some((c) => c.value === this.category())) {
      this.category.set(null);
    }
    this.approvalAsked.set(false);
  }

  protected formatAmount(): void {
    const value = this.amountValue();
    if (value !== null && value > 0) {
      this.amount.set(formatMoney(value).replace(/\s*₫$/, ''));
    }
  }

  protected again(): void {
    void this.cash.showPetty(this.kind());
  }

  protected async submit(): Promise<void> {
    if (this.saving()) {
      return;
    }
    const errors = checkPettyForm(
      {
        kind: this.kind(),
        category: this.category(),
        amount: this.amount(),
        reason: this.reason(),
      },
      this.categories(),
    );
    this.errors.set(errors);
    this.formError.set(null);
    let approver = undefined;
    if (this.needsApprover()) {
      const check = checkConfirmation(
        this.approverId(),
        this.approverPassword(),
        this.auth.employee()?.employeeId,
      );
      this.approverErrors.set(check.ok ? {} : check.errors);
      if (!check.ok) {
        return;
      }
      approver = check.value;
    }
    if (Object.keys(errors).length > 0) {
      return;
    }
    this.saving.set(true);
    const result = await this.cash.createPetty({
      kind: this.kind(),
      category: this.category()!,
      amount: this.amountValue()!,
      reason: this.reason().trim(),
      counterparty: this.counterparty().trim() || undefined,
      reference: this.reference().trim() || undefined,
      approver,
    });
    this.saving.set(false);
    const problem = result.problem;
    if (!problem) {
      return;
    }
    const fields = problem.fieldErrors;
    this.errors.set({
      category: fields['category'],
      amount: fields['amount'],
      reason: fields['reason'],
    });
    if (problem.code === 'PETTY_CASH_APPROVAL_REQUIRED') {
      this.approvalAsked.set(true);
    }
    if (problem.code === 'CONFIRMATION_FAILED' || problem.code === 'CONFIRMER_NOT_ALLOWED') {
      this.approverErrors.set({ employeeId: problem.message });
    } else if (Object.keys(fields).length === 0) {
      this.formError.set(problem.message);
    }
  }
}
