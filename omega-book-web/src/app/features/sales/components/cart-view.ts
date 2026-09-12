import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  effect,
  inject,
  input,
  output,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';

import type { QuoteLine } from '../../../core/api/model';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { EmptyState } from '../../../shared/ui/states';
import { promotionNote, stockWarning, unitNet } from '../data/sales-text';

export interface QuantityChange {
  readonly line: QuoteLine;
  readonly quantity: number;
}

/**
 * Giỏ hàng (CartView của máy quầy): mỗi dòng tên, mã, VAT, giá sau giảm (giá gốc gạch ngang),
 * khuyến mãi, nhắc tồn kho, ô số lượng, nút −/+, thành tiền, xoá. Dòng đang chọn đổi bằng Ctrl+↑/↓.
 */
@Component({
  selector: 'ob-cart-view',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './cart-view.css',
  imports: [ButtonModule, InputTextModule, EmptyState],
  template: `
    @if (lines().length === 0) {
      <ob-empty-state
        icon="pi-shopping-cart"
        title="Giỏ hàng trống"
        detail="Quét mã vạch, gõ mã ở ô tìm hoặc bấm vào sản phẩm bên trái để thêm vào giỏ."
      />
    } @else {
      <ul class="flex flex-col" aria-label="Giỏ hàng" data-testid="cart">
        @for (line of lines(); track line.productId) {
          <li
            class="ob-cart-line"
            [class.ob-cart-selected]="line.productId === selected()"
            [attr.data-testid]="'cart-line-' + line.productId"
            [attr.aria-current]="line.productId === selected() ? 'true' : null"
            (click)="picked.emit(line.productId ?? null)"
            (keydown.enter)="picked.emit(line.productId ?? null)"
            tabindex="-1"
          >
            <div class="min-w-0 grow">
              <div class="truncate font-medium">{{ line.productName }}</div>
              <div class="ob-muted text-xs">
                {{ line.productId }} · VAT {{ number(line.vat) }}% ·
                {{ money(net(line)) }}
                @if (line.unitDiscount > 0) {
                  <s class="ml-1">{{ money(line.unitPrice) }}</s>
                }
              </div>
              @if (promotion(line); as text) {
                <div class="ob-tone-success text-xs">{{ text }}</div>
              }
              @if (stock(line); as text) {
                <div class="ob-tone-warn text-xs" data-testid="stock-warning">{{ text }}</div>
              }
            </div>
            <div class="flex items-center gap-1">
              <p-button
                icon="pi pi-minus"
                [text]="true"
                severity="secondary"
                size="small"
                [ariaLabel]="'Bớt 1 ' + line.productName + ' (phím −)'"
                (onClick)="quantityChange.emit({ line, quantity: line.quantity - 1 })"
              />
              <input
                pInputText
                class="ob-qty-input"
                inputmode="numeric"
                [attr.data-quantity-for]="line.productId"
                [attr.aria-label]="'Số lượng ' + line.productName"
                [value]="line.quantity"
                (keydown.enter)="commit(line, $any($event.target)); $event.preventDefault()"
                (blur)="commit(line, $any($event.target))"
              />
              <p-button
                icon="pi pi-plus"
                [text]="true"
                severity="secondary"
                size="small"
                [ariaLabel]="'Thêm 1 ' + line.productName + ' (phím +)'"
                (onClick)="quantityChange.emit({ line, quantity: line.quantity + 1 })"
              />
            </div>
            <div class="w-28 text-right">
              <div class="font-semibold tabular-nums">{{ money(line.lineTotal) }}</div>
              @if (line.discountAmount > 0) {
                <div class="ob-tone-success text-xs">−{{ money(line.discountAmount) }}</div>
              }
            </div>
            <p-button
              icon="pi pi-trash"
              [text]="true"
              severity="danger"
              size="small"
              [ariaLabel]="'Xoá ' + line.productName + ' khỏi giỏ (Delete)'"
              (onClick)="remove.emit(line)"
            />
          </li>
        }
      </ul>
    }
  `,
})
export class CartView {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  readonly lines = input<QuoteLine[]>([]);
  readonly selected = input<string | null>(null);
  /** Tăng để vẽ lại ô số lượng theo giỏ (máy chủ từ chối số lượng vừa gõ). */
  readonly revision = input(0);
  readonly picked = output<string | null>();
  readonly quantityChange = output<QuantityChange>();
  readonly remove = output<QuoteLine>();

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly net = unitNet;
  protected readonly promotion = promotionNote;
  protected readonly stock = stockWarning;

  constructor() {
    // Máy chủ từ chối / người dùng huỷ: trả ô số lượng về số trong giỏ.
    effect(() => {
      this.revision();
      const lines = this.lines();
      queueMicrotask(() => {
        for (const line of lines) {
          const input = this.quantityInput(line.productId ?? '');
          if (input && this.host.nativeElement.ownerDocument.activeElement !== input) {
            input.value = String(line.quantity);
          }
        }
      });
    });
    // Dòng đang chọn luôn nằm trong vùng nhìn thấy.
    effect(() => {
      const id = this.selected();
      if (id) {
        queueMicrotask(() =>
          this.host.nativeElement
            .querySelector(`[data-testid="cart-line-${CSS.escape(id)}"]`)
            ?.scrollIntoView?.({ block: 'nearest' }),
        );
      }
    });
  }

  private quantityInput(productId: string): HTMLInputElement | null {
    return this.host.nativeElement.querySelector<HTMLInputElement>(
      `input[data-quantity-for="${CSS.escape(productId)}"]`,
    );
  }

  protected commit(line: QuoteLine, input: HTMLInputElement): void {
    const text = input.value.trim();
    if (!/^\d{1,5}$/.test(text)) {
      input.value = String(line.quantity);
      return;
    }
    const quantity = Number(text);
    if (quantity !== line.quantity) {
      this.quantityChange.emit({ line, quantity });
    }
  }

  /** Ctrl+Q của máy quầy: con trỏ vào ô số lượng của dòng đang chọn. */
  focusQuantity(productId: string | null): void {
    const input = productId ? this.quantityInput(productId) : null;
    input?.focus();
    input?.select();
  }
}
