import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  linkedSignal,
  output,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { SelectButtonModule } from 'primeng/selectbutton';

import type { PaymentMethod, ReturnOrderDto } from '../../../core/api/model';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { approvalEffects, orderHeadline } from '../data/order-text';
import { MoneyBox } from '../../../shared/ui/money-box';

/**
 * Hộp thoại xác nhận đơn đổi trả (ApproveDialog của máy quầy): nói rõ việc sẽ xảy ra (nhập lại kho,
 * xuất hàng đổi, thu thêm, chuyển kế toán hoàn tiền) và hỏi khách trả phần chênh lệch bằng tiền mặt
 * hay ATM khi đổi sang hàng đắt hơn. Tiền thu thêm vào ca đang mở của quầy gắn với máy này: máy chưa
 * đăng kí, bị thu hồi hoặc quầy chưa mở ca thì báo ngay và không cho xác nhận.
 */
@Component({
  selector: 'ob-approve-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, SelectButtonModule, MoneyBox],
  styles: `
    .ob-approve-effects {
      padding: 0.75rem 0.875rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
      background: var(--ob-surface-muted);
    }
  `,
  template: `
    <p-dialog
      header="Xác nhận đơn đổi trả"
      [visible]="!!order()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [style]="{ width: 'min(34rem, 95vw)' }"
      [draggable]="false"
    >
      @if (order(); as order) {
        <div class="flex flex-col gap-4" data-testid="approve-dialog">
          <p class="text-base font-semibold">Xác nhận đơn {{ order.returnOrderId }}?</p>
          <ob-money-box testId="approve-amount" [headline]="headline()" />
          @if (order.amountDue > 0) {
            <div class="flex flex-col gap-2">
              <span class="font-medium" id="approve-method-label">
                Khách đổi sang hàng đắt hơn. Khách trả phần chênh lệch bằng:
              </span>
              <p-selectbutton
                [options]="methods"
                optionLabel="label"
                optionValue="value"
                [allowEmpty]="false"
                ariaLabelledBy="approve-method-label"
                [ngModel]="method()"
                (ngModelChange)="method.set($event)"
              />
              @if (cashProblem(); as problem) {
                <p
                  class="ob-callout ob-callout-warn text-sm"
                  role="alert"
                  data-testid="approve-cash"
                >
                  <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
                  <span>{{ problem }}</span>
                </p>
              } @else {
                <p class="ob-note" data-testid="approve-cash">
                  Tiền thu vào ca {{ cash.openSessionId() }} của {{ registerName() }}.
                </p>
              }
            </div>
          }
          <div class="ob-approve-effects">
            <span class="ob-section-title">Khi xác nhận:</span>
            <ul class="flex flex-col gap-1.5 text-sm" data-testid="approve-effects">
              @for (effect of effects(); track effect) {
                <li class="flex items-start gap-2">
                  <i class="pi pi-check-circle ob-tone-success mt-0.5" aria-hidden="true"></i
                  ><span>{{ effect }}</span>
                </li>
              }
            </ul>
          </div>
        </div>
      }
      <ng-template #footer>
        @if (needsSession()) {
          <p-button
            label="Mở ca"
            icon="pi pi-wallet"
            data-testid="approve-open-cash"
            severity="secondary"
            [outlined]="true"
            (onClick)="openSession()"
          />
        }
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="cancelled.emit()"
        />
        <p-button
          label="Xác nhận đơn"
          icon="pi pi-check"
          data-testid="approve-ok"
          [disabled]="!!cashProblem()"
          [loading]="busy()"
          (onClick)="confirmed.emit(order()!.amountDue > 0 ? method() : null)"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class ApproveDialog {
  readonly order = input<ReturnOrderDto | null>(null);
  readonly busy = input(false);
  readonly confirmed = output<PaymentMethod | null>();
  readonly cancelled = output<void>();

  protected readonly cash = inject(CashRegisterStore);
  protected readonly methods = [
    { label: 'Tiền mặt', value: 'CASH' as PaymentMethod },
    { label: 'ATM', value: 'ATM' as PaymentMethod },
  ];
  /** Mặc định tiền mặt mỗi lần mở cho một đơn khác. */
  protected readonly method = linkedSignal<ReturnOrderDto | null, PaymentMethod>({
    source: this.order,
    computation: () => 'CASH',
  });

  protected readonly headline = computed(() => {
    const order = this.order();
    return order ? orderHeadline(order) : null;
  });
  protected readonly effects = computed(() => {
    const order = this.order();
    return order ? approvalEffects(order, order.amountDue > 0 ? this.method() : null) : [];
  });
  protected readonly registerName = computed(() => this.cash.device()?.registerName ?? 'quầy');

  /** Không thu được tiền ở máy này: lí do (máy quầy, chưa mở ca), `null` nếu được. */
  protected readonly cashProblem = computed<string | null>(() => {
    const order = this.order();
    if (!order || order.amountDue <= 0 || this.cash.loading()) {
      return null;
    }
    const device = this.cash.deviceProblem();
    if (device) {
      return device;
    }
    if (!this.cash.registered()) {
      return null; // chưa biết trạng thái máy: để máy chủ kiểm
    }
    return this.cash.isOpen()
      ? null
      : `${this.registerName()} chưa mở ca. Vui lòng mở ca trước khi thu tiền khách trả thêm.`;
  });

  protected readonly needsSession = computed(
    () =>
      !!this.order() &&
      this.order()!.amountDue > 0 &&
      this.cash.registered() &&
      !this.cash.isOpen() &&
      !this.cash.loading(),
  );

  protected openSession(): void {
    this.cancelled.emit();
    this.cash.showOpen();
  }
}
