import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  inject,
  model,
} from '@angular/core';
import { InputTextModule } from 'primeng/inputtext';

import { formatMoney } from '../../shared/pipes/format';
import { DENOMINATIONS, notesTotal } from '../../shared/utils/cash-notes';

/**
 * Bảng đếm tiền theo mệnh giá (mở ca, nộp tiền, kết ca) như `CashCountEditor` của máy quầy: lưới tờ
 * tiền dùng chung với tiền khách đưa ở Bán hàng (`.ob-banknote`), mỗi tờ một ô số tờ cao 48px,
 * thành tiền từng tờ và tổng cộng lớn màu nhấn tính ngay.
 */
@Component({
  selector: 'ob-cash-count-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [InputTextModule],
  template: `
    <div
      class="ob-banknotes"
      role="group"
      aria-label="Đếm tiền theo mệnh giá"
      data-testid="cash-count-editor"
    >
      @for (value of denominations; track value; let i = $index) {
        <div class="ob-banknote" [class.ob-banknote-picked]="(counts()[i] || 0) > 0">
          <label class="ob-cash-note">
            <span class="ob-banknote-value">{{ money(value) }}</span>
            <input
              pInputText
              type="text"
              inputmode="numeric"
              autocomplete="off"
              class="ob-banknote-input"
              placeholder="0"
              [attr.aria-label]="'Số tờ ' + money(value)"
              [value]="counts()[i] || ''"
              (input)="set(i, $any($event.target).value)"
              (focus)="$any($event.target).select()"
            />
            <span class="ob-banknote-line">= {{ money(value * (counts()[i] || 0)) }}</span>
          </label>
        </div>
      }
    </div>
    <p class="ob-cash-total mt-3" data-testid="cash-count-total" aria-live="polite">
      <span class="ob-cash-total-label">Tổng cộng</span>
      <span class="ob-cash-total-value">{{ money(total()) }}</span>
    </p>
  `,
  styles: `
    .ob-cash-note {
      display: flex;
      flex: 1;
      flex-direction: column;
      gap: 0.35rem;
      min-width: 0;
      padding: 0.5rem 0.6rem 0.55rem;
      cursor: text;
    }
  `,
})
export class CashCountEditor {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  readonly counts = model<number[]>(DENOMINATIONS.map(() => 0));
  protected readonly denominations = DENOMINATIONS;
  readonly total = computed(() => notesTotal(this.counts()));
  protected readonly money = formatMoney;

  protected set(index: number, text: string): void {
    const digits = text.replace(/\D/g, '').slice(0, 6);
    const next = [...this.counts()];
    next[index] = digits === '' ? 0 : Number(digits);
    this.counts.set(next);
  }

  /** Con trỏ vào ô đầu (hộp thoại vừa mở). */
  focusFirst(): void {
    this.host.nativeElement.querySelector<HTMLInputElement>('input')?.focus();
  }
}
