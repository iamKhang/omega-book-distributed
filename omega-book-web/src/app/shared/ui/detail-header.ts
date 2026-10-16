import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * Đầu phần chi tiết (trong ngăn kéo p-drawer hoặc trang chi tiết): ảnh chữ hoặc biểu tượng, tên
 * (h3), dòng phụ, nhãn trạng thái (`[badges]`) và nút thao tác nhanh (mặc định). Thân chi tiết đặt
 * trong `<div class="ob-detail-body">`, mỗi nhóm một `<section>` với `h4.ob-section-title`; nút
 * chính đặt ở `<ng-template #footer>` của p-drawer (chân dính đáy).
 */
@Component({
  selector: 'ob-detail-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <div class="ob-detail-header">
      @if (avatar(); as text) {
        <span class="ob-avatar-lg" [class.ob-avatar-off]="muted()" aria-hidden="true">{{
          text
        }}</span>
      } @else if (icon(); as name) {
        <span class="ob-detail-icon" aria-hidden="true"><i class="pi {{ name }}"></i></span>
      }
      <div class="ob-detail-heading">
        <h3 class="ob-detail-title" [attr.data-testid]="titleTestId()">{{ title() }}</h3>
        @if (subtitle()) {
          <p class="ob-detail-sub">{{ subtitle() }}</p>
        }
        <div class="ob-detail-badges"><ng-content select="[badges]" /></div>
      </div>
      <div class="ob-detail-actions"><ng-content /></div>
    </div>
  `,
})
export class DetailHeader {
  readonly title = input.required<string>();
  readonly subtitle = input<string | null>(null);
  /** Chữ viết tắt (initials) trong vòng tròn. */
  readonly avatar = input<string | null>(null);
  readonly icon = input<string | null>(null);
  /** Ảnh chữ nhạt (nhân viên đã nghỉ, mục đã ngừng). */
  readonly muted = input(false);
  readonly titleTestId = input<string | null>(null);
}
