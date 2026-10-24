import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { StatCard, StatTone, StatTrend } from '../../../shared/ui/stat-card';
import { Tile, deltaCaption } from '../data/report-format';

/**
 * Ô số của thống kê (ReportTile của máy quầy): chuyển `Tile` (giá trị, dòng phụ, thay đổi so với
 * kỳ so sánh đã tính sẵn: xanh khi tốt lên, đỏ khi xấu đi) sang ô chỉ số chung `ob-stat-card`.
 * Không có giao diện riêng.
 */
@Component({
  selector: 'ob-report-tile',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatCard],
  host: { class: 'block', role: 'group', '[attr.aria-label]': 'label()' },
  template: `
    <ob-stat-card
      class="h-full"
      [label]="label()"
      [value]="tile()?.value ?? '—'"
      [detail]="tile()?.detail"
      [trend]="trend()"
      [valueTestId]="testId()"
      [icon]="icon()"
      [tone]="tone()"
    />
  `,
})
export class ReportTile {
  readonly label = input.required<string>();
  readonly tile = input<Tile | null | undefined>(null);
  readonly testId = input<string | null>(null);
  /** Biểu tượng PrimeIcons trong ô màu (`pi-wallet`), như `ob-stat-card`. */
  readonly icon = input<string | null>(null);
  readonly tone = input<StatTone>('accent');

  protected readonly trend = computed<StatTrend | null>(() => {
    const delta = this.tile()?.delta;
    return delta
      ? {
          text: delta.changeText,
          direction: delta.direction,
          better: delta.better,
          caption: deltaCaption(delta),
        }
      : null;
  });
}
