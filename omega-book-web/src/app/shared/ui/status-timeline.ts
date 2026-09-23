import { ChangeDetectionStrategy, Component, input } from '@angular/core';

import { formatDate } from '../pipes/format';
import { StepState, TimelineStep } from '../utils/stock-text';

/**
 * Dòng trạng thái của một chứng từ (StatusTimeline của máy quầy): bước đã qua có dấu tích và thời
 * điểm, bước hiện tại tô màu nhấn, bước chưa tới mờ; kết thúc bằng huỷ (đỏ) hoặc đóng (xám).
 */
@Component({
  selector: 'ob-status-timeline',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ol class="ob-timeline" data-testid="status-timeline" aria-label="Trạng thái chứng từ">
      @for (step of steps(); track $index) {
        <li
          [class]="'ob-timeline-step ob-timeline-' + step.state"
          [attr.aria-current]="step.state === 'active' ? 'step' : null"
        >
          <span class="ob-timeline-dot" aria-hidden="true">
            @if (icon(step.state); as name) {
              <i [class]="'pi ' + name"></i>
            } @else {
              {{ $index + 1 }}
            }
          </span>
          <span class="ob-timeline-label">{{ step.label }}</span>
          @if (step.at) {
            <span class="ob-timeline-date">{{ date(step.at, 'datetime') }}</span>
          }
        </li>
      }
    </ol>
  `,
})
export class StatusTimeline {
  readonly steps = input.required<readonly TimelineStep[]>();
  protected readonly date = formatDate;

  protected icon(state: StepState): string | null {
    switch (state) {
      case 'done':
        return 'pi-check';
      case 'active':
        return 'pi-circle-fill';
      case 'stopped':
        return 'pi-times';
      case 'closed':
        return 'pi-ban';
      default:
        return null;
    }
  }
}
