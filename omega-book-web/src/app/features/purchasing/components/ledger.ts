import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { firstValueFrom } from 'rxjs';

import { PayableControllerService } from '../../../core/api/endpoints/payable-controller/payable-controller.service';
import type { SupplierTransactionDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { Page, toPage } from '../../../shared/utils/local-page';
import {
  paymentMethodLabel,
  transactionTone,
  transactionTypeLabel,
} from '../../../shared/utils/stock-text';

export const LEDGER_PAGE_SIZE = 20;

/**
 * Sổ chi tiết công nợ của một nhà cung cấp (PayablesView.ledger của máy quầy): mỗi lần nhập hàng
 * (nợ tăng), trả hàng, thanh toán (nợ giảm) kèm số dư sau; mới nhất ở trên, trang 20 dòng.
 */
@Component({
  selector: 'ob-ledger',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, TagModule],
  styleUrl: '../documents.css',
  template: `
    <section class="ob-doc-panel">
      <div class="ob-doc-panel-head">
        <h4 class="ob-section-title">Sổ chi tiết công nợ</h4>
        <span class="ob-muted text-xs" data-testid="ledger-info">{{ info() }}</span>
        <p-button
          icon="pi pi-chevron-left"
          severity="secondary"
          [text]="true"
          size="small"
          ariaLabel="Trang trước"
          [disabled]="loading() || (page()?.page ?? 0) === 0"
          (onClick)="load((page()?.page ?? 0) - 1)"
        />
        <p-button
          icon="pi pi-chevron-right"
          severity="secondary"
          [text]="true"
          size="small"
          ariaLabel="Trang sau"
          [disabled]="loading() || (page()?.page ?? 0) + 1 >= (page()?.totalPages ?? 0)"
          (onClick)="load((page()?.page ?? 0) + 1)"
        />
      </div>
      @if (error(); as message) {
        <p class="ob-danger px-3.5 pt-3 text-sm" role="alert">{{ message }}</p>
      }
      <div class="ob-doc-scroll">
        <table class="ob-mini-table" data-testid="ledger">
          <thead>
            <tr>
              <th scope="col">Thời gian</th>
              <th scope="col">Loại</th>
              <th scope="col">Chứng từ</th>
              <th scope="col" class="ob-num">Phát sinh</th>
              <th scope="col" class="ob-num">Số dư sau</th>
              <th scope="col">Hạn thanh toán</th>
              <th scope="col">Hình thức</th>
              <th scope="col">Mã giao dịch</th>
              <th scope="col">Người ghi</th>
              <th scope="col">Ghi chú</th>
            </tr>
          </thead>
          <tbody>
            @for (t of page()?.content ?? []; track t.id) {
              <tr>
                <td class="whitespace-nowrap">{{ date(t.createdAt, 'datetime') }}</td>
                <td><p-tag [value]="typeLabel(t.type)" [severity]="typeTone(t.type)" /></td>
                <td class="ob-cell-code">{{ t.referenceId }}</td>
                <td [class]="'ob-num ' + (t.amount > 0 ? 'ob-qty-out' : 'ob-qty-in')">
                  {{ amount(t) }}
                </td>
                <td class="ob-num ob-cell-strong">{{ money(t.balanceAfter) }}</td>
                <td class="whitespace-nowrap">{{ t.dueDate ? date(t.dueDate, 'date') : '' }}</td>
                <td>{{ method(t.method) }}</td>
                <td>{{ t.paymentReference }}</td>
                <td>{{ t.employeeName }}</td>
                <td>{{ t.note }}</td>
              </tr>
            } @empty {
              @if (!loading() && !error()) {
                <tr>
                  <td colspan="10" class="ob-muted py-6 text-center">Chưa có phát sinh</td>
                </tr>
              }
            }
          </tbody>
        </table>
      </div>
    </section>
  `,
})
export class Ledger {
  readonly supplierId = input.required<string>();
  /** Đổi giá trị để tải lại trang đầu (sau khi thanh toán). */
  readonly version = input(0);

  private readonly api = inject(PayableControllerService);
  protected readonly page = signal<Page<SupplierTransactionDto> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly date = formatDate;
  protected readonly money = formatMoney;
  protected readonly typeLabel = transactionTypeLabel;
  protected readonly typeTone = transactionTone;
  protected readonly method = paymentMethodLabel;
  private request = 0;

  constructor() {
    effect(() => {
      this.supplierId();
      this.version();
      untracked(() => void this.load(0));
    });
  }

  protected info(): string {
    const page = this.page();
    if (!page) {
      return this.loading() ? 'Đang tải...' : '';
    }
    if (page.totalElements === 0) {
      return 'Chưa có phát sinh';
    }
    return `Trang ${page.page + 1}/${page.totalPages} · ${formatNumber(page.totalElements)} dòng`;
  }

  protected amount(t: SupplierTransactionDto): string {
    return (t.amount > 0 ? '+' : '') + formatMoney(t.amount);
  }

  async load(page: number): Promise<void> {
    const request = ++this.request;
    this.loading.set(true);
    try {
      const result = toPage<SupplierTransactionDto>(
        await firstValueFrom(
          this.api.payableTransactions(
            this.supplierId(),
            { page: Math.max(0, page), size: LEDGER_PAGE_SIZE },
            { context: silentErrors() },
          ),
        ),
      );
      if (request === this.request) {
        this.page.set(result);
        this.error.set(null);
      }
    } catch (error) {
      if (request === this.request) {
        this.error.set(describe(toProblem(error)));
      }
    } finally {
      if (request === this.request) {
        this.loading.set(false);
      }
    }
  }
}
