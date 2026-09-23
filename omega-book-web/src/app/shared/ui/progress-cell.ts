import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { formatNumber } from '../pipes/format';

/** "đã/tổng" kèm thanh tiến độ nhỏ (đã nhận / đặt, đã đếm / số dòng). */
@Component({
  selector: 'ob-progress-cell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="ob-progress">
      <span
        class="ob-progress-bar"
        role="progressbar"
        [attr.aria-valuenow]="done()"
        aria-valuemin="0"
        [attr.aria-valuemax]="total()"
        [attr.aria-label]="label()"
      >
        <span class="ob-progress-fill" [style.width.%]="percent()"></span>
      </span>
      <span>{{ text() }}</span>
    </span>
  `,
})
export class ProgressCell {
  readonly done = input.required<number>();
  readonly total = input.required<number>();
  readonly label = input('Tiến độ');

  protected readonly percent = computed(() => {
    const total = this.total();
    return total > 0 ? Math.min(100, Math.round((this.done() / total) * 100)) : 0;
  });
  protected readonly text = computed(
    () => `${formatNumber(this.done())}/${formatNumber(this.total())}`,
  );
}
