import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  input,
  output,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';

import type { VoucherApplied } from '../../../core/api/model';
import { formatMoney } from '../../../shared/pipes/format';

/** Gợi ý dưới ô voucher (VoucherBox.HINT của máy quầy). */
export const VOUCHER_HINT = 'Mỗi hoá đơn tối đa một mã. Enter hoặc bấm "Áp dụng" để kiểm tra mã';

/**
 * Ô mã voucher (VoucherBox của máy quầy): chưa có mã là ô nhập + "Áp dụng"; đã áp dụng là chip
 * "MÃ · −số tiền" với nút bỏ. Mỗi hoá đơn tối đa một mã. Việc gọi máy chủ do store làm.
 */
@Component({
  selector: 'ob-voucher-box',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, InputTextModule],
  template: `
    @if (code(); as current) {
      <span class="ob-chip ob-chip-success" data-testid="voucher-chip">
        <i class="pi pi-ticket" aria-hidden="true"></i>
        {{ applied()?.code ?? current }} ·
        {{ applied() ? '−' + money(applied()!.discountAmount) : 'đang tính…' }}
        <button
          type="button"
          class="ob-chip-close"
          aria-label="Bỏ mã voucher"
          (click)="remove.emit()"
        >
          <i class="pi pi-times" aria-hidden="true"></i>
        </button>
      </span>
    } @else {
      <span class="flex items-center gap-1" [title]="hint">
        <input
          #voucher
          pInputText
          class="w-44"
          id="sales-voucher"
          autocomplete="off"
          placeholder="Mã voucher (Alt+V)"
          aria-label="Mã voucher"
          [value]="text()"
          (input)="textChange.emit($any($event.target).value)"
          (keydown.enter)="$event.preventDefault(); apply.emit()"
        />
        @if (text()) {
          <p-button
            icon="pi pi-times"
            [text]="true"
            severity="secondary"
            size="small"
            ariaLabel="Xoá chữ trong ô"
            (onClick)="remove.emit()"
          />
        }
        <p-button
          label="Áp dụng"
          size="small"
          [outlined]="true"
          (onClick)="apply.emit()"
          data-testid="voucher-apply"
        />
      </span>
    }
  `,
})
export class VoucherBox {
  readonly code = input<string | null>(null);
  readonly applied = input<VoucherApplied | null>(null);
  readonly text = input('');
  readonly textChange = output<string>();
  readonly apply = output<void>();
  readonly remove = output<void>();
  private readonly field = viewChild<ElementRef<HTMLInputElement>>('voucher');
  protected readonly money = formatMoney;
  protected readonly hint = VOUCHER_HINT;

  focus(): void {
    this.field()?.nativeElement.focus();
  }
}
