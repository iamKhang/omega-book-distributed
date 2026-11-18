import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';

import type { ProductKind, QuoteLine } from '../../../core/api/model';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { ProductImage } from '../../../shared/ui/product-image';
import { EmptyState } from '../../../shared/ui/states';
import { promotionNote, stockWarning, unitNet } from '../data/sales-text';

/** Ảnh / loại của sản phẩm (biết từ lưới sản phẩm) để hiện ảnh nhỏ trên dòng giỏ. */
export interface CartProduct {
  readonly hasImage: boolean;
  /** Mã ảnh theo thứ tự hiển thị (ảnh đầu là ảnh chính), nếu biết. */
  readonly imageIds?: readonly string[];
  readonly kind?: ProductKind;
}

/** Thời gian dòng giỏ sáng lên khi vừa thêm / tăng số lượng. */
const FLASH_MS = 900;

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
  imports: [ButtonModule, InputTextModule, EmptyState, ProductImage],
  template: `
    @if (lines().length === 0) {
      <ob-empty-state
        icon="pi-shopping-cart"
        title="Giỏ hàng trống"
        detail="Quét mã hoặc chọn sản phẩm bên trái"
      />
    } @else {
      <ul class="ob-cart-list" aria-label="Giỏ hàng" data-testid="cart">
        @for (line of lines(); track line.productId) {
          <li
            class="ob-cart-line"
            [class.ob-cart-selected]="line.productId === selected()"
            [class.ob-cart-flash]="line.productId === flashed()"
            [attr.data-testid]="'cart-line-' + line.productId"
            [attr.aria-current]="line.productId === selected() ? 'true' : null"
            (click)="picked.emit(line.productId ?? null)"
            (keydown.enter)="picked.emit(line.productId ?? null)"
            tabindex="-1"
          >
            <span class="ob-cart-thumb">
              <ob-product-image
                class="h-full w-full"
                [productId]="line.productId ?? ''"
                [hasImage]="!!product(line)?.hasImage"
                [imageId]="product(line)?.imageIds?.[0]"
                [fallbackIcon]="product(line)?.kind === 'STATIONERY' ? 'pi-pencil' : 'pi-book'"
              />
            </span>
            <div class="ob-cart-info">
              <div class="ob-cart-name">{{ line.productName }}</div>
              <div class="ob-cart-meta">
                <span>{{ line.productId }}</span>
                <span aria-hidden="true">·</span>
                <span>VAT {{ number(line.vat) }}%</span>
                <span aria-hidden="true">·</span>
                <span class="ob-cart-price">
                  {{ money(net(line)) }}
                  @if (line.unitDiscount > 0) {
                    <s>{{ money(line.unitPrice) }}</s>
                  }
                </span>
              </div>
              @if (promotion(line); as text) {
                <div class="ob-cart-tag ob-tone-success">
                  <i class="pi pi-tag" aria-hidden="true"></i>{{ text }}
                </div>
              }
              @if (stock(line); as text) {
                <div class="ob-cart-tag ob-tone-warn" data-testid="stock-warning">
                  <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>{{ text }}
                </div>
              }
            </div>
            <div class="ob-cart-side">
              <div class="ob-cart-total">
                <div class="ob-cart-amount">{{ money(line.lineTotal) }}</div>
                @if (line.discountAmount > 0) {
                  <div class="ob-tone-success text-xs">−{{ money(line.discountAmount) }}</div>
                }
              </div>
              <div class="ob-cart-controls">
                <div class="ob-qty-stepper">
                  <p-button
                    icon="pi pi-minus"
                    [text]="true"
                    severity="secondary"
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
                    [ariaLabel]="'Thêm 1 ' + line.productName + ' (phím +)'"
                    (onClick)="quantityChange.emit({ line, quantity: line.quantity + 1 })"
                  />
                </div>
                <p-button
                  icon="pi pi-trash"
                  [text]="true"
                  severity="danger"
                  styleClass="ob-cart-remove"
                  [ariaLabel]="'Xoá ' + line.productName + ' khỏi giỏ (Delete)'"
                  (onClick)="remove.emit(line)"
                />
              </div>
            </div>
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
  /** Sản phẩm đã biết ảnh / loại; dòng không có trong đây hiện biểu tượng. */
  readonly products = input<ReadonlyMap<string, CartProduct>>(new Map());
  readonly picked = output<string | null>();
  readonly quantityChange = output<QuantityChange>();
  readonly remove = output<QuoteLine>();

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly net = unitNet;
  protected readonly promotion = promotionNote;
  protected readonly stock = stockWarning;
  /** Dòng vừa thêm / tăng số lượng (quét mã, bấm ô): sáng lên một nhịp. */
  protected readonly flashed = signal<string | null>(null);

  protected product(line: QuoteLine): CartProduct | undefined {
    return this.products().get(line.productId ?? '');
  }

  constructor() {
    let previous: Map<string, number> | null = null;
    let timer: ReturnType<typeof setTimeout> | null = null;
    effect(() => {
      const lines = this.lines();
      const before = previous;
      previous = new Map(lines.map((line) => [line.productId ?? '', line.quantity]));
      if (!before) return;
      // Chỉ một dòng tăng (quét, bấm ô, +): không sáng khi mở đơn tạm cả giỏ.
      const grown = lines.filter((line) => line.quantity > (before.get(line.productId ?? '') ?? 0));
      const one = grown.length === 1 ? grown[0] : undefined;
      if (one?.productId) {
        untracked(() => this.flashed.set(one.productId!));
        if (timer) clearTimeout(timer);
        timer = setTimeout(() => this.flashed.set(null), FLASH_MS);
      }
    });
    inject(DestroyRef).onDestroy(() => {
      if (timer) clearTimeout(timer);
    });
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
