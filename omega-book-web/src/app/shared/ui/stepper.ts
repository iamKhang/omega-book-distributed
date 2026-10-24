import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

/** Một bước của thanh bước: tên và gợi ý ngắn (ẩn trên màn hình hẹp). */
export interface StepperStep {
  readonly label: string;
  readonly hint?: string;
}

/**
 * Thanh bước của trình nhiều bước (Tạo đơn đổi trả, Nhập sản phẩm từ Excel): danh sách có thứ tự,
 * số trong vòng tròn (dấu tích khi đã qua), tên và gợi ý, đường nối xanh giữa các bước đã qua. Bước
 * hiện tại có `aria-current="step"`; trình đọc màn hình đọc "Bước 2: Tên".
 *
 * `interactive`: mỗi bước là nút; bấm một bước tới được (`<= reachable`) thì `go` phát chỉ số
 * (tính từ 0). `finished`: mọi bước tích xanh, không bấm được; `locked`: tạm khoá (đang gửi).
 */
@Component({
  selector: 'ob-stepper',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [NgTemplateOutlet],
  host: { class: 'block' },
  template: `
    <ol class="ob-stepper" [class.ob-stepper-flat]="flat()" [attr.aria-label]="label()">
      @for (item of steps(); track $index; let i = $index) {
        <li
          class="ob-stepper-item"
          [class.ob-stepper-active]="!finished() && i === current()"
          [class.ob-stepper-done]="finished() || i < current()"
        >
          @if (interactive()) {
            <button
              type="button"
              class="ob-stepper-step"
              [disabled]="finished() || i > reachable() || locked()"
              [attr.aria-current]="i === current() ? 'step' : null"
              [attr.data-testid]="testIdPrefix() ? testIdPrefix() + (i + 1) : null"
              (click)="go.emit(i)"
            >
              <ng-container *ngTemplateOutlet="body; context: { $implicit: item, i: i }" />
            </button>
          } @else {
            <span class="ob-stepper-step" [attr.aria-current]="i === current() ? 'step' : null">
              <ng-container *ngTemplateOutlet="body; context: { $implicit: item, i: i }" />
            </span>
          }
        </li>
      }
    </ol>
    <ng-template #body let-item let-i="i">
      <span class="ob-stepper-dot" aria-hidden="true">
        @if (finished() || i < current()) {
          <i class="pi pi-check"></i>
        } @else {
          {{ i + 1 }}
        }
      </span>
      <span class="ob-stepper-text">
        <span class="ob-sr-only">Bước {{ i + 1 }}: </span>
        <span class="ob-stepper-name">{{ item.label }}</span>
        @if (item.hint) {
          <span class="ob-stepper-hint" aria-hidden="true">{{ item.hint }}</span>
        }
      </span>
    </ng-template>
  `,
})
export class Stepper {
  readonly steps = input.required<readonly StepperStep[]>();
  /** Chỉ số bước đang mở (từ 0). */
  readonly current = input.required<number>();
  /** Nhãn của danh sách bước ("Các bước nhập"). */
  readonly label = input.required<string>();
  readonly interactive = input(false);
  /** Chỉ số bước xa nhất bấm tới được (`interactive`). */
  readonly reachable = input(0);
  readonly finished = input(false);
  readonly locked = input(false);
  /** Không khung (đặt trong hộp thoại). */
  readonly flat = input(false);
  /** `data-testid` của nút bước: tiền tố + số bước (từ 1), vd. `return-step-2`. */
  readonly testIdPrefix = input('');
  readonly go = output<number>();
}
