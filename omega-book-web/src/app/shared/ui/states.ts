import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { ProgressSpinnerModule } from 'primeng/progressspinner';

/** Đang tải (giữ chỗ cho nội dung). */
@Component({
  selector: 'ob-loading-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ProgressSpinnerModule],
  template: `
    <div class="ob-state" role="status" aria-live="polite">
      <p-progress-spinner strokeWidth="4" styleClass="!w-10 !h-10" ariaLabel="Đang tải" />
      <span>{{ text() }}</span>
    </div>
  `,
})
export class LoadingState {
  readonly text = input('Đang tải...');
}

/** Không có dữ liệu. */
@Component({
  selector: 'ob-empty-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="ob-state">
      <i class="pi {{ icon() }} text-3xl" aria-hidden="true"></i>
      <strong>{{ title() }}</strong>
      @if (detail()) {
        <span class="ob-muted">{{ detail() }}</span>
      }
      <ng-content />
    </div>
  `,
})
export class EmptyState {
  readonly title = input('Không có dữ liệu');
  readonly detail = input<string | null>(null);
  readonly icon = input('pi-inbox');
}

/** Lỗi khi tải, có nút thử lại. */
@Component({
  selector: 'ob-error-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule],
  template: `
    <div class="ob-state" role="alert">
      <i class="pi pi-exclamation-triangle text-3xl ob-danger" aria-hidden="true"></i>
      <strong>{{ title() }}</strong>
      @if (message()) {
        <span class="ob-muted">{{ message() }}</span>
      }
      <p-button
        label="Thử lại"
        icon="pi pi-refresh"
        severity="secondary"
        (onClick)="retry.emit()"
      />
    </div>
  `,
})
export class ErrorState {
  readonly title = input('Không tải được dữ liệu');
  readonly message = input<string | null>(null);
  readonly retry = output();
}
