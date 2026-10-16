import { ChangeDetectionStrategy, Component, booleanAttribute, input } from '@angular/core';

/**
 * Một ô của biểu mẫu: nhãn phía trên, ô nhập (chiếu vào), dòng gợi ý, dòng lỗi ngay dưới ô (id
 * `<inputId>-error`, `<inputId>-help` để ô nhập trỏ `aria-describedby`). Đặt trong `.ob-form-grid` (hai cột
 * trên màn hình rộng); `wide` chiếm cả hàng.
 *
 * ```html
 * <div class="ob-form-grid">
 *   <ob-field label="Tên thương hiệu" inputId="brand-name" [error]="errors()['name']" required>
 *     <input pInputText id="brand-name" aria-describedby="brand-name-error" ... />
 *   </ob-field>
 * </div>
 * ```
 */
@Component({
  selector: 'ob-field',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'ob-field', '[class.ob-span-full]': 'wide()' },
  template: `
    <label class="ob-label" [attr.for]="inputId()">
      {{ label() }}
      @if (required()) {
        <span class="ob-required" aria-hidden="true">*</span>
      }
    </label>
    <ng-content />
    @if (help()) {
      <small class="ob-help" [attr.id]="inputId() ? inputId() + '-help' : null">{{ help() }}</small>
    }
    @if (showError()) {
      <small
        class="ob-field-error"
        [attr.id]="inputId() ? inputId() + '-error' : null"
        aria-live="polite"
        >{{ error() }}</small
      >
    }
  `,
})
export class Field {
  readonly label = input.required<string>();
  /** id của ô nhập bên trong (nhãn trỏ tới). */
  readonly inputId = input<string | null>(null);
  readonly help = input<string | null>(null);
  readonly error = input<string | null | undefined>(null);
  readonly required = input(false, { transform: booleanAttribute });
  readonly wide = input(false, { transform: booleanAttribute });
  /** Giữ chỗ cho dòng lỗi (ô không nhảy khi lỗi hiện); `false` thì chỉ hiện khi có lỗi. */
  readonly reserveError = input(true);

  protected showError(): boolean {
    return this.reserveError() || !!this.error();
  }
}
