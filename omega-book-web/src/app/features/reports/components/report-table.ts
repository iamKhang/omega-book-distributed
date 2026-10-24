import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';

import { ReportColumn, SortState, display, numeric, visibleColumns } from '../data/report-columns';

/**
 * Bảng số liệu thống kê (ReportTable của máy quầy): cột giá vốn/lợi nhuận ẩn hẳn khi không có
 * quyền, cột kỳ so sánh ẩn khi không so sánh, bấm tên cột để sắp (tăng, giảm, bỏ sắp), dòng tổng
 * luôn ở cuối và in đậm, dòng mở được (bấm hoặc Enter) khi có `open`.
 *
 * Thứ tự sắp nằm ở store (`sort` / `sortChange`) để file Excel ghi đúng thứ tự đang xem; các dòng
 * truyền vào đã sắp sẵn.
 */
@Component({
  selector: 'ob-report-table',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="ob-report-scroll" [style.max-height]="maxHeight()">
      <table class="ob-report-table" [attr.aria-label]="label()" [attr.data-testid]="testId()">
        <thead>
          <tr>
            @for (column of shown(); track column.name) {
              <th
                scope="col"
                [class.ob-num]="isNumeric(column)"
                [attr.aria-sort]="ariaSort(column)"
              >
                <button type="button" class="ob-sort" (click)="toggle(column)">
                  {{ column.name }}
                  <i class="pi {{ sortIcon(column) }}" aria-hidden="true"></i>
                </button>
              </th>
            }
          </tr>
        </thead>
        <tbody>
          @for (row of rows(); track $index) {
            <tr
              [class.ob-list-row]="openable()"
              [attr.tabindex]="openable() ? 0 : null"
              (click)="openRow(row)"
              (keydown.enter)="openRow(row)"
            >
              @for (column of shown(); track column.name) {
                <td [class.ob-num]="isNumeric(column)">{{ cell(column, row) }}</td>
              }
            </tr>
          } @empty {
            <tr>
              <td class="ob-report-placeholder" [attr.colspan]="shown().length">
                {{ placeholder() }}
              </td>
            </tr>
          }
        </tbody>
        @if (total(); as t) {
          @if (rows().length > 0) {
            <tfoot>
              <tr class="ob-report-total">
                @for (column of shown(); track column.name) {
                  <td [class.ob-num]="isNumeric(column)">{{ cell(column, t) }}</td>
                }
              </tr>
            </tfoot>
          }
        }
      </table>
    </div>
  `,
  styles: `
    .ob-report-scroll {
      overflow: auto;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface);
      box-shadow: var(--ob-shadow-xs);
    }
    .ob-report-table {
      width: 100%;
      border-collapse: collapse;
      font-size: var(--ob-text-sm);
      font-variant-numeric: tabular-nums;
    }
    .ob-report-table th {
      position: sticky;
      top: 0;
      z-index: 1;
      padding: 0;
      border-bottom: 1px solid var(--ob-border);
      background: var(--ob-surface-muted);
      text-align: left;
      vertical-align: bottom;
    }
    .ob-report-table td {
      padding: 0.6rem 0.75rem;
      border-bottom: 1px solid var(--ob-border);
    }
    .ob-report-table tbody tr:last-child td {
      border-bottom: 0;
    }
    .ob-report-table th.ob-num .ob-sort {
      justify-content: flex-end;
    }
    .ob-report-table tbody tr:hover {
      background: var(--ob-hover);
    }
    .ob-sort {
      display: flex;
      width: 100%;
      align-items: center;
      gap: 0.3rem;
      padding: 0.6rem 0.75rem;
      border: 0;
      background: transparent;
      color: var(--ob-text-secondary);
      font: inherit;
      font-size: var(--ob-text-xs);
      font-weight: 600;
      text-align: inherit;
      cursor: pointer;
    }
    .ob-sort:focus-visible {
      outline: 2px solid var(--ob-focus);
      outline-offset: -2px;
    }
    .ob-sort .pi {
      font-size: 0.65rem;
    }
    .ob-sort-idle {
      opacity: 0.35;
    }
    .ob-report-total td {
      position: sticky;
      bottom: 0;
      border-top: 2px solid var(--ob-border);
      border-bottom: 0;
      background: var(--ob-surface-muted);
      font-weight: 700;
    }
    .ob-report-table .ob-report-placeholder {
      padding: 1.5rem 0.6rem;
      color: var(--ob-text-secondary);
      text-align: center;
    }
  `,
})
export class ReportTable<T> {
  /** Mọi cột của bảng; cột không được xem bị lọc theo `profit` / `compare`. */
  readonly columns = input.required<readonly ReportColumn<T>[]>();
  readonly rows = input.required<readonly T[]>();
  readonly total = input<T | null>(null);
  readonly profit = input(false);
  readonly compare = input(false);
  readonly sort = input<SortState | null>(null);
  readonly placeholder = input('Không có số liệu trong kỳ');
  readonly label = input<string | null>(null);
  readonly testId = input<string | null>(null);
  readonly openable = input(false);
  readonly maxHeight = input<string | null>(null);

  readonly sortChange = output<SortState | null>();
  readonly open = output<T>();

  protected readonly shown = computed(() =>
    visibleColumns(this.columns(), this.profit(), this.compare()),
  );

  protected isNumeric(column: ReportColumn<T>): boolean {
    return numeric(column.kind);
  }

  protected cell(column: ReportColumn<T>, row: T): string {
    return display(column, row);
  }

  protected ariaSort(column: ReportColumn<T>): string | null {
    const sort = this.sort();
    if (!sort || sort.column !== column.name) {
      return null;
    }
    return sort.order === 'asc' ? 'ascending' : 'descending';
  }

  protected sortIcon(column: ReportColumn<T>): string {
    const sort = this.sort();
    if (!sort || sort.column !== column.name) {
      return 'pi-sort-alt ob-sort-idle';
    }
    return sort.order === 'asc' ? 'pi-sort-amount-up-alt' : 'pi-sort-amount-down';
  }

  /** Bấm lần đầu: tăng dần (cột số: giảm dần); lần hai: đảo chiều; lần ba: bỏ sắp. */
  protected toggle(column: ReportColumn<T>): void {
    const sort = this.sort();
    const first: SortState['order'] = numeric(column.kind) ? 'desc' : 'asc';
    if (!sort || sort.column !== column.name) {
      this.sortChange.emit({ column: column.name, order: first });
    } else if (sort.order === first) {
      this.sortChange.emit({ column: column.name, order: first === 'asc' ? 'desc' : 'asc' });
    } else {
      this.sortChange.emit(null);
    }
  }

  protected openRow(row: T): void {
    if (this.openable()) {
      this.open.emit(row);
    }
  }
}
