import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TagModule } from 'primeng/tag';
import { TextareaModule } from 'primeng/textarea';

import { parseMoney } from '../../../core/cash/cash-dialogs';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { MoneyBox } from '../../../shared/ui/money-box';
import { ask } from '../../../shared/utils/ask';
import {
  atmDifference,
  atmError,
  atmIn,
  attention,
  dayCloseError,
  handling,
  previewMessage,
  previewTone,
  statusLabel,
  varianceText,
  varianceTone,
} from '../data/cash-rules';
import { DayCloseStore } from '../data/day-close.store';

/**
 * Hộp thoại số liệu ngày / kết toán ngày (DayCloseDialog của máy quầy): chọn cửa hàng, ngày; xem
 * tổng thu, các ca và điều kiện chốt; kết toán thì nhập tổng tiền theo phiếu chốt máy POS.
 */
@Component({
  selector: 'ob-day-close-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DialogModule,
    InputTextModule,
    SelectModule,
    TagModule,
    TextareaModule,
    MoneyBox,
  ],
  template: `
    <p-dialog
      [header]="closing() ? 'Kết toán ngày' : 'Số liệu ngày'"
      [visible]="store.mode() !== null"
      (visibleChange)="$event ? null : store.closeDialog()"
      [modal]="true"
      [style]="{ width: 'min(56rem, 98vw)' }"
      [draggable]="false"
    >
      <div
        class="flex flex-col gap-4"
        [attr.data-testid]="closing() ? 'day-close-dialog' : 'day-preview-dialog'"
      >
        @if (closing()) {
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Kết toán chốt sổ quỹ một ngày: mọi ca phải đã kết và chênh lệch vượt ngưỡng phải được
            quản lý xác nhận. Sau khi chốt không mở thêm ca trong ngày này được.
          </p>
        }
        <div class="grid gap-3 md:grid-cols-2">
          <div class="flex flex-col gap-1">
            <label for="day-close-store" class="ob-label">Cửa hàng</label>
            <p-select
              appendTo="body"
              inputId="day-close-store"
              ariaLabel="Cửa hàng"
              [options]="store.choices()"
              optionLabel="label"
              optionValue="value"
              [ngModel]="store.storeId()"
              (ngModelChange)="store.setStore($event)"
            />
          </div>
          <div class="flex flex-col gap-1">
            <label for="day-close-date" class="ob-label">Ngày làm việc</label>
            <input
              pInputText
              id="day-close-date"
              type="date"
              [value]="store.date() ?? ''"
              (change)="store.setDate($any($event.target).value)"
            />
          </div>
          @if (closing()) {
            <div class="flex flex-col gap-1">
              <label for="day-close-atm" class="ob-label">Tổng tiền theo phiếu chốt máy POS</label>
              <input
                pInputText
                id="day-close-atm"
                inputmode="numeric"
                autocomplete="off"
                [value]="atm()"
                (input)="atm.set($any($event.target).value); atmFieldError.set(null)"
              />
              <small class="ob-muted">Nhập 0 nếu trong ngày không có giao dịch thẻ.</small>
              @if (atmHint(); as hint) {
                <small data-testid="day-close-atm-diff" [class]="atmHintClass()">{{ hint }}</small>
              }
              @if (atmFieldError(); as error) {
                <small class="ob-field-error" role="alert">{{ error }}</small>
              }
            </div>
            <div class="flex flex-col gap-1">
              <label for="day-close-note" class="ob-label">Ghi chú</label>
              <textarea
                pTextarea
                id="day-close-note"
                rows="2"
                maxlength="500"
                [value]="note()"
                (input)="note.set($any($event.target).value)"
              ></textarea>
            </div>
          }
        </div>

        @if (store.preview(); as p) {
          <div class="grid gap-2 md:grid-cols-3">
            <ob-money-box
              label="Tiền mặt phải nộp"
              testId="day-deposit"
              [value]="money(p.cashToDeposit)"
            />
            <ob-money-box
              label="Chênh lệch các ca"
              testId="day-variance"
              [value]="varianceText(p.varianceTotal)"
              [tone]="varianceTone(p.varianceTotal)"
            />
            <ob-money-box
              label="Thu ATM"
              testId="day-atm"
              [value]="money(atmIn(p.totals))"
              tone="secondary"
            />
          </div>
          @if (p.totals; as t) {
            <div class="ob-stat-row">
              <div class="ob-stat">
                <span class="ob-stat-value">{{ money(t.cashSales) }}</span>
                <span class="ob-stat-label">Tiền mặt bán hàng · {{ t.billCount }} hoá đơn</span>
              </div>
              <div class="ob-stat">
                <span class="ob-stat-value">{{ money(t.cashExchange) }}</span>
                <span class="ob-stat-label">Tiền mặt đổi hàng</span>
              </div>
              <div class="ob-stat">
                <span class="ob-stat-value">{{ money(t.drops) }}</span>
                <span class="ob-stat-label">Đã nộp giữa ca</span>
              </div>
              @if (t.pettyCashOut || t.pettyCashIn) {
                <div class="ob-stat" data-testid="day-preview-petty">
                  <span class="ob-stat-value"
                    >−{{ money(t.pettyCashOut) }} / +{{ money(t.pettyCashIn) }}</span
                  >
                  <span class="ob-stat-label">Phiếu chi / phiếu thu (ngoài bán hàng)</span>
                </div>
              }
              <div class="ob-stat">
                <span class="ob-stat-value">{{ money(t.payosSales + t.momoSales) }}</span>
                <span class="ob-stat-label"
                  >PayOS {{ money(t.payosSales) }} · MoMo {{ money(t.momoSales) }} (đối soát
                  riêng)</span
                >
              </div>
              <div class="ob-stat">
                <span class="ob-stat-value">{{ (p.sessions ?? []).length }}</span>
                <span class="ob-stat-label">Ca trong ngày</span>
              </div>
            </div>
          }
          <p
            data-testid="day-close-message"
            role="status"
            class="text-sm whitespace-pre-line"
            [class]="messageClass()"
          >
            {{ message() }}
          </p>
          <section>
            <h4 class="ob-section-title">Các ca trong ngày</h4>
            @if ((p.sessions ?? []).length === 0) {
              <p class="ob-muted text-sm">Không có ca nào trong ngày</p>
            } @else {
              <div class="overflow-x-auto">
                <table class="ob-mini-table" data-testid="day-sessions">
                  <thead>
                    <tr>
                      <th scope="col">Mã ca</th>
                      <th scope="col">Quầy</th>
                      <th scope="col">Thu ngân</th>
                      <th scope="col">Trạng thái</th>
                      <th scope="col">Mở lúc</th>
                      <th scope="col">Kết lúc</th>
                      <th scope="col" class="ob-num">Tiền đếm</th>
                      <th scope="col">Chênh lệch</th>
                      <th scope="col">Xử lí chênh lệch</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (s of p.sessions ?? []; track s.sessionId) {
                      <tr [class.ob-row-alert]="attention(s)">
                        <td>{{ s.sessionId }}</td>
                        <td>{{ s.registerName }}</td>
                        <td>{{ s.openedByName }}</td>
                        <td>{{ statusLabel(s.status) }}</td>
                        <td class="whitespace-nowrap">{{ date(s.openedAt, 'datetime') }}</td>
                        <td class="whitespace-nowrap">{{ date(s.closedAt, 'datetime') }}</td>
                        <td class="ob-num whitespace-nowrap">
                          {{
                            s.counted === null || s.counted === undefined ? '' : money(s.counted)
                          }}
                        </td>
                        <td>{{ varianceText(s.variance) }}</td>
                        <td>{{ handling(s) }}</td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            }
          </section>
        } @else if (store.previewError(); as error) {
          <p class="ob-danger text-sm" role="alert">Không tải được số liệu ngày: {{ error }}</p>
        } @else if (store.previewLoading()) {
          <p class="ob-muted text-sm">Đang tải số liệu ngày...</p>
        } @else {
          <p class="ob-muted text-sm">Chọn cửa hàng và ngày để xem số liệu.</p>
        }
        @if (formError(); as error) {
          <p
            class="ob-danger text-sm whitespace-pre-line"
            role="alert"
            data-testid="day-close-error"
          >
            {{ error }}
          </p>
        }
      </div>
      <ng-template #footer>
        @if (closing()) {
          <p-button
            label="Quay lại"
            severity="secondary"
            [text]="true"
            (onClick)="store.closeDialog()"
          />
          <p-button
            label="Chốt kết toán"
            icon="pi pi-lock"
            data-testid="day-close-ok"
            [loading]="store.saving()"
            (onClick)="submit()"
          />
        } @else {
          <p-button label="Đóng" severity="secondary" (onClick)="store.closeDialog()" />
        }
      </ng-template>
    </p-dialog>
  `,
})
export class DayCloseDialog {
  protected readonly store = inject(DayCloseStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly money = formatMoney;
  protected readonly date = formatDate;
  protected readonly varianceText = varianceText;
  protected readonly varianceTone = varianceTone;
  protected readonly atmIn = atmIn;
  protected readonly attention = attention;
  protected readonly handling = handling;
  protected readonly statusLabel = statusLabel;

  protected readonly atm = signal('');
  protected readonly note = signal('');
  protected readonly atmFieldError = signal<string | null>(null);
  protected readonly formError = signal<string | null>(null);

  protected readonly closing = computed(() => this.store.mode() === 'close');
  private readonly atmValue = computed(() => {
    const text = this.atm().trim();
    return text === '' ? null : parseMoney(text);
  });
  protected readonly atmHint = computed(() => {
    const preview = this.store.preview();
    if (!this.closing() || !preview) {
      return '';
    }
    const value = this.atmValue();
    return value === null
      ? `Hệ thống ghi nhận ${formatMoney(atmIn(preview.totals))} thu qua thẻ`
      : atmDifference(value, preview);
  });
  protected readonly atmHintClass = computed(() => {
    const preview = this.store.preview();
    const value = this.atmValue();
    if (!preview || value === null) {
      return 'ob-muted';
    }
    const tone = varianceTone(value - atmIn(preview.totals));
    return tone === 'success'
      ? 'ob-tone-success'
      : tone === 'danger'
        ? 'ob-danger'
        : 'ob-tone-warn';
  });
  protected readonly message = computed(() => previewMessage(this.store.preview()));
  protected readonly messageClass = computed(() => {
    switch (previewTone(this.store.preview())) {
      case 'success':
        return 'ob-callout ob-callout-success';
      case 'danger':
        return 'ob-callout ob-callout-warn ob-danger';
      default:
        return 'ob-callout';
    }
  });

  constructor() {
    effect(() => {
      if (this.store.mode() !== null) {
        this.atm.set('');
        this.note.set('');
        this.atmFieldError.set(null);
        this.formError.set(null);
      }
    });
  }

  protected async submit(): Promise<void> {
    const storeId = this.store.storeId();
    const day = this.store.date();
    const error = dayCloseError(this.store.preview(), storeId, day);
    this.formError.set(error);
    if (error) {
      return;
    }
    const value = this.atm().trim() === '' ? null : parseMoney(this.atm());
    const atmProblem = atmError(value);
    this.atmFieldError.set(atmProblem);
    if (atmProblem || value === null || !storeId || !day) {
      return;
    }
    const ok = await ask(this.confirmation, {
      header: 'Kết toán ngày',
      message: `Chốt kết toán ngày ${formatDate(day)}? Sau khi chốt không mở thêm ca trong ngày này được.`,
      acceptLabel: 'Chốt sổ',
    });
    if (!ok) {
      return;
    }
    const note = this.note().trim();
    const saved = await this.store.create({
      storeId,
      businessDate: day,
      atmSettlement: value,
      ...(note ? { note } : {}),
    });
    if (!saved?.dayCloseId) {
      return;
    }
    if (
      await ask(this.confirmation, {
        header: 'In phiếu kết toán',
        message: 'In phiếu kết toán ngày?',
        acceptLabel: 'In phiếu',
      })
    ) {
      await this.store.print(saved.dayCloseId);
    }
    await this.store.showCreated(saved);
  }
}
