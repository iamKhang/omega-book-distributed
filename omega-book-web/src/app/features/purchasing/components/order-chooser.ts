import {
  ChangeDetectionStrategy,
  Component,
  effect,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { TagModule } from 'primeng/tag';

import type { PurchaseOrderDto } from '../../../core/api/model';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { orderStatusLabel, orderTone } from '../../../shared/utils/stock-text';

/**
 * Chọn đơn đặt hàng cần nhận (OrderChooser của máy quầy): đơn đã đặt hoặc đang nhận dở của cửa hàng,
 * đặt sớm nhất ở trên. ↑/↓ chọn, Enter hoặc nhấp đúp để nhận.
 */
@Component({
  selector: 'ob-order-chooser',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, TagModule],
  template: `
    <p-dialog
      header="Chọn đơn đặt hàng cần nhận"
      [visible]="!!orders()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(36rem, 95vw)' }"
    >
      <p class="ob-note mb-2">Đơn đã đặt hoặc đang nhận dở của cửa hàng, đặt sớm nhất ở trên.</p>
      <div
        class="ob-choice-list"
        role="listbox"
        aria-label="Đơn đặt hàng chờ giao"
        data-testid="order-chooser"
      >
        @for (order of orders() ?? []; track order.purchaseOrderId; let i = $index) {
          <button
            type="button"
            role="option"
            class="ob-choice"
            [class.ob-choice-selected]="selected() === i"
            [attr.aria-selected]="selected() === i"
            [attr.data-testid]="'choose-' + order.purchaseOrderId"
            (click)="selected.set(i)"
            (dblclick)="choose(i)"
            (keydown.enter)="$event.preventDefault(); choose(i)"
            (keydown.arrowdown)="move($event, 1)"
            (keydown.arrowup)="move($event, -1)"
          >
            <span class="min-w-0 grow">
              <strong>{{ order.purchaseOrderId }} · {{ order.supplierName }}</strong>
              <span class="ob-mini-sub">
                Đặt ngày {{ date(order.orderedAt ?? order.createdAt, 'date') }} · tổng
                {{ money(order.total) }} · đã nhận {{ money(order.receivedValue) }}
              </span>
            </span>
            <p-tag [value]="label(order.status)" [severity]="tone(order.status)" />
          </button>
        }
      </div>
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="cancelled.emit()"
        />
        <p-button
          label="Nhận hàng"
          icon="pi pi-download"
          data-testid="chooser-ok"
          [disabled]="selected() < 0"
          (onClick)="choose(selected())"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class OrderChooser {
  readonly orders = input<readonly PurchaseOrderDto[] | null>(null);
  readonly chosen = output<PurchaseOrderDto>();
  readonly cancelled = output<void>();

  protected readonly selected = signal(-1);
  protected readonly date = formatDate;
  protected readonly money = formatMoney;
  protected readonly label = orderStatusLabel;
  protected readonly tone = orderTone;

  constructor() {
    effect(() => {
      const orders = this.orders();
      untracked(() => this.selected.set(orders && orders.length > 0 ? 0 : -1));
    });
  }

  protected choose(index: number): void {
    const order = this.orders()?.[index];
    if (order) {
      this.chosen.emit(order);
    }
  }

  protected move(event: Event, step: number): void {
    const button = event.currentTarget as HTMLElement;
    const target = (
      step > 0 ? button.nextElementSibling : button.previousElementSibling
    ) as HTMLElement | null;
    if (target) {
      event.preventDefault();
      target.focus();
      this.selected.update((i) => i + step);
    }
  }
}
