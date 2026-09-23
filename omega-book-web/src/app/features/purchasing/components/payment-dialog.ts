import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { PayableControllerService } from '../../../core/api/endpoints/payable-controller/payable-controller.service';
import type {
  SupplierBalanceDto,
  SupplierPaymentMethod,
  SupplierPaymentRequest,
  SupplierTransactionDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { MoneyBox } from '../../../shared/ui/money-box';
import { ask } from '../../../shared/utils/ask';
import { SUPPLIER_PAYMENT_METHODS } from '../../../shared/utils/stock-text';
import {
  OLDEST_FIRST,
  amountError,
  missingReference,
  parseAmount,
  pastDue,
  suggested,
} from '../data/payment-rules';

type Field = 'amount' | 'method' | 'reference' | 'note';

/**
 * Ghi nhận thanh toán công nợ nhà cung cấp (PaymentDialog của máy quầy): số tiền gợi ý là phần quá
 * hạn (hoặc toàn bộ), trừ vào khoản nợ cũ nhất trước; chuyển khoản mà thiếu mã giao dịch thì hỏi lại.
 */
@Component({
  selector: 'ob-payment-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, SelectModule, MoneyBox],
  template: `
    <p-dialog
      [header]="'Thanh toán cho ' + (balance()?.supplierName ?? '')"
      [visible]="!!balance()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(40rem, 95vw)' }"
    >
      @if (balance(); as b) {
        <div class="flex flex-col gap-3" data-testid="payment-dialog">
          <div class="grid gap-2 md:grid-cols-3">
            <ob-money-box label="Còn phải trả" [value]="money(b.balance)" />
            <ob-money-box
              label="Quá hạn"
              [value]="money(b.overdueAmount)"
              [tone]="b.overdueAmount > 0 ? 'danger' : 'secondary'"
            />
            <ob-money-box
              label="Hạn gần nhất"
              [value]="b.nextDueDate ? date(b.nextDueDate, 'date') : '—'"
              [tone]="pastDue(b.nextDueDate) ? 'danger' : 'secondary'"
            />
          </div>
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>{{ oldestFirst }}
          </p>
          <div class="flex flex-wrap gap-2">
            @if (b.overdueAmount > 0) {
              <p-button
                label="Trả phần quá hạn"
                severity="secondary"
                [outlined]="true"
                (onClick)="setAmount(b.overdueAmount)"
              />
            }
            <p-button
              label="Trả hết"
              severity="secondary"
              [outlined]="true"
              (onClick)="setAmount(b.balance)"
            />
          </div>
          <div class="grid gap-3 md:grid-cols-2">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="payment-amount">Số tiền thanh toán</label>
              <input
                pInputText
                id="payment-amount"
                inputmode="numeric"
                autocomplete="off"
                [value]="amountText()"
                (input)="amountText.set($any($event.target).value); clear('amount')"
              />
              @if (errors()['amount']; as message) {
                <small class="ob-field-error" role="alert">{{ message }}</small>
              }
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="payment-method">Hình thức</label>
              <p-select
                inputId="payment-method"
                ariaLabel="Hình thức"
                [options]="methods"
                optionLabel="label"
                optionValue="value"
                [ngModel]="method()"
                (ngModelChange)="method.set($event); clear('method')"
              />
              @if (errors()['method']; as message) {
                <small class="ob-field-error" role="alert">{{ message }}</small>
              }
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="payment-reference">Mã giao dịch</label>
              <input
                pInputText
                id="payment-reference"
                autocomplete="off"
                placeholder="Mã giao dịch ngân hàng, số phiếu chi"
                [value]="reference()"
                (input)="reference.set($any($event.target).value); clear('reference')"
              />
              @if (errors()['reference']; as message) {
                <small class="ob-field-error" role="alert">{{ message }}</small>
              }
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="payment-note">Ghi chú</label>
              <input
                pInputText
                id="payment-note"
                autocomplete="off"
                [value]="note()"
                (input)="note.set($any($event.target).value); clear('note')"
              />
              @if (errors()['note']; as message) {
                <small class="ob-field-error" role="alert">{{ message }}</small>
              }
            </div>
          </div>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="payment-error">{{ message }}</p>
          }
        </div>
      }
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="cancelled.emit()"
        />
        <p-button
          label="Ghi nhận thanh toán"
          icon="pi pi-check"
          data-testid="payment-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class PaymentDialog {
  readonly balance = input<SupplierBalanceDto | null>(null);
  readonly paid = output<SupplierTransactionDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(PayableControllerService);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly methods = SUPPLIER_PAYMENT_METHODS;
  protected readonly oldestFirst = OLDEST_FIRST;
  protected readonly money = formatMoney;
  protected readonly date = formatDate;
  protected readonly pastDue = pastDue;
  protected readonly amountText = signal('');
  protected readonly method = signal<SupplierPaymentMethod | null>('BANK_TRANSFER');
  protected readonly reference = signal('');
  protected readonly note = signal('');
  protected readonly errors = signal<Partial<Record<Field, string>>>({});
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);

  constructor() {
    effect(() => {
      const balance = this.balance();
      untracked(() => {
        this.amountText.set(balance ? formatNumber(suggested(balance)) : '');
        this.method.set('BANK_TRANSFER');
        this.reference.set('');
        this.note.set('');
        this.errors.set({});
        this.error.set(null);
        this.saving.set(false);
      });
    });
  }

  protected setAmount(amount: number): void {
    this.amountText.set(formatNumber(amount));
    this.clear('amount');
  }

  protected clear(field: Field): void {
    if (this.errors()[field]) {
      this.errors.update((e) => ({ ...e, [field]: undefined }));
    }
    this.error.set(null);
  }

  protected async submit(): Promise<void> {
    const balance = this.balance();
    if (!balance?.supplierId || this.saving()) {
      return;
    }
    const amount = parseAmount(this.amountText());
    const method = this.method();
    const errors: Partial<Record<Field, string>> = {};
    const amountProblem = amountError(amount, balance.balance);
    if (amountProblem) errors.amount = amountProblem;
    if (!method) errors.method = 'Vui lòng chọn Hình thức';
    this.errors.set(errors);
    if (amount === null || !method || Object.keys(errors).length > 0) {
      return;
    }
    if (missingReference(method, this.reference())) {
      const yes = await ask(this.confirmation, {
        header: 'Thiếu mã giao dịch',
        message: 'Chuyển khoản nhưng chưa nhập mã giao dịch. Vẫn ghi nhận?',
        acceptLabel: 'Vẫn ghi nhận',
      });
      if (!yes) {
        return;
      }
    }
    const request: SupplierPaymentRequest = { amount, method };
    const reference = this.reference().trim();
    const note = this.note().trim();
    if (reference) request.reference = reference;
    if (note) request.note = note;
    this.saving.set(true);
    try {
      const payment = await firstValueFrom(
        this.api.payablePay(balance.supplierId, request, { context: silentErrors() }),
      );
      this.paid.emit(payment);
    } catch (error) {
      const problem = toProblem(error);
      const fields: Partial<Record<Field, string>> = {};
      for (const field of ['amount', 'reference', 'note'] as const) {
        if (problem.fieldErrors[field]) fields[field] = problem.fieldErrors[field];
      }
      if (problem.code === 'PAYMENT_EXCEEDS_BALANCE') {
        fields.amount = problem.message;
      }
      if (Object.keys(fields).length > 0) {
        this.errors.set(fields);
      } else {
        this.error.set(problem.message);
      }
    } finally {
      this.saving.set(false);
    }
  }
}
