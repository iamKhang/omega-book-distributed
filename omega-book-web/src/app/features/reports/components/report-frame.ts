import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  input,
  output,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { ProgressBarModule } from 'primeng/progressbar';
import { TooltipModule } from 'primeng/tooltip';

import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import { PageHeader } from '../../../shared/ui/page-header';
import { ErrorState } from '../../../shared/ui/states';
import { ReportView } from '../data/report-kit';
import { ReportFilterBar } from './report-filter-bar';

/**
 * Khung chung của một màn hình thống kê (ReportPage của máy quầy): tiêu đề, Làm mới (Alt+Shift+R
 * thay cho F5 của máy quầy, trình duyệt giữ F5 để tải lại trang), Xuất Excel, thanh lọc kèm ô lọc
 * thêm (`[extras]`), thanh tiến trình, dòng trạng thái (phạm vi số liệu), thông báo kỳ không có số
 * liệu, trạng thái lỗi có Thử lại, nội dung số liệu.
 */
@Component({
  selector: 'ob-report-frame',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    ProgressBarModule,
    TooltipModule,
    ErrorState,
    PageHeader,
    ReportFilterBar,
  ],
  template: `
    <ob-page-header [title]="title()" [subtitle]="subtitle()">
      <p-button
        label="Làm mới"
        icon="pi pi-refresh"
        severity="secondary"
        [outlined]="true"
        pTooltip="Tải lại số liệu từ máy chủ (Alt+Shift+R)"
        tooltipPosition="bottom"
        data-testid="report-refresh"
        (onClick)="refresh.emit()"
      />
      <p-button
        label="Xuất Excel"
        icon="pi pi-file-excel"
        [disabled]="!canExport()"
        [loading]="kit().exporting()"
        data-testid="report-export"
        (onClick)="exportExcel.emit()"
      />
    </ob-page-header>

    <section class="ob-card mb-4 flex flex-col gap-2 p-3" aria-label="Bộ lọc thống kê">
      <ob-report-filter-bar [filters]="kit().filters" (changed)="changed.emit()">
        <ng-content select="[extras]" />
      </ob-report-filter-bar>
      <p
        class="min-h-5 text-sm"
        [class.ob-danger]="kit().status().error"
        [class.ob-muted]="!kit().status().error"
        role="status"
        aria-live="polite"
        data-testid="report-status"
      >
        {{ kit().status().text }}
      </p>
    </section>

    <div class="h-1" aria-hidden="true">
      @if (kit().loading()) {
        <p-progressbar mode="indeterminate" styleClass="!h-1" />
      }
    </div>

    @if (kit().failure(); as failure) {
      <ob-error-state title="Không tải được số liệu" [message]="failure" (retry)="refresh.emit()" />
    } @else if (kit().hasData()) {
      @if (empty(); as message) {
        <div class="ob-callout mb-4" role="note" data-testid="report-empty">
          <i class="pi pi-info-circle ob-accent mt-0.5" aria-hidden="true"></i>
          <span>{{ message }}</span>
        </div>
      }
      <div class="flex flex-col gap-4" [attr.aria-busy]="kit().loading()">
        <ng-content />
      </div>
    }
  `,
})
export class ReportFrame {
  readonly kit = input.required<ReportView>();
  readonly title = input.required<string>();
  readonly subtitle = input<string | null>(null);
  /** Thông báo kỳ không có số liệu, `null` nếu có. */
  readonly empty = input<string | null>(null);
  /** Xuất được (mặc định: có số liệu, không đang tải). */
  readonly exportable = input<boolean | null>(null);

  readonly refresh = output();
  readonly changed = output();
  readonly exportExcel = output();

  constructor() {
    inject(HotkeyService).bind('list.refresh', () => this.refresh.emit(), inject(DestroyRef));
  }

  protected canExport(): boolean {
    const override = this.exportable();
    return override ?? this.kit().canExport();
  }
}
