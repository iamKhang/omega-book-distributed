import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * Tiêu đề trang (h1) và vùng nút bên phải. Nội dung chiếu vào:
 * - mặc định: nút thao tác (nút chính đặt cuối, nút phụ `severity="secondary"` / `[outlined]`);
 * - `[badges]`: nhãn cạnh tiêu đề (trạng thái, số lượng);
 * - `[tabs]`: thanh thẻ / bộ chọn dưới tiêu đề.
 * `eyebrow` là dòng nhỏ phía trên tiêu đề (nhóm màn hình), `icon` là biểu tượng PrimeIcons
 * (`pi-box`) trong ô màu nhấn bên trái.
 */
@Component({
  selector: 'ob-page-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <header class="ob-page-header">
      <div class="ob-page-header-main">
        @if (icon(); as name) {
          <span class="ob-page-header-icon" aria-hidden="true"><i class="pi {{ name }}"></i></span>
        }
        <div class="ob-page-header-text">
          @if (eyebrow(); as text) {
            <p class="ob-page-eyebrow">{{ text }}</p>
          }
          <div class="ob-page-title-row">
            <h1 class="ob-page-title">{{ title() }}</h1>
            <ng-content select="[badges]" />
          </div>
          @if (subtitle()) {
            <p class="ob-page-subtitle">{{ subtitle() }}</p>
          }
        </div>
        <div class="ob-page-actions"><ng-content /></div>
      </div>
      <ng-content select="[tabs]" />
    </header>
  `,
})
export class PageHeader {
  readonly title = input.required<string>();
  readonly subtitle = input<string | null>(null);
  readonly eyebrow = input<string | null>(null);
  readonly icon = input<string | null>(null);
}
