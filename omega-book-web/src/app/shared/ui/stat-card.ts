import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { formatNumber } from '../pipes/format';

export type StatTone = 'accent' | 'success' | 'warn' | 'danger' | 'info' | 'neutral';

/**
 * Thay đổi đã tính sẵn (thống kê): chữ của viên ("+12,5%"), hướng mũi tên, tốt lên / xấu đi (`null`:
 * không tô màu) và dòng phụ ("Kỳ so sánh: ...").
 */
export interface StatTrend {
  readonly text: string;
  readonly direction: 'UP' | 'DOWN' | 'FLAT' | null;
  readonly better: boolean | null;
  readonly caption: string;
}

/**
 * Ô chỉ số (KPI) của trang chủ, thống kê, đầu danh sách: nhãn, biểu tượng trong ô màu, số lớn
 * (chữ số dạng bảng), viên thay đổi (+12,5% xanh / −3% đỏ; `lowerIsBetter` thì ngược lại) và dòng
 * phụ. Đang tải thì số là "…" trên nền nhấp nháy. Thêm `data-testid` trên thẻ `ob-stat-card`; số ở
 * phần tử `.ob-tile-value` (`valueTestId` đặt `data-testid` lên chính ô số, dòng `detail` thêm
 * `-detail`). Thay đổi tính sẵn ở máy chủ (thống kê) truyền bằng `trend` thay cho `delta`.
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
          <span [class]="'ob-icon-box ob-icon-box-' + tone()" aria-hidden="true">
            <i class="pi {{ name }}"></i>
          </span>
        }
      </div>
      <span
        class="ob-tile-value"
        [class.ob-tile-loading]="loading()"
        [attr.data-testid]="valueTestId()"
        >{{ loading() ? '…' : value() }}</span
      >
      @if (detail()) {
        <span
          class="ob-tile-detail"
          [attr.data-testid]="valueTestId() ? valueTestId() + '-detail' : null"
          >{{ detail() }}</span
        >
      }
      <span class="ob-tile-delta">
        @if (trend(); as t) {
          @if (t.text) {
            <span
              class="ob-delta"
              [class.ob-delta-better]="t.better === true"
              [class.ob-delta-worse]="t.better === false"
              [attr.aria-label]="trendLabel()"
            >
              <i class="pi {{ arrow() }}" aria-hidden="true"></i>
              {{ t.text }}
            </span>
          }
          <span class="ob-muted">{{ t.caption }}</span>
        } @else if (!loading() && delta() !== null) {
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
  /** Dòng phụ dưới số (vd. "Doanh thu gồm VAT ..."). */
  readonly detail = input<string | null | undefined>(null);
  /** `data-testid` của ô số (e2e đọc số). */
  readonly valueTestId = input<string | null>(null);
  /** Thay đổi tính sẵn; có thì không dùng `delta` / `lowerIsBetter`. */
  readonly trend = input<StatTrend | null | undefined>(null);

  protected readonly better = computed(() => {
    const d = this.delta() ?? 0;
    return this.lowerIsBetter() ? d < 0 : d > 0;
  });
  protected readonly worse = computed(() => {
    const d = this.delta() ?? 0;
    return this.lowerIsBetter() ? d > 0 : d < 0;
  });
  protected readonly arrow = computed(() => {
    const trend = this.trend();
    if (trend) {
      return trend.direction === 'UP'
        ? 'pi-arrow-up'
        : trend.direction === 'DOWN'
          ? 'pi-arrow-down'
          : 'pi-minus';
    }
    const d = this.delta() ?? 0;
    return d > 0 ? 'pi-arrow-up' : d < 0 ? 'pi-arrow-down' : 'pi-minus';
  });
  protected readonly trendLabel = computed(() => {
    const trend = this.trend();
    if (!trend) {
      return null;
    }
    const tone = trend.better === true ? ', tốt lên' : trend.better === false ? ', xấu đi' : '';
    return `Thay đổi ${trend.text}${tone}`;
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
