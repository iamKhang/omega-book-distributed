import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { ProgressSpinnerModule } from 'primeng/progressspinner';

/**
 * Đang tải (giữ chỗ cho nội dung không phải bảng: chi tiết, biểu đồ). Bảng / danh sách dùng
 * `ob-skeleton-rows` để người dùng thấy trước hình dạng nội dung.
 */
@Component({
  selector: 'ob-loading-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ProgressSpinnerModule],
  template: `
    <div class="ob-state" [class.ob-state-sm]="compact()" role="status" aria-live="polite">
      <p-progress-spinner strokeWidth="4" styleClass="!w-9 !h-9" ariaLabel="Đang tải" />
      <span class="ob-state-detail">{{ text() }}</span>
    </div>
  `,
})
export class LoadingState {
  readonly text = input('Đang tải...');
  readonly compact = input(false);
}

/** Không có dữ liệu: biểu tượng trong vòng tròn, tiêu đề, giải thích, nút (chiếu vào). */
@Component({
  selector: 'ob-empty-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="ob-state" [class.ob-state-sm]="compact()">
      <span class="ob-state-icon" aria-hidden="true"><i class="pi {{ icon() }}"></i></span>
      <strong class="ob-state-title">{{ title() }}</strong>
      @if (detail()) {
        <span class="ob-state-detail">{{ detail() }}</span>
      }
      <div class="ob-state-actions"><ng-content /></div>
    </div>
  `,
})
export class EmptyState {
  readonly title = input('Không có dữ liệu');
  readonly detail = input<string | null>(null);
  readonly icon = input('pi-inbox');
  /** Gọn (trong ngăn kéo, bảng nhỏ). */
  readonly compact = input(false);
}

/** Lỗi khi tải, có nút thử lại. */
@Component({
  selector: 'ob-error-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule],
  template: `
    <div class="ob-state" [class.ob-state-sm]="compact()" role="alert">
      <span class="ob-state-icon ob-state-icon-danger" aria-hidden="true">
        <i class="pi pi-exclamation-triangle"></i>
      </span>
      <strong class="ob-state-title">{{ title() }}</strong>
      @if (message()) {
        <span class="ob-state-detail">{{ message() }}</span>
      }
      <div class="ob-state-actions">
        <p-button
          label="Thử lại"
          icon="pi pi-refresh"
          severity="secondary"
          [outlined]="true"
          (onClick)="retry.emit()"
        />
      </div>
    </div>
  `,
})
export class ErrorState {
  readonly title = input('Không tải được dữ liệu');
  readonly message = input<string | null>(null);
  readonly compact = input(false);
  readonly retry = output();
}

/**
 * Dòng giả của bảng khi đang tải lần đầu (thay vòng xoay): `rows` dòng × `columns` cột, độ dài thanh
 * khác nhau cho tự nhiên. Có chữ ẩn `text` cho trình đọc màn hình.
 */
@Component({
  selector: 'ob-skeleton-rows',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <div role="status" aria-live="polite">
      <span class="ob-sr-only">{{ text() }}</span>
      <table class="ob-skeleton-table" aria-hidden="true">
        <thead>
          <tr>
            @for (col of cols(); track $index) {
              <th><span class="ob-skeleton w-16"></span></th>
            }
          </tr>
        </thead>
        <tbody>
          @for (row of lines(); track $index; let r = $index) {
            <tr>
              @for (col of cols(); track $index; let c = $index) {
                <td><span class="ob-skeleton" [class]="width(r, c)"></span></td>
              }
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class SkeletonRows {
  readonly rows = input(6);
  readonly columns = input(4);
  readonly text = input('Đang tải...');
  protected readonly lines = computed(() => Array.from({ length: this.rows() }));
  protected readonly cols = computed(() => Array.from({ length: this.columns() }));

  private static readonly WIDTHS = ['w-24', 'w-40', 'w-32', 'w-20', 'w-28', 'w-36'];

  protected width(row: number, col: number): string {
    const widths = SkeletonRows.WIDTHS;
    return 'ob-skeleton ' + widths[(row * 3 + col * 5) % widths.length];
  }
}
