import { ChangeDetectionStrategy, Component, effect, input, output, signal } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';

import type { PromotionOption } from '../../../core/api/model';
import { formatMoney } from '../../../shared/pipes/format';
import { EmptyState } from '../../../shared/ui/states';
import { describePromotion } from '../data/sales-text';

/**
 * Chọn khuyến mãi hoá đơn (PromotionPicker của máy quầy, Alt+K thay F5): danh sách khuyến mãi đơn
 * đủ điều kiện kèm số tiền giảm; khuyến mãi đang áp dụng được chọn sẵn. "Tự chọn tốt nhất" để máy
 * chủ chọn.
 */
@Component({
  selector: 'ob-promotion-picker',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, EmptyState],
  styles: `
    .ob-promo-icon {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 2.25rem;
      height: 2.25rem;
      border-radius: var(--ob-radius-md);
      background: var(--ob-success-soft);
      color: var(--ob-success);
    }
  `,
  template: `
    <p-dialog
      header="Khuyến mãi hoá đơn"
      [visible]="visible()"
      (visibleChange)="!$event && closed.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(32rem, 95vw)' }"
    >
      <p class="ob-muted mb-3 text-sm">Chọn khuyến mãi cho hoá đơn</p>
      @if (options().length === 0) {
        <ob-empty-state
          icon="pi-percentage"
          title="Chưa có khuyến mãi hoá đơn phù hợp"
          detail="Đơn hàng chưa đủ điều kiện của khuyến mãi hoá đơn nào."
        />
      } @else {
        <ul role="listbox" aria-label="Khuyến mãi hoá đơn" class="flex flex-col gap-1">
          @for (option of options(); track option.promotion?.promotionId) {
            <li
              role="option"
              tabindex="0"
              class="ob-palette-item"
              [class.ob-palette-active]="option.promotion?.promotionId === chosen()"
              [attr.aria-selected]="option.promotion?.promotionId === chosen()"
              (click)="chosen.set(option.promotion?.promotionId ?? null)"
              (dblclick)="choose.emit(option.promotion?.promotionId ?? null)"
              (keydown.enter)="choose.emit(option.promotion?.promotionId ?? null)"
            >
              <span class="ob-promo-icon" aria-hidden="true"><i class="pi pi-percentage"></i></span>
              <span class="min-w-0 grow">
                <span class="block font-semibold">{{ option.promotion?.name }}</span>
                <span class="ob-muted block text-xs">
                  {{ option.promotion?.promotionId }} · {{ describe(option) }}
                </span>
              </span>
              <span class="ob-tone-success whitespace-nowrap font-semibold tabular-nums"
                >−{{ money(option.discountAmount) }}</span
              >
            </li>
          }
        </ul>
      }
      <div class="mt-4 flex justify-end gap-2">
        <p-button label="Đóng" severity="secondary" [text]="true" (onClick)="closed.emit()" />
        <p-button
          label="Tự chọn tốt nhất"
          severity="secondary"
          [outlined]="true"
          (onClick)="choose.emit(null)"
        />
        <p-button
          label="Áp dụng"
          [disabled]="chosen() === null"
          (onClick)="choose.emit(chosen())"
        />
      </div>
    </p-dialog>
  `,
})
export class PromotionPicker {
  readonly visible = input(false);
  readonly options = input<PromotionOption[]>([]);
  readonly applied = input<string | null>(null);
  readonly choose = output<string | null>();
  readonly closed = output<void>();
  protected readonly chosen = signal<string | null>(null);
  protected readonly money = formatMoney;

  constructor() {
    effect(() => {
      if (this.visible()) {
        this.chosen.set(this.applied());
      }
    });
  }

  protected describe(option: PromotionOption): string {
    return option.promotion ? describePromotion(option.promotion) : '';
  }
}
