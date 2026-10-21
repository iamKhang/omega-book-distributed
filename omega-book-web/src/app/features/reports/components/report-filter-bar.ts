import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { SelectModule } from 'primeng/select';

import type { ReportCompare } from '../../../core/api/model';
import { COMPARES, PERIODS, ReportPeriod } from '../data/report-format';
import { ReportFilters } from '../data/report-query';

/**
 * Thanh lọc chung của thống kê (ReportFilterBar của máy quầy): cửa hàng, kỳ chọn nhanh hoặc hai
 * ngày (sửa ngày thì chuyển sang "Tùy chọn"), kỳ so sánh (báo cáo có so sánh), ô lọc thêm của từng
 * báo cáo (nội dung chiếu vào). Mỗi lần đổi phát `changed` để trang tải lại.
 */
@Component({
  selector: 'ob-report-filter-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, SelectModule],
  template: `
    <div class="ob-rf">
      <div class="flex flex-col gap-1">
        <label class="ob-label" for="report-store">Cửa hàng</label>
        <p-select
          inputId="report-store"
          ariaLabel="Cửa hàng"
          styleClass="min-w-56"
          [options]="stores()"
          optionLabel="label"
          optionValue="value"
          [ngModel]="filters().storeId()"
          (ngModelChange)="setStore($event)"
          data-testid="report-store"
        />
      </div>
      <div class="flex flex-col gap-1">
        <span class="ob-label" id="report-period-label">Kỳ thống kê</span>
        <div class="ob-period" role="group" aria-labelledby="report-period-label">
          @for (p of periods; track p.value) {
            <button
              type="button"
              class="ob-period-button"
              [class.ob-period-active]="filters().period() === p.value"
              [attr.aria-pressed]="filters().period() === p.value"
              (click)="setPeriod(p.value)"
            >
              {{ p.label }}
            </button>
          }
        </div>
      </div>
      <div class="ob-rf-dates">
        <label class="flex flex-col gap-1">
          <span class="ob-label">Từ ngày</span>
          <input
            type="date"
            class="p-inputtext"
            aria-label="Từ ngày"
            data-testid="report-from"
            [value]="filters().from() ?? ''"
            (change)="setFrom($event)"
          />
        </label>
        <label class="flex flex-col gap-1">
          <span class="ob-label">Đến ngày</span>
          <input
            type="date"
            class="p-inputtext"
            aria-label="Đến ngày"
            data-testid="report-to"
            [value]="filters().to() ?? ''"
            (change)="setTo($event)"
          />
        </label>
      </div>
      @if (filters().withCompare) {
        <div class="flex flex-col gap-1">
          <label class="ob-label" for="report-compare">So sánh</label>
          <p-select
            inputId="report-compare"
            ariaLabel="So sánh"
            [options]="compares"
            optionLabel="label"
            optionValue="value"
            [ngModel]="filters().compare()"
            (ngModelChange)="setCompare($event)"
            data-testid="report-compare"
          />
        </div>
      }
      <ng-content />
    </div>
  `,
  styles: `
    .ob-rf {
      display: flex;
      flex-wrap: wrap;
      align-items: flex-end;
      gap: 0.75rem 1rem;
    }
    .ob-rf-dates {
      display: flex;
      flex-wrap: wrap;
      align-items: flex-end;
      gap: 0.5rem;
    }
    .ob-period {
      gap: 2px;
      padding: 3px;
      border-color: var(--ob-border);
      background: var(--ob-surface-muted);
    }
    .ob-period-button {
      padding: 0.4rem 0.75rem;
      border: 0;
      border-radius: var(--ob-radius-sm);
      background: transparent;
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-sm);
      font-weight: 500;
      transition:
        background-color var(--ob-duration-fast) ease,
        color var(--ob-duration-fast) ease;
    }
    .ob-period-button:hover {
      background: var(--ob-hover);
      color: var(--ob-text-primary);
    }
    .ob-period-button.ob-period-active {
      background: var(--ob-surface);
      color: var(--ob-accent);
      font-weight: 650;
      box-shadow: var(--ob-shadow-sm);
    }
  `,
})
export class ReportFilterBar {
  readonly filters = input.required<ReportFilters>();
  readonly changed = output();

  protected readonly periods = PERIODS;
  protected readonly compares = [...COMPARES];
  protected readonly stores = computed(() => [...this.filters().stores()]);

  protected setStore(storeId: string | null): void {
    this.filters().storeId.set(storeId);
    this.changed.emit();
  }

  protected setPeriod(period: ReportPeriod): void {
    this.filters().setPeriod(period);
    this.changed.emit();
  }

  protected setFrom(event: Event): void {
    this.filters().setFrom((event.target as HTMLInputElement).value || null);
    this.changed.emit();
  }

  protected setTo(event: Event): void {
    this.filters().setTo((event.target as HTMLInputElement).value || null);
    this.changed.emit();
  }

  protected setCompare(compare: ReportCompare): void {
    this.filters().compare.set(compare);
    this.changed.emit();
  }
}
