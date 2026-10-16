import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { formatNumber } from '../pipes/format';

export type StatTone = 'accent' | 'success' | 'warn' | 'danger' | 'info' | 'neutral';

/**
 * Ô chỉ số (KPI) của trang chủ, thống kê, đầu danh sách: nhãn, biểu tượng trong ô màu, số lớn
 * (chữ số dạng bảng), viên thay đổi (+12,5% xanh / −3% đỏ; `lowerIsBetter` thì ngược lại) và dòng
 * phụ. Đang tải thì số là "…" trên nền nhấp nháy. Thêm `data-testid` trên thẻ `ob-stat-card`; số ở
 * phần tử `.ob-tile-value`.
 */
@Component({
  selector: 'ob-stat-card',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <article class="ob-tile h-full" [attr.aria-busy]="loading()">
      <div class="ob-tile-head">
        <span class="ob-tile-label">{{ label() }}</span>
        @if (icon(); as name) {
          <span [class]="'ob-tile-icon ob-tile-icon-' + tone()" aria-hidden="true">
            <i class="pi {{ name }}"></i>
          </span>
        }
      </div>
      <span class="ob-tile-value" [class.ob-tile-loading]="loading()">{{
        loading() ? '…' : value()
      }}</span>
      <span class="ob-tile-delta">
        @if (!loading() && delta() !== null) {
          <span
            class="ob-delta"
            [class.ob-delta-better]="better()"
            [class.ob-delta-worse]="worse()"
          >
            <i class="pi {{ arrow() }}" aria-hidden="true"></i>
            {{ shownDelta() }}
          </span>
        }
        @if (caption()) {
          <span class="ob-muted">{{ caption() }}</span>
        }
      </span>
      <ng-content />
    </article>
  `,
})
export class StatCard {
  readonly label = input.required<string>();
  readonly value = input('');
  readonly icon = input<string | null>(null);
  readonly tone = input<StatTone>('accent');
  readonly loading = input(false);
  /** % thay đổi so với kỳ trước (`null`: không so). */
  readonly delta = input<number | null>(null);
  /** Chữ của viên thay đổi; không có thì "+12,5%". */
  readonly deltaText = input<string | null>(null);
  readonly caption = input<string | null>(null);
  readonly lowerIsBetter = input(false);

  protected readonly better = computed(() => {
    const d = this.delta() ?? 0;
    return this.lowerIsBetter() ? d < 0 : d > 0;
  });
  protected readonly worse = computed(() => {
    const d = this.delta() ?? 0;
    return this.lowerIsBetter() ? d > 0 : d < 0;
  });
  protected readonly arrow = computed(() => {
    const d = this.delta() ?? 0;
    return d > 0 ? 'pi-arrow-up' : d < 0 ? 'pi-arrow-down' : 'pi-minus';
  });
  protected readonly shownDelta = computed(() => {
    const text = this.deltaText();
    const d = this.delta() ?? 0;
    if (text !== null) {
      return text;
    }
    return d === 0 ? '0%' : `${d > 0 ? '+' : '−'}${formatNumber(Math.abs(d))}%`;
  });
}
