import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TagModule } from 'primeng/tag';

import type { Tone } from '../../../shared/utils/tone';

/** Một thao tác của dòng thời gian: nhãn có màu, dòng phụ (lúc, ai), chi tiết. */
export interface EventItem {
  readonly label: string;
  readonly tone: Tone;
  readonly meta: string;
  readonly detail?: string | null;
}

/** Dòng thời gian các thao tác (PromoParts.timeline của máy quầy), mới nhất trước. */
@Component({
  selector: 'ob-event-list',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TagModule],
  template: `
    @if (events().length > 0) {
      <ol class="ob-events" [attr.data-testid]="testId()">
        @for (event of events(); track $index) {
          <li class="ob-event">
            <p-tag [value]="event.label" [severity]="event.tone" />
            <div class="min-w-0">
              <div class="ob-muted text-xs">{{ event.meta }}</div>
              @if (event.detail) {
                <div class="text-sm">{{ event.detail }}</div>
              }
            </div>
          </li>
        }
      </ol>
    } @else {
      <p class="ob-muted text-sm" [attr.data-testid]="testId()">{{ empty() }}</p>
    }
  `,
})
export class EventList {
  readonly events = input.required<readonly EventItem[]>();
  readonly empty = input('Chưa có thao tác nào');
  readonly testId = input<string | null>(null);
}
