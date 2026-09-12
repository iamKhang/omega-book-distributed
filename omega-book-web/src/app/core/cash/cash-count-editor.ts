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
 * Bảng đếm tiền theo mệnh giá (mở ca, nộp tiền, kết ca) như `CashCountEditor` của máy quầy: mỗi
 * mệnh giá một ô số tờ, thành tiền từng dòng và tổng cộng tính ngay.
 */
@Component({
  selector: 'ob-cash-count-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [InputTextModule],
  template: `
    <table class="w-full text-sm" data-testid="cash-count-editor">
      <thead>
        <tr class="ob-muted text-left">
          <th class="py-1 font-medium">Mệnh giá</th>
          <th class="py-1 font-medium">Số tờ</th>
          <th class="py-1 text-right font-medium">Thành tiền</th>
        </tr>
      </thead>
      <tbody>
        @for (value of denominations; track value; let i = $index) {
          <tr>
            <td class="py-0.5">{{ money(value) }}</td>
            <td class="py-0.5">
              <input
                pInputText
                type="text"
                inputmode="numeric"
                class="w-24"
                [attr.aria-label]="'Số tờ ' + money(value)"
                [value]="counts()[i] || ''"
                (input)="set(i, $any($event.target).value)"
              />
            </td>
            <td class="py-0.5 text-right tabular-nums">{{ money(value * (counts()[i] || 0)) }}</td>
          </tr>
        }
      </tbody>
    </table>
    <p class="mt-2 text-right font-semibold" data-testid="cash-count-total">
      Tổng cộng: {{ money(total()) }}
    </p>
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
