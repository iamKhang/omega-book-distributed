import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import { StocktakeControllerService } from '../../../core/api/endpoints/stocktake-controller/stocktake-controller.service';
import type { StocktakeDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { ScannerService } from '../../../core/scanner/scanner.service';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { ask } from '../../../shared/utils/ask';
import { integer } from '../../../shared/utils/inputs';
import { signed, signedClass } from '../../../shared/utils/stock-text';
import {
  COUNT_FILTERS,
  CountFilter,
  CountRow,
  countRequest,
  dirtyCount,
  find,
  increment,
  rowsOf,
  setCounted,
  setReason,
  summary,
  validateCounts,
  visible,
} from '../data/count-sheet';

/**
 * Bảng đếm của phiếu kiểm kê (CountSheetDialog của máy quầy): gõ hoặc quét mã rồi Enter để cộng 1,
 * hoặc ghi thẳng số đếm và nguyên nhân lệch; "Lưu số đếm" gửi các dòng đã sửa và giữ bảng mở để đếm
 * tiếp. Đóng khi còn dòng chưa lưu thì hỏi lại.
 */
@Component({
  selector: 'ob-count-sheet-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, SelectModule],
  styles: `
    .ob-count-top {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 1rem 1.5rem;
      padding: 1rem;
      border: 1px solid var(--ob-accent-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-accent-softer);
    }
    .ob-count-scan {
      display: flex;
      flex: 1 1 24rem;
      align-items: center;
      gap: 0.75rem;
    }
    .ob-count-scan-icon {
      color: var(--ob-accent);
      font-size: 1.5rem;
    }
    .ob-count-scan-input {
      flex: 1;
      min-width: 0;
      padding-block: 0.7rem;
      font-size: var(--ob-text-lg);
      font-weight: 500;
    }
    .ob-count-progress {
      display: flex;
      flex: 0 1 18rem;
      flex-direction: column;
      gap: 0.4rem;
    }
    .ob-count-track {
      height: 0.5rem;
      overflow: hidden;
      border-radius: var(--ob-radius-full);
      background: var(--ob-surface);
      box-shadow: inset 0 0 0 1px var(--ob-border);
    }
    .ob-count-track span {
      display: block;
      height: 100%;
      border-radius: inherit;
      background: var(--ob-success);
    }
    .ob-count-input {
      width: 5.5rem;
      font-weight: 600;
    }
  `,
  template: `
    <p-dialog
      [header]="header()"
      [visible]="!!stocktake()"
      (visibleChange)="$event ? null : close()"
      [modal]="true"
      [draggable]="false"
      [closeOnEscape]="false"
      [closable]="false"
      [style]="{ width: 'min(72rem, 98vw)' }"
    >
      @if (sheet(); as s) {
        <div
          class="flex flex-col gap-4"
          data-testid="count-sheet"
          role="group"
          tabindex="-1"
          (keydown.escape)="close()"
        >
          <div class="ob-count-top">
            <div class="ob-count-scan">
              <i class="pi pi-barcode ob-count-scan-icon" aria-hidden="true"></i>
              <input
                #scan
                pInputText
                id="count-scan"
                class="ob-count-scan-input"
                autocomplete="off"
                aria-label="Quét hoặc nhập mã sản phẩm"
                placeholder="Quét/nhập mã, Enter để +1"
                (keydown.enter)="$event.preventDefault(); scanTyped()"
              />
              <span class="ob-kbd" aria-hidden="true">Enter</span>
            </div>
            <div class="ob-count-progress">
              <strong data-testid="count-summary">{{ summaryText() }}</strong>
              <div class="ob-count-track" aria-hidden="true">
                <span [style.width.%]="progress()"></span>
              </div>
            </div>
          </div>
          <div class="flex flex-wrap items-start gap-3">
            <p-select
              appendTo="body"
              inputId="count-filter"
              ariaLabel="Hiện"
              [options]="filters"
              optionLabel="label"
              optionValue="value"
              [ngModel]="filter()"
              (ngModelChange)="filter.set($event)"
            />
            <p class="ob-note min-w-64 flex-1">
              <i class="pi pi-info-circle mr-1" aria-hidden="true"></i>
              Đếm thực tế rồi ghi vào cột Thực đếm (để trống: chưa đếm). Tồn hệ thống được chụp lúc
              lưu số đếm, nên cửa hàng vẫn bán được trong lúc kiểm. Dòng lệch cần ghi nguyên nhân
              trước khi cân bằng kho.
            </p>
          </div>
          <div class="ob-line-table-wrap">
            <table class="ob-line-table" data-testid="count-lines">
              <thead>
                <tr>
                  <th scope="col">Sản phẩm</th>
                  <th scope="col" class="ob-num">Tồn hệ thống</th>
                  <th scope="col" class="ob-num">Thực đếm</th>
                  <th scope="col" class="ob-num">Chênh lệch</th>
                  <th scope="col" class="ob-num">Giá trị lệch</th>
                  <th scope="col">Nguyên nhân</th>
                  <th scope="col">Người đếm</th>
                </tr>
              </thead>
              <tbody>
                @for (row of rows(); track row.line.productId; let i = $index) {
                  @if (show(row)) {
                    <tr
                      [class.ob-line-selected]="row.dirty"
                      [attr.data-testid]="'count-' + row.line.productId"
                    >
                      <td>
                        <span class="font-medium">{{ row.line.productName }}</span>
                        <span class="ob-mini-sub">{{ row.line.productId }}</span>
                      </td>
                      <td class="ob-num">
                        {{
                          row.line.systemQuantity !== undefined && row.line.systemQuantity !== null
                            ? number(row.line.systemQuantity)
                            : ''
                        }}
                      </td>
                      <td class="ob-num">
                        <input
                          pInputText
                          class="ob-cell-input ob-cell-edit ob-count-input"
                          inputmode="numeric"
                          autocomplete="off"
                          [attr.aria-label]="'Thực đếm ' + row.line.productId"
                          [value]="row.counted ?? ''"
                          (change)="count(i, $event)"
                        />
                      </td>
                      <td
                        [class]="
                          'ob-num ' + (row.dirty ? 'ob-muted' : signedClass(row.line.difference))
                        "
                      >
                        {{
                          row.dirty
                            ? 'chưa lưu'
                            : row.line.difference
                              ? signed(row.line.difference)
                              : ''
                        }}
                      </td>
                      <td class="ob-num">
                        {{
                          !row.dirty && row.line.differenceValue
                            ? money(row.line.differenceValue)
                            : ''
                        }}
                      </td>
                      <td>
                        <input
                          pInputText
                          class="ob-cell-input w-48 text-left"
                          autocomplete="off"
                          [attr.aria-label]="'Nguyên nhân ' + row.line.productId"
                          [value]="row.reason"
                          (change)="reason(i, $event)"
                        />
                      </td>
                      <td class="text-xs">
                        {{ row.line.countedByName ?? '' }}
                        {{ row.line.countedAt ? date(row.line.countedAt, 'datetime') : '' }}
                      </td>
                    </tr>
                  }
                }
              </tbody>
            </table>
          </div>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="count-error">{{ message }}</p>
          }
        </div>
      }
      <ng-template #footer>
        <p-button label="Đóng" severity="secondary" [text]="true" (onClick)="close()" />
        <p-button
          label="Lưu số đếm"
          icon="pi pi-save"
          data-testid="count-save"
          [loading]="saving()"
          (onClick)="save()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class CountSheetDialog {
  readonly stocktake = input<StocktakeDto | null>(null);
  readonly saved = output<StocktakeDto>();
  readonly closed = output<void>();

  private readonly api = inject(StocktakeControllerService);
  private readonly products = inject(ProductControllerService);
  private readonly notifier = inject(Notifier);
  private readonly confirmation = inject(ConfirmationService);
  private readonly scanInput = viewChild<ElementRef<HTMLInputElement>>('scan');

  protected readonly filters = COUNT_FILTERS;
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly signed = signed;
  protected readonly signedClass = signedClass;
  /** Phiếu đang đếm (bản máy chủ mới nhất sau mỗi lần lưu). */
  protected readonly sheet = signal<StocktakeDto | null>(null);
  protected readonly rows = signal<CountRow[]>([]);
  protected readonly filter = signal<CountFilter>('ALL');
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly summaryText = computed(() => {
    const sheet = this.sheet();
    return sheet ? summary(sheet, this.rows()) : '';
  });
  /** Phần trăm sản phẩm đã lưu số đếm (thanh tiến độ). */
  protected readonly progress = computed(() => {
    const sheet = this.sheet();
    return sheet && sheet.lineCount > 0
      ? Math.round((sheet.countedCount / sheet.lineCount) * 100)
      : 0;
  });
  protected readonly header = computed(() => {
    const s = this.stocktake();
    return s ? `Đếm hàng · ${s.stocktakeId} · ${s.storeName}` : '';
  });
  /** Mã quét (ISBN, mã vạch) → mã sản phẩm, để quét lại không phải tra máy chủ. */
  private readonly codes = new Map<string, string>();
  private queue: Promise<void> = Promise.resolve();

  constructor() {
    effect(() => {
      const stocktake = this.stocktake();
      untracked(() => {
        this.sheet.set(stocktake);
        this.rows.set(stocktake ? rowsOf(stocktake) : []);
        this.filter.set('ALL');
        this.error.set(null);
        this.saving.set(false);
        if (stocktake) {
          setTimeout(() => this.scanInput()?.nativeElement.focus());
        }
      });
    });
    inject(ScannerService).listen((code) => {
      if (this.stocktake()) {
        this.enqueue(code);
      }
    }, inject(DestroyRef));
  }

  protected show(row: CountRow): boolean {
    return visible(row, this.filter());
  }

  protected scanTyped(): void {
    const input = this.scanInput()?.nativeElement;
    const code = input?.value.trim() ?? '';
    if (input) {
      input.value = '';
    }
    if (code) {
      this.enqueue(code);
    }
  }

  private enqueue(code: string): void {
    this.queue = this.queue.then(() => this.add(code));
  }

  /** +1 cho sản phẩm có mã (mã sản phẩm, hoặc ISBN/mã vạch tra máy chủ). */
  private async add(code: string): Promise<void> {
    let index = find(this.rows(), code);
    if (index < 0) {
      const known = this.codes.get(code.toLowerCase());
      if (known) {
        index = find(this.rows(), known);
      } else {
        try {
          const product = await firstValueFrom(
            this.products.productLookup({ code }, { context: silentErrors() }),
          );
          if (product.productId) {
            this.codes.set(code.toLowerCase(), product.productId);
            index = find(this.rows(), product.productId);
          }
        } catch {
          index = -1;
        }
      }
    }
    if (index < 0) {
      this.notifier.warn(`Sản phẩm ${code} không thuộc phiếu kiểm kê này`);
      return;
    }
    this.rows.update((rows) => increment(rows, index));
    this.error.set(null);
  }

  protected count(index: number, event: Event): void {
    const text = (event.target as HTMLInputElement).value;
    const value = text.trim() === '' ? null : (integer(text) ?? -1);
    this.rows.update((rows) => setCounted(rows, index, value));
    this.error.set(null);
  }

  protected reason(index: number, event: Event): void {
    const text = (event.target as HTMLInputElement).value;
    this.rows.update((rows) => setReason(rows, index, text));
  }

  protected async save(): Promise<void> {
    const sheet = this.sheet();
    if (!sheet?.stocktakeId || this.saving()) {
      return;
    }
    const rows = this.rows();
    if (dirtyCount(rows) === 0) {
      this.notifier.info('Không có số đếm nào thay đổi');
      return;
    }
    const problem = validateCounts(rows);
    if (problem) {
      this.error.set(problem);
      return;
    }
    this.error.set(null);
    this.saving.set(true);
    const changed = dirtyCount(rows);
    try {
      const saved = await firstValueFrom(
        this.api.stocktakeCount(sheet.stocktakeId, countRequest(rows), { context: silentErrors() }),
      );
      this.sheet.set(saved);
      this.rows.set(rowsOf(saved));
      this.notifier.success(`Đã lưu ${changed} dòng`);
      this.saved.emit(saved);
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }

  protected async close(): Promise<void> {
    const dirty = dirtyCount(this.rows());
    if (dirty > 0) {
      const yes = await ask(this.confirmation, {
        header: 'Đóng bảng đếm',
        message: `Có ${dirty} dòng chưa lưu. Đóng và bỏ các số đếm này?`,
        acceptLabel: 'Bỏ số đếm',
        danger: true,
      });
      if (!yes) {
        return;
      }
    }
    this.closed.emit();
  }
}
