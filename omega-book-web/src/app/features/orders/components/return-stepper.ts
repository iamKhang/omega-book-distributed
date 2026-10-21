import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

/** Một bước của trình lập đơn: số, tên, gợi ý ngắn. */
export interface WizardStep {
  readonly index: number;
  readonly name: string;
  readonly hint: string;
}

/**
 * Thanh bước của Tạo đơn đổi trả: số trong vòng tròn (dấu tích khi đã qua), tên và gợi ý, đường nối
 * giữa các bước. Bấm một bước đã tới được thì `go` phát số bước.
 */
@Component({
  selector: 'ob-return-stepper',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <ol class="ob-stepper" aria-label="Các bước tạo đơn">
      @for (item of steps(); track item.index) {
        <li
          [class.ob-stepper-active]="!finished() && step() === item.index"
          [class.ob-stepper-done]="finished() || item.index < step()"
        >
          <button
            type="button"
            class="ob-stepper-btn"
            [disabled]="finished() || item.index > reachable() || locked()"
            [attr.aria-current]="step() === item.index ? 'step' : null"
            [attr.data-testid]="'return-step-' + item.index"
            (click)="go.emit(item.index)"
          >
            <span class="ob-stepper-dot" aria-hidden="true">
              @if (finished() || item.index < step()) {
                <i class="pi pi-check"></i>
              } @else {
                {{ item.index }}
              }
            </span>
            <span class="ob-stepper-text">
              <span class="ob-sr-only">Bước {{ item.index }}: </span>
              <span class="ob-stepper-name">{{ item.name }}</span>
              <span class="ob-stepper-hint" aria-hidden="true">{{ item.hint }}</span>
            </span>
          </button>
        </li>
      }
    </ol>
  `,
  styles: `
    /* Thanh bước: số trong vòng tròn, tên và gợi ý, đường nối xanh khi bước đã qua. */
    .ob-stepper {
      display: flex;
      gap: 0.5rem;
      margin: 0 0 1.25rem;
      padding: 0.625rem 0.75rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface);
      box-shadow: var(--ob-shadow-xs);
      list-style: none;
    }
    .ob-stepper > li {
      display: flex;
      flex: 1 1 0;
      align-items: center;
      gap: 0.5rem;
      min-width: 0;
    }
    .ob-stepper > li:not(:last-child)::after {
      content: '';
      flex: 1;
      min-width: 1rem;
      height: 2px;
      border-radius: 2px;
      background: var(--ob-border);
    }
    .ob-stepper > li.ob-stepper-done::after {
      background: var(--ob-success);
    }
    .ob-stepper-btn {
      display: flex;
      align-items: center;
      gap: 0.625rem;
      min-width: 0;
      padding: 0.375rem 0.5rem;
      border: 0;
      border-radius: var(--ob-radius-md);
      background: transparent;
      color: var(--ob-text-secondary);
      font: inherit;
      text-align: left;
      cursor: pointer;
      transition: background-color var(--ob-duration-fast) var(--ob-ease);
    }
    .ob-stepper-btn:hover:not(:disabled) {
      background: var(--ob-hover);
    }
    .ob-stepper-btn:disabled {
      cursor: default;
    }
    .ob-stepper-dot {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 2rem;
      height: 2rem;
      border: 2px solid var(--ob-border-strong);
      border-radius: var(--ob-radius-full);
      background: var(--ob-surface);
      font-size: var(--ob-text-sm);
      font-weight: 650;
    }
    .ob-stepper-text {
      display: flex;
      flex-direction: column;
      min-width: 0;
      line-height: 1.3;
    }
    .ob-stepper-name {
      color: var(--ob-text-primary);
      font-weight: 600;
    }
    .ob-stepper-hint {
      overflow: hidden;
      font-size: var(--ob-text-xs);
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .ob-stepper-active .ob-stepper-dot {
      border-color: var(--ob-accent);
      background: var(--ob-accent);
      box-shadow: 0 0 0 4px var(--ob-accent-soft);
      color: var(--ob-accent-text);
    }
    .ob-stepper-active .ob-stepper-name {
      color: var(--ob-accent);
    }
    .ob-stepper-done .ob-stepper-dot {
      border-color: var(--ob-success);
      background: var(--ob-success-soft);
      color: var(--ob-success);
    }
    @media (max-width: 64rem) {
      .ob-stepper-hint {
        display: none;
      }
    }
  `,
})
export class ReturnStepper {
  readonly steps = input.required<readonly WizardStep[]>();
  /** Bước đang mở. */
  readonly step = input.required<number>();
  /** Bước xa nhất bấm tới được. */
  readonly reachable = input.required<number>();
  /** Đơn đã lập: mọi bước tích xanh, không bấm được. */
  readonly finished = input(false);
  /** Đang gửi đơn: khoá các bước. */
  readonly locked = input(false);
  readonly go = output<number>();
}
