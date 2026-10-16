import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import type { Tone } from '../utils/tone';

/** Giọng màu của nhãn: `Tone` (severity của p-tag) hoặc `neutral`. */
export type BadgeTone = Tone | 'neutral' | 'accent';

/** Lớp CSS của một giọng màu: `ob-badge-success`...; `undefined` (màu nhấn) thì chuỗi rỗng. */
export function badgeClass(tone: BadgeTone): string {
  switch (tone) {
    case 'success':
    case 'info':
    case 'warn':
    case 'danger':
    case 'contrast':
    case 'neutral':
      return `ob-badge-${tone}`;
    case 'secondary':
      return 'ob-badge-neutral';
    default:
      return '';
  }
}

/**
 * Nhãn trạng thái dạng viên mềm có chấm màu (cùng giọng với p-tag: `success` hoàn tất, `info` đang
 * xử lí, `warn` chờ / cần chú ý, `danger` huỷ / lỗi, `secondary`/`neutral` nháp / đã đóng, không
 * có = màu nhấn). Dùng cho chỗ mới; p-tag cũ cũng đã cùng kiểu.
 */
@Component({
  selector: 'ob-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span [class]="'ob-badge ' + toneClass()">
      @if (icon(); as name) {
        <i class="pi {{ name }} text-[0.7rem]" aria-hidden="true"></i>
      } @else if (dot()) {
        <span class="ob-badge-dot" aria-hidden="true"></span>
      }
      {{ label() }}<ng-content />
    </span>
  `,
})
export class Badge {
  readonly label = input('');
  readonly tone = input<BadgeTone>(undefined);
  readonly dot = input(true);
  readonly icon = input<string | null>(null);
  protected readonly toneClass = computed(() => badgeClass(this.tone()));
}
