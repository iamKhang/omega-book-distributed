import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * Thanh lưu của trang sửa nhiều mục (Cài đặt, Vai trò, Công ty): trạng thái bên trái (dấu tích "Đã
 * lưu" hoặc chấm vàng "N thay đổi chưa lưu", viền vàng khi `dirty`), nút chiếu vào bên phải (nút phụ
 * trước, nút chính "Lưu" cuối). Mặc định dính đáy vùng nội dung; `inline` cho chân của một khối.
 */
@Component({
  selector: 'ob-save-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    class: 'ob-save-bar',
    '[class.ob-save-bar-sticky]': '!inline()',
    '[class.ob-save-bar-inline]': 'inline()',
    '[class.ob-save-bar-dirty]': 'dirty()',
  },
  template: `
    <span class="ob-save-bar-status">
      <i class="pi {{ dirty() ? 'pi-circle-fill' : 'pi-check-circle' }}" aria-hidden="true"></i>
      <span [attr.data-testid]="statusTestId()" [attr.aria-live]="live() ? 'polite' : null">{{
        status()
      }}</span>
    </span>
    <ng-content />
  `,
})
export class SaveBar {
  /** Có thay đổi chưa lưu. */
  readonly dirty = input(false);
  /** Chữ trạng thái ("Đã lưu", "2 thay đổi chưa lưu"). */
  readonly status = input.required<string>();
  readonly statusTestId = input<string | null>(null);
  /** Trong khối (không dính đáy, không nổi). */
  readonly inline = input(false);
  /** Đọc lại chữ trạng thái khi đổi (`aria-live="polite"`). */
  readonly live = input(false);
}
