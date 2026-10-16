import { ChangeDetectionStrategy, Component, input } from '@angular/core';

let nextId = 0;

/**
 * Một khối thẻ của trang: tiêu đề (h2, hoặc h3 với `level="3"`), dòng phụ, nút bên phải, thân và
 * chân. Nội dung chiếu vào: `[actions]` (nút ở đầu khối), mặc định (thân), `[footer]` (chân, canh
 * phải, nền nhạt: nút Lưu / Huỷ). `flush` bỏ lề thân để bảng chạm hai mép thẻ.
 *
 * ```html
 * <ob-section title="Thông tin" subtitle="..."><button actions ...></button> ... </ob-section>
 * ```
 */
@Component({
  selector: 'ob-section',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <section
      class="ob-card ob-section"
      [attr.aria-labelledby]="title() ? id : null"
      [attr.data-testid]="testId()"
    >
      @if (title()) {
        <header class="ob-section-head">
          <div class="ob-section-heading">
            @if (level() === 3) {
              <h3 class="ob-section-name" [id]="id">{{ title() }}</h3>
            } @else {
              <h2 class="ob-section-name" [id]="id">{{ title() }}</h2>
            }
            @if (subtitle()) {
              <p class="ob-section-sub">{{ subtitle() }}</p>
            }
          </div>
          <div class="ob-section-actions"><ng-content select="[actions]" /></div>
        </header>
      }
      <div class="ob-section-body" [class.ob-section-flush]="flush()">
        <ng-content />
      </div>
      <footer class="ob-section-foot"><ng-content select="[footer]" /></footer>
    </section>
  `,
})
export class Section {
  readonly title = input<string | null>(null);
  readonly subtitle = input<string | null>(null);
  readonly level = input<2 | 3>(2);
  readonly flush = input(false);
  readonly testId = input<string | null>(null);
  protected readonly id = `ob-section-${++nextId}`;
}
