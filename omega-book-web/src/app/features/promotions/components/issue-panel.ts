import {
  ChangeDetectionStrategy,
  Component,
  computed,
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
import { InputTextModule } from 'primeng/inputtext';
import { RadioButtonModule } from 'primeng/radiobutton';
import { firstValueFrom } from 'rxjs';

import { CustomerControllerService } from '../../../core/api/endpoints/customer-controller/customer-controller.service';
import { VoucherBatchControllerService } from '../../../core/api/endpoints/voucher-batch-controller/voucher-batch-controller.service';
import type {
  CustomerDto,
  IssueCodesRequest,
  VoucherBatchDetailDto,
  VoucherCodeDto,
  VoucherCodesResult,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { ask } from '../../../shared/utils/ask';
import { CUSTOMER_RANKS, labelOf } from '../../../shared/utils/catalog-labels';
import { splitServerErrors } from '../../../shared/utils/field-errors';
import { batchStatusLabel } from '../data/promo-labels';
import { rangeProblem } from '../data/voucher-rules';
import { codeValidity } from '../data/voucher-text';
import { prefillRange } from './code-dialogs';

export type IssueMode = 'all' | 'selected' | 'range' | 'customer';

/** Lời nhắc khi không có quyền quản lí ở mọi cửa hàng của đợt. */
export const NO_MANAGE =
  'Cần quyền "Tạo đợt voucher, sinh, nhập, phát hành, huỷ mã, dừng đợt, mở khoá nhập voucher" ở mọi cửa hàng của đợt';
export const NO_EXPORT =
  'Cần quyền "Xem toàn bộ mã voucher, xuất file, in phiếu" ở mọi cửa hàng của đợt';

/**
 * Thẻ "Phát hành" của đợt (IssuePane của máy quầy): mọi mã chưa phát hành, các mã đang chọn ở thẻ
 * Mã, một khoảng mã, hoặc một mã cho một khách (tìm theo số điện thoại). Mã vừa phát hành cho
 * khách hiện đầy đủ (nếu có quyền xem) để đọc hoặc gửi cho khách.
 */
@Component({
  selector: 'ob-issue-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, InputTextModule, RadioButtonModule],
  template: `
    <div class="flex flex-col gap-4" data-testid="issue-panel">
      @if (!active()) {
        <p class="ob-callout ob-callout-warn text-sm" data-testid="issue-notice">
          <i class="pi pi-info-circle" aria-hidden="true"></i>
          <span
            >Chỉ phát hành được mã khi đợt đang chạy (trạng thái hiện tại:
            {{ statusLabel(detail().status) }}).</span
          >
        </p>
      } @else if (!detail().manageable) {
        <p class="ob-callout ob-callout-warn text-sm" data-testid="issue-notice">
          <i class="pi pi-lock" aria-hidden="true"></i>
          <span>{{ NO_MANAGE }}</span>
        </p>
      }
      @if (bound()) {
        <p class="ob-callout text-sm">
          <i class="pi pi-user" aria-hidden="true"></i>
          <span>Đợt gắn tên khách: mỗi mã phải phát hành cho một thành viên.</span>
        </p>
      }
      <fieldset class="flex flex-col gap-3" [disabled]="!allowed()">
        <legend class="ob-section-title">Cách phát hành</legend>
        <span class="ob-issue-option" [class.ob-issue-option-active]="mode() === 'all'">
          <p-radiobutton
            name="issue-mode"
            value="all"
            inputId="issue-all"
            [disabled]="!allowed() || bound()"
            [ngModel]="mode()"
            (ngModelChange)="mode.set($event)"
          />
          <label for="issue-all"
            >Mọi mã chưa phát hành của đợt ({{ count(detail().counts?.unissued ?? 0) }} mã)</label
          >
        </span>
        <span class="ob-issue-option" [class.ob-issue-option-active]="mode() === 'selected'">
          <p-radiobutton
            name="issue-mode"
            value="selected"
            inputId="issue-selected"
            [disabled]="!allowed() || bound() || selected().length === 0"
            [ngModel]="mode()"
            (ngModelChange)="mode.set($event)"
          />
          <label for="issue-selected"
            >Các mã đang chọn ở thẻ Mã ({{ count(selected().length) }} mã)</label
          >
        </span>
        <div
          class="ob-issue-option flex-col items-stretch"
          [class.ob-issue-option-active]="mode() === 'range'"
        >
          <span class="flex items-center gap-2">
            <p-radiobutton
              name="issue-mode"
              value="range"
              inputId="issue-range"
              [disabled]="!allowed() || bound()"
              [ngModel]="mode()"
              (ngModelChange)="mode.set($event)"
            />
            <label for="issue-range">Khoảng mã theo thứ tự tạo</label>
          </span>
          <div class="grid gap-3 pl-7 sm:grid-cols-2">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="issue-from">Từ mã</label>
              <input
                pInputText
                id="issue-from"
                autocomplete="off"
                placeholder="Mã đầu (in trên phiếu)"
                [disabled]="mode() !== 'range'"
                [ngModel]="from()"
                (ngModelChange)="from.set($event)"
              />
              <small class="ob-field-error" role="alert">{{ errors()['fromCode'] }}</small>
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="issue-to">Đến mã</label>
              <input
                pInputText
                id="issue-to"
                autocomplete="off"
                placeholder="Mã cuối"
                [disabled]="mode() !== 'range'"
                [ngModel]="to()"
                (ngModelChange)="to.set($event)"
              />
              <small class="ob-field-error" role="alert">{{ errors()['toCode'] }}</small>
            </div>
          </div>
        </div>
        <div
          class="ob-issue-option flex-col items-stretch"
          [class.ob-issue-option-active]="mode() === 'customer'"
        >
          <span class="flex items-center gap-2">
            <p-radiobutton
              name="issue-mode"
              value="customer"
              inputId="issue-customer"
              [disabled]="!allowed()"
              [ngModel]="mode()"
              (ngModelChange)="mode.set($event)"
            />
            <label for="issue-customer"
              >Cho một khách hàng (hệ thống lấy một mã chưa phát hành)</label
            >
          </span>
          <div class="flex flex-col gap-1 pl-7">
            <label class="ob-label" for="issue-phone">Số điện thoại</label>
            <div class="flex gap-2">
              <input
                pInputText
                id="issue-phone"
                autocomplete="off"
                inputmode="tel"
                class="grow"
                placeholder="Số điện thoại của khách"
                [disabled]="mode() !== 'customer'"
                [ngModel]="phone()"
                (ngModelChange)="phoneChanged($event)"
                (keydown.enter)="$event.preventDefault(); findCustomer()"
              />
              <p-button
                label="Tìm"
                icon="pi pi-search"
                severity="secondary"
                [disabled]="mode() !== 'customer'"
                [loading]="finding()"
                (onClick)="findCustomer()"
              />
            </div>
            <small class="ob-field-error" role="alert">{{ errors()['customerId'] }}</small>
            <span class="ob-muted text-sm" data-testid="issue-customer-label">{{
              customerLabel()
            }}</span>
          </div>
        </div>
      </fieldset>
      <div class="flex flex-col gap-1">
        <label class="ob-label" for="issue-note">Ghi chú</label>
        <input
          pInputText
          id="issue-note"
          autocomplete="off"
          placeholder="Ví dụ: Tặng khách hội sách"
          [disabled]="!allowed()"
          [ngModel]="note()"
          (ngModelChange)="note.set($event)"
        />
        <small class="ob-muted">Tối đa 200 kí tự</small>
        <small class="ob-field-error" role="alert">{{ errors()['note'] }}</small>
      </div>
      <div class="flex justify-end">
        <p-button
          label="Phát hành"
          icon="pi pi-send"
          data-testid="issue-submit"
          [disabled]="!allowed() || busy()"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </div>
      @if (result(); as r) {
        <div class="ob-card flex flex-col gap-2 p-4" data-testid="issue-result">
          <span class="ob-section-title">Mã đã phát hành cho {{ r.customer }}</span>
          <strong class="text-2xl tracking-wider" data-testid="issue-result-code">{{
            r.code.code
          }}</strong>
          @if (validity(r.code); as v) {
            <span class="ob-muted text-sm">Hạn dùng: {{ v }}</span>
          }
          @if (r.code.masked) {
            <p class="ob-note">Mã bị che vì bạn không có quyền xem toàn bộ mã.</p>
          } @else {
            <input
              pInputText
              readonly
              aria-label="Mã đã phát hành (chọn để chép)"
              [value]="r.code.code ?? ''"
              (focus)="$any($event.target).select()"
            />
          }
        </div>
      }
    </div>
  `,
  styles: `
    .ob-issue-option {
      display: flex;
      align-items: center;
      gap: 0.6rem;
      padding: 0.75rem 0.9rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
      background: var(--ob-surface);
      transition:
        border-color var(--ob-duration-fast) var(--ob-ease),
        background-color var(--ob-duration-fast) var(--ob-ease);
    }
    .ob-issue-option-active {
      border-color: var(--ob-accent);
      background: var(--ob-accent-softer);
    }
  `,
})
export class IssuePanel {
  readonly detail = input.required<VoucherBatchDetailDto>();
  readonly selected = input<readonly VoucherCodeDto[]>([]);
  readonly busy = input(false);
  /** Đổi mỗi lần bấm "Phát hành…" ở thẻ Mã: chọn sẵn cách phát hành theo các mã đang chọn. */
  readonly prefill = input(0);
  readonly issued = output<VoucherCodesResult>();

  private readonly api = inject(VoucherBatchControllerService);
  private readonly customers = inject(CustomerControllerService);
  private readonly notifier = inject(Notifier);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly NO_MANAGE = NO_MANAGE;
  protected readonly count = formatNumber;
  protected readonly statusLabel = batchStatusLabel;
  protected readonly validity = codeValidity;

  protected readonly mode = signal<IssueMode>('all');
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly phone = signal('');
  protected readonly found = signal<CustomerDto | null>(null);
  protected readonly customerLabel = signal('');
  protected readonly finding = signal(false);
  protected readonly note = signal('');
  protected readonly errors = signal<Record<string, string>>({});
  protected readonly saving = signal(false);
  protected readonly result = signal<{ customer: string; code: VoucherCodeDto } | null>(null);
  private findRequest = 0;

  protected readonly bound = computed(() => !!this.detail().batch?.customerBound);
  protected readonly active = computed(() => this.detail().status === 'ACTIVE');
  protected readonly allowed = computed(() => this.active() && this.detail().manageable);

  constructor() {
    // Đợt đổi (hoặc vừa tải lại): đợt gắn tên khách chỉ phát hành cho khách
    effect(() => {
      const bound = this.bound();
      untracked(() => {
        if (bound) {
          this.mode.set('customer');
        } else if (this.mode() === 'customer' && !this.phone()) {
          this.mode.set('all');
        }
      });
    });
    // Bỏ chọn hết mã ở thẻ Mã thì không còn cách "các mã đang chọn"
    effect(() => {
      const count = this.selected().length;
      untracked(() => {
        if (this.mode() === 'selected' && count === 0) {
          this.mode.set(this.bound() ? 'customer' : 'all');
        }
      });
    });
    effect(() => {
      if (this.prefill() > 0) {
        untracked(() => {
          const chosen = this.selected();
          if (chosen.length > 0 && !this.bound()) {
            this.mode.set('selected');
          }
          const range = prefillRange(chosen);
          if (range.from) {
            this.from.set(range.from);
            this.to.set(range.to);
          }
        });
      }
    });
  }

  protected phoneChanged(value: string): void {
    this.phone.set(value);
    this.found.set(null);
    this.findRequest++;
    this.customerLabel.set('');
  }

  protected async findCustomer(): Promise<void> {
    const digits = this.phone().replace(/\D/g, '');
    this.errors.set({});
    if (digits === '') {
      this.customerLabel.set('Nhập số điện thoại của khách');
      return;
    }
    this.found.set(null);
    const request = ++this.findRequest;
    this.customerLabel.set('Đang tìm...');
    this.finding.set(true);
    try {
      const value = (await firstValueFrom(
        this.customers.customerSearch({ phone: digits }, { context: silentErrors() }),
      )) as CustomerDto | null;
      if (request !== this.findRequest) {
        return;
      }
      if (!value?.customerId) {
        this.customerLabel.set(`Không có khách hàng có số ${digits}`);
      } else if (value.defaultCustomer) {
        this.customerLabel.set('Không phát hành mã cho khách lẻ');
      } else {
        this.found.set(value);
        this.customerLabel.set(
          `${value.customerId} - ${value.name} (hạng ${labelOf(CUSTOMER_RANKS, value.rank)})`,
        );
      }
    } catch (error) {
      if (request !== this.findRequest) {
        return;
      }
      const problem = toProblem(error);
      this.customerLabel.set(
        problem.code === 'CUSTOMER_NOT_FOUND' || problem.status === 404
          ? `Không có khách hàng có số ${digits}`
          : problem.message,
      );
    } finally {
      if (request === this.findRequest) {
        this.finding.set(false);
      }
    }
  }

  protected async submit(): Promise<void> {
    const detail = this.detail();
    const id = detail.batch?.batchId;
    if (!id || this.saving() || this.busy() || !this.allowed()) {
      return;
    }
    this.errors.set({});
    const text = this.note().trim();
    if (text.length > 200) {
      this.errors.set({ note: 'Ghi chú tối đa 200 kí tự' });
      return;
    }
    const note = text === '' ? undefined : text;
    let request: IssueCodesRequest;
    let question: string | null;
    let customer: CustomerDto | null = null;
    switch (this.mode()) {
      case 'all':
        request = { all: true, note };
        question = `Phát hành mọi mã chưa phát hành (${formatNumber(detail.counts?.unissued ?? 0)} mã) của đợt ${id}?`;
        break;
      case 'selected': {
        const codes = this.selected();
        if (codes.length === 0) {
          this.notifier.warn('Chưa chọn mã nào ở thẻ Mã');
          return;
        }
        request = { all: false, codeIds: codes.map((c) => c.codeId), note };
        question = `Phát hành ${formatNumber(codes.length)} mã đang chọn?`;
        break;
      }
      case 'range': {
        const a = this.from().trim();
        const b = this.to().trim();
        const problem = rangeProblem(a, b);
        if (problem) {
          this.errors.set(
            a === '' || a.includes('*') ? { fromCode: problem } : { toCode: problem },
          );
          return;
        }
        request = { all: false, fromCode: a, toCode: b, note };
        question = `Phát hành các mã chưa phát hành từ ${a} đến ${b}?`;
        break;
      }
      default: {
        const found = this.found();
        if (!found?.customerId) {
          this.errors.set({ customerId: 'Hãy tìm khách hàng theo số điện thoại' });
          return;
        }
        customer = found;
        request = { all: false, customerId: found.customerId, note };
        question = null;
      }
    }
    if (
      question !== null &&
      !(await ask(this.confirmation, {
        header: 'Phát hành mã',
        message: question,
        acceptLabel: 'Phát hành',
      }))
    ) {
      return;
    }
    this.saving.set(true);
    try {
      const done = await firstValueFrom(
        this.api.voucherBatchIssue(id, request, { context: silentErrors() }),
      );
      this.note.set('');
      const code = done.codes?.[0];
      this.result.set(customer && code ? { customer: customer.name ?? '', code } : null);
      this.issued.emit(done);
    } catch (error) {
      const split = splitServerErrors(error, ['fromCode', 'toCode', 'customerId', 'note']);
      this.errors.set(split.fields);
      this.notifier.error('Không phát hành được', toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
