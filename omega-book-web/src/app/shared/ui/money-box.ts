import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { formatMoney } from '../pipes/format';
import type { Headline, Tone } from '../utils/tone';

/**
 * Khối số tiền lớn của chi tiết (OrderParts.money, StockParts.total của máy quầy): hoàn cho khách,
 * khách trả thêm, tổng tiền đơn đặt hàng, còn phải trả nhà cung cấp... Dùng `headline` hoặc ba ô
 * label / value / caption.
 */
@Component({
  selector: 'ob-money-box',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <div [class]="'ob-money ' + toneClass()" [attr.data-testid]="testId()">
      <span class="ob-money-label" data-testid="money-label">{{ shownLabel() }}</span>
      <span class="ob-money-value" data-testid="money-value">{{ shownValue() }}</span>
      @if (shownCaption()) {
        <span class="ob-money-caption">{{ shownCaption() }}</span>
      }
    </div>
  `,
})
export class MoneyBox {
  readonly headline = input<Headline | null>(null);
  readonly label = input('');
  readonly value = input('');
  readonly caption = input<string | null>(null);
  readonly tone = input<Tone>(undefined);
  readonly testId = input<string | null>(null);

  protected readonly shownLabel = computed(() => this.headline()?.label ?? this.label());
  protected readonly shownValue = computed(() => {
    const headline = this.headline();
    return headline ? formatMoney(headline.amount) : this.value();
  });
  protected readonly shownCaption = computed(() => this.headline()?.caption ?? this.caption());
  protected readonly toneClass = computed(() => {
    const tone = this.headline() ? this.headline()!.tone : this.tone();
    return tone === 'success' || tone === 'warn' || tone === 'danger' ? `ob-money-${tone}` : '';
  });
}

/** Bảng hai cột nhãn – số tiền (canh phải), như OrderParts.breakdown. */
@Component({
  selector: 'ob-breakdown',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dl class="ob-breakdown">
      @for (row of rows(); track row[0]) {
        <dt>{{ row[0] }}</dt>
        <dd>{{ row[1] }}</dd>
      }
    </dl>
  `,
})
export class Breakdown {
  readonly rows = input.required<readonly (readonly [string, string])[]>();
}
