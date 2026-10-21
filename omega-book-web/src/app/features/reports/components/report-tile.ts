import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import type { StatTone } from '../../../shared/ui/stat-card';
import { Tile, deltaCaption } from '../data/report-format';

/**
 * Ô số của thống kê (ReportTile của máy quầy): tên chỉ số, giá trị, dòng phụ, thay đổi so với kỳ
 * so sánh (mũi tên lên/xuống, xanh khi tốt lên, đỏ khi xấu đi; hàng trả tăng là xấu đi) và giá trị
 * kỳ so sánh.
 */
@Component({
  selector: 'ob-report-tile',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'ob-tile', role: 'group', '[attr.aria-label]': 'label()' },
  template: `
    <span class="ob-tile-head">
      <span class="ob-tile-label">{{ label() }}</span>
      @if (icon(); as name) {
        <span [class]="'ob-tile-icon ob-tile-icon-' + tone()" aria-hidden="true">
          <i class="pi {{ name }}"></i>
        </span>
      }
    </span>
    <span class="ob-tile-value" [attr.data-testid]="testId()">{{ tile()?.value ?? '—' }}</span>
    @if (tile()?.detail) {
      <span class="ob-tile-detail" [attr.data-testid]="testId() ? testId() + '-detail' : null">{{
        tile()?.detail
      }}</span>
    }
    @if (tile()?.delta; as delta) {
      <span class="ob-tile-delta">
        @if (delta.changeText) {
          <span
            class="ob-delta"
            [class.ob-delta-better]="delta.better === true"
            [class.ob-delta-worse]="delta.better === false"
            [attr.aria-label]="deltaLabel()"
          >
            <i class="pi {{ arrow() }}" aria-hidden="true"></i>
            {{ delta.changeText }}
          </span>
        }
        <span class="ob-muted">{{ caption() }}</span>
      </span>
    }
  `,
})
export class ReportTile {
  readonly label = input.required<string>();
  readonly tile = input<Tile | null | undefined>(null);
  readonly testId = input<string | null>(null);
  /** Biểu tượng PrimeIcons trong ô màu (`pi-wallet`), như `ob-stat-card`. */
  readonly icon = input<string | null>(null);
  readonly tone = input<StatTone>('accent');

  protected readonly caption = computed(() => {
    const delta = this.tile()?.delta;
    return delta ? deltaCaption(delta) : '';
  });

  protected readonly arrow = computed(() => {
    switch (this.tile()?.delta?.direction) {
      case 'UP':
        return 'pi-arrow-up';
      case 'DOWN':
        return 'pi-arrow-down';
      default:
        return 'pi-minus';
    }
  });

  protected readonly deltaLabel = computed(() => {
    const delta = this.tile()?.delta;
    if (!delta) {
      return null;
    }
    const tone = delta.better === true ? ', tốt lên' : delta.better === false ? ', xấu đi' : '';
    return `Thay đổi ${delta.changeText}${tone}`;
  });
}
