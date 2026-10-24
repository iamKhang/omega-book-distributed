import { DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { InputTextModule } from 'primeng/inputtext';
import { ProgressSpinnerModule } from 'primeng/progressspinner';
import { TooltipModule } from 'primeng/tooltip';

import { PaymentAttemptControllerService } from '../../../core/api/endpoints/payment-attempt-controller/payment-attempt-controller.service';
import type { ProductDto, ProductKind, QuoteLine } from '../../../core/api/model';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { silentErrors } from '../../../core/errors/http-context';
import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import { ScannerService } from '../../../core/scanner/scanner.service';
import { formatMoney } from '../../../shared/pipes/format';
import { isTextInput } from '../../../shared/utils/dom';
import { CartProduct, CartView, QuantityChange } from '../components/cart-view';
import { CheckoutPanel } from '../components/checkout-panel';
import { CustomerBox } from '../components/customer-box';
import { DraftTabs } from '../components/draft-tabs';
import { ProductGrid } from '../components/product-grid';
import { PromotionPicker } from '../components/promotion-picker';
import { VoucherBox } from '../components/voucher-box';
import { CheckoutStore } from '../data/checkout.store';
import { SalesStore } from '../data/sales.store';
import { NoticeTone, methodName, notices } from '../data/sales-text';

/**
 * Màn hình Bán hàng (POS) của bản web, thay Sales của máy quầy JavaFX: tìm/quét sản phẩm, giỏ
 * hàng, khách hàng, khuyến mãi, voucher, đơn tạm, thanh toán tiền mặt theo tờ / ATM / PayOS /
 * MoMo, in hoá đơn PDF. Phím tắt xem F1.
 */
@Component({
  selector: 'ob-sales-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./sales-page.css', './sales-order.css'],
  imports: [
    ButtonModule,
    ConfirmDialogModule,
    InputTextModule,
    ProgressSpinnerModule,
    TooltipModule,
    CartView,
    CheckoutPanel,
    CustomerBox,
    DraftTabs,
    ProductGrid,
    PromotionPicker,
    VoucherBox,
  ],
  providers: [ConfirmationService, SalesStore, CheckoutStore],
  templateUrl: './sales-page.html',
})
export class SalesPage {
  protected readonly sales = inject(SalesStore);
  protected readonly checkout = inject(CheckoutStore);
  protected readonly cash = inject(CashRegisterStore);
  protected readonly hotkeys = inject(HotkeyService);
  private readonly scanner = inject(ScannerService);
  private readonly payments = inject(PaymentAttemptControllerService);
  private readonly document = inject(DOCUMENT);

  private readonly searchInput = viewChild<ElementRef<HTMLInputElement>>('search');
  private readonly grid = viewChild(ProductGrid);
  private readonly cart = viewChild(CartView);
  private readonly customerBox = viewChild(CustomerBox);
  private readonly voucherBox = viewChild(VoucherBox);
  private readonly draftTabs = viewChild(DraftTabs);
  private readonly tabsHost = viewChild<ElementRef<HTMLElement>>('tabsHost');

  protected readonly searchText = signal('');
  protected readonly kind = signal<ProductKind | null>(null);
  protected readonly kinds: {
    label: string;
    value: ProductKind | null;
    id: string;
    icon: string;
  }[] = [
    { label: 'Tất cả', value: null, id: 'all', icon: 'pi-th-large' },
    { label: 'Sách', value: 'BOOK', id: 'book', icon: 'pi-book' },
    { label: 'Văn phòng phẩm', value: 'STATIONERY', id: 'stationery', icon: 'pi-pencil' },
  ];
  /** Ảnh / loại của sản phẩm đã thấy trên lưới: giỏ hiện ảnh nhỏ mà không gọi thêm máy chủ. */
  protected readonly knownProducts = signal<ReadonlyMap<string, CartProduct>>(new Map());
  protected readonly money = formatMoney;
  protected readonly methodName = methodName;
  protected readonly notices = computed(() =>
    this.sales.isEmpty() ? [] : notices(this.sales.quote()),
  );
  protected readonly promotionLabel = computed(() => {
    const applied = this.sales.quote()?.appliedPromotion;
    return applied
      ? `${applied.promotion?.name} · −${formatMoney(applied.discountAmount)}`
      : 'Khuyến mãi (Alt+K)';
  });
  /** Tăng khi giỏ được đặt lại (máy chủ từ chối số lượng vừa gõ): vẽ lại ô số lượng. */
  protected readonly cartRevision = computed(() => {
    this.sales.cart();
    return this.sales.quoteVersion();
  });

  constructor() {
    const destroyRef = inject(DestroyRef);
    this.bindHotkeys(destroyRef);
    this.scanner.listen((code) => {
      if (!this.checkout.open() && !this.overlayShown()) {
        this.sales.addItem(code);
      }
    }, destroyRef);

    // Esc (khi không hộp thoại nào dùng phím này): về ô tìm/quét.
    const escape = (event: KeyboardEvent) => {
      if (
        event.key === 'Escape' &&
        !event.defaultPrevented &&
        !this.checkout.open() &&
        !this.overlayShown()
      ) {
        this.focusSearch();
      }
    };
    this.document.addEventListener('keydown', escape);
    destroyRef.onDestroy(() => this.document.removeEventListener('keydown', escape));

    effect(() => {
      const request = this.sales.focusRequest();
      untracked(() => queueMicrotask(() => this.applyFocus(request.target)));
    });

    void this.loadProviders();
    void this.cash.refresh();
    this.sales.reloadDrafts();
    this.sales.restore();
    queueMicrotask(() => this.focusSearch());
  }

  private async loadProviders(): Promise<void> {
    try {
      this.checkout.setProviders(
        await firstValueFrom(this.payments.paymentAttemptProviders({ context: silentErrors() })),
      );
    } catch {
      // Máy chủ cũ hoặc lỗi: chỉ tiền mặt, ATM
      this.checkout.setProviders([]);
    }
  }

  /** Có hộp thoại (hoặc ngăn kéo) đang mở; hộp thoại đang đóng dần không tính. */
  private overlayShown(): boolean {
    return !!this.document.querySelector('.p-overlay-mask:not(.p-overlay-mask-leave-active)');
  }

  private applyFocus(target: string): void {
    switch (target) {
      case 'phone':
        this.customerBox()?.focusPhone();
        break;
      case 'voucher':
        this.voucherBox()?.focus();
        break;
      case 'quantity':
        this.cart()?.focusQuantity(this.sales.selectedProductId());
        break;
      default:
        this.focusSearch();
    }
  }

  protected focusSearch(): void {
    this.searchText.set('');
    const input = this.searchInput()?.nativeElement;
    if (input) {
      input.value = '';
      input.focus();
    }
  }

  private bindHotkeys(destroyRef: DestroyRef): void {
    const keys = this.hotkeys;
    const s = this.sales;
    // Bảng thanh toán hoặc hộp thoại đang mở: phím của màn hình chính không chạy.
    const when = (action: () => void) => () => {
      if (!this.checkout.open() && !this.overlayShown()) {
        action();
      }
    };
    const bind = (id: string, action: () => void) => keys.bind(id, when(action), destroyRef);
    bind('sales.checkout', () => s.openCheckout());
    bind('sales.checkout.enter', () => s.openCheckout());
    bind('sales.saveDraft', () => void s.saveDraft());
    bind('sales.drafts', () => {
      const anchor = this.tabsHost()?.nativeElement;
      if (anchor) this.draftTabs()?.showMenu(anchor);
    });
    bind('sales.cancel', () => void s.cancelOrder());
    bind('sales.cash', () => this.cash.showActions());
    bind('sales.customerPhone', () => s.focusPhone());
    bind('sales.walkIn', () => s.selectDefaultCustomer());
    bind('sales.orderPromotion', () => s.showPromotions());
    bind('sales.voucher', () => s.focus('voucher'));
    bind('search', () => this.focusSearch());
    bind('sales.cartUp', () => s.move(-1));
    bind('sales.cartDown', () => s.move(1));
    bind('sales.increase', () => s.step(1));
    bind('sales.increase.numpad', () => s.step(1));
    bind('sales.decrease', () => s.step(-1));
    bind('sales.decrease.numpad', () => s.step(-1));
    bind('sales.removeLine', () => s.removeSelected());
    bind('sales.editQuantity', () => s.focus('quantity'));
  }

  protected rememberProducts(products: readonly ProductDto[]): void {
    const known = this.knownProducts();
    const fresh = products.filter((p) => p.productId && !known.has(p.productId));
    if (fresh.length === 0) return;
    const next = new Map(known);
    for (const p of fresh) {
      next.set(p.productId!, { hasImage: p.hasImage, kind: p.kind });
    }
    this.knownProducts.set(next);
  }

  protected noticeIcon(tone: NoticeTone): string {
    switch (tone) {
      case 'success':
        return 'pi-check-circle';
      case 'danger':
        return 'pi-times-circle';
      case 'warn':
        return 'pi-exclamation-triangle';
      default:
        return 'pi-info-circle';
    }
  }

  protected onSearchInput(value: string): void {
    this.searchText.set(value);
  }

  protected async onSearchKey(event: KeyboardEvent): Promise<void> {
    if (event.key === 'Enter' && !event.ctrlKey && !event.metaKey && !event.altKey) {
      event.preventDefault();
      const input = event.target as HTMLInputElement;
      const added = await this.sales.searchEnter(input.value, this.kind());
      if (added) {
        input.value = '';
        this.searchText.set('');
      }
    } else if (event.key === 'ArrowDown' && !event.ctrlKey && this.grid()?.focusFirst()) {
      event.preventDefault();
    }
  }

  protected onQuantity(change: QuantityChange): void {
    void this.sales.changeQuantity(
      change.line.productId ?? '',
      change.line.quantity,
      change.line.productName ?? '',
      change.quantity,
    );
  }

  protected onRemove(line: QuoteLine): void {
    this.sales.removeLine(line.productId ?? '');
  }

  protected isTextInput = isTextInput;
}
