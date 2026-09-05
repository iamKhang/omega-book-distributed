import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Tiêu đề trang và vùng nút bên phải. */
@Component({
  selector: 'ob-page-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="mb-4 flex flex-wrap items-center gap-3">
      <div class="min-w-0 grow">
        <h1 class="text-xl font-semibold">{{ title() }}</h1>
        @if (subtitle()) {
          <p class="ob-muted text-sm">{{ subtitle() }}</p>
        }
      </div>
      <ng-content />
    </header>
  `,
})
export class PageHeader {
  readonly title = input.required<string>();
  readonly subtitle = input<string | null>(null);
}
