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
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { DrawerModule } from 'primeng/drawer';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';

import { AccessService } from '../../../core/access/access.service';
import type { PaymentMethod } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { ConfirmationErrors, checkConfirmation } from '../../../core/cash/confirmation';
import { describe } from '../../../core/errors/problem';
import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DENOMINATIONS, noteShortcut } from '../../../shared/utils/cash-notes';
import { QrCode } from '../../../shared/ui/qr-code';
import { CheckoutStore, isGateway } from '../data/checkout.store';
import { providerName } from '../data/sales-text';

interface MethodOption {
  readonly method: PaymentMethod;
  readonly label: string;
  readonly icon: string;
  readonly key: string;
}

const METHODS: readonly MethodOption[] = [
  { method: 'CASH', label: 'Tiền mặt', icon: 'pi-money-bill', key: 'Alt+T' },
  { method: 'ATM', label: 'Thẻ / ATM', icon: 'pi-credit-card', key: 'Alt+A' },
  { method: 'PAYOS', label: 'Chuyển khoản QR', icon: 'pi-qrcode', key: 'Alt+P' },
  { method: 'MOMO', label: 'Ví MoMo', icon: 'pi-wallet', key: 'Alt+M' },
];

/**
 * Bảng thanh toán (ngăn kéo bên phải) như CheckoutPanel của máy quầy: số tiền phải trả, hình thức,
 * tờ tiền khách đưa (bấm tờ hoặc Alt+số, Alt+Shift+số bớt, Alt+Backspace xoá hết), tiền thối và
 * cách thối; PayOS / MoMo: mã QR, đếm ngược, huỷ, tạo lại, xác nhận tay. Enter để xác nhận.
 */
@Component({
  selector: 'ob-checkout-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./checkout-panel.css', './checkout-cash.css'],
  imports: [ButtonModule, DialogModule, DrawerModule, InputTextModule, MessageModule, QrCode],
  templateUrl: './checkout-panel.html',
})
export class CheckoutPanel {
  protected readonly checkout = inject(CheckoutStore);
  private readonly hotkeys = inject(HotkeyService);
  private readonly access = inject(AccessService);
  private readonly cash = inject(CashRegisterStore);
  private readonly auth = inject(AuthService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly shortcut = noteShortcut;
  protected readonly denominations = DENOMINATIONS;
  protected readonly providerName = providerName;
  protected readonly gateway = computed(() => isGateway(this.checkout.method()));
  protected readonly methods = computed(() =>
    METHODS.filter((option) => this.checkout.offers()[option.method]),
  );
  protected readonly scanTitle = computed(() =>
    this.checkout.method() === 'MOMO'
      ? 'Khách quét mã bằng ứng dụng MoMo'
      : 'Khách quét mã VietQR bằng ứng dụng ngân hàng bất kì',
  );

  // Xác nhận tay
  protected readonly needsApprover = computed(
    () => !this.access.canAt('PAYMENT_MANUAL_CONFIRM', this.cash.device()?.storeId),
  );
  protected readonly manualNote = signal('');
  protected readonly manualReference = signal('');
  protected readonly manualApproverId = signal('');
  protected readonly manualApproverPassword = signal('');
  protected readonly manualErrors = signal<ConfirmationErrors & { note?: string }>({});
  protected readonly manualError = signal<string | null>(null);

  constructor() {
    const destroyRef = inject(DestroyRef);
    // Gắn ngay (không chờ bảng hiện xong): phím gõ liền sau F9 vẫn có tác dụng; bảng đóng thì bỏ qua.
    const unbind = this.bindKeys();
    destroyRef.onDestroy(() => unbind.forEach((fn) => fn()));
    effect(() => {
      if (this.checkout.manualOpen()) {
        untracked(() => {
          this.manualNote.set('');
          this.manualReference.set('');
          this.manualApproverId.set('');
          this.manualApproverPassword.set('');
          this.manualErrors.set({});
          this.manualError.set(null);
        });
      }
    });
  }

  private bindKeys(): (() => void)[] {
    const c = this.checkout;
    const keys = {
      bind: (id: string, action: () => void) =>
        this.hotkeys.bind(id, () => {
          if (c.open() && !c.manualOpen()) {
            action();
          }
        }),
    };
    const list: (() => void)[] = [];
    DENOMINATIONS.forEach((_, index) => {
      list.push(keys.bind(`payment.note.${index}`, () => c.addNote(index, 1)));
      list.push(keys.bind(`payment.removeNote.${index}`, () => c.addNote(index, -1)));
    });
    list.push(keys.bind('payment.clearNotes', () => c.clearNotes()));
    list.push(keys.bind('payment.cash', () => c.select('CASH')));
    list.push(
      keys.bind('payment.atm', () => {
        c.select('ATM');
        this.focusConfirm();
      }),
    );
    list.push(keys.bind('payment.payos', () => c.select('PAYOS')));
    list.push(keys.bind('payment.momo', () => c.select('MOMO')));
    list.push(
      keys.bind('payment.regenerate', () => {
        if (this.gateway() && c.attempt()) void c.regenerate();
      }),
    );
    list.push(
      keys.bind('payment.cancelQr', () => {
        if (this.gateway() && c.pending()) void c.cancel();
      }),
    );
    list.push(
      keys.bind('payment.manualConfirm', () => {
        if (this.gateway() && c.attempt()) c.openManual();
      }),
    );
    return list;
  }

  protected focusConfirm(): void {
    setTimeout(() => {
      this.host.nativeElement.ownerDocument
        .querySelector<HTMLButtonElement>('[data-testid="checkout-confirm"] button')
        ?.focus();
    }, 0);
  }

  /** Enter trong bảng (trừ nút "Quay lại", ô của hộp thoại xác nhận tay): xác nhận. */
  protected onKeydown(event: KeyboardEvent): void {
    if (event.key !== 'Enter' || event.altKey || event.ctrlKey || event.metaKey) {
      return;
    }
    const target = event.target as HTMLElement | null;
    if (target?.closest('[data-testid="checkout-back"]') || this.checkout.manualOpen()) {
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    this.checkout.submit();
  }

  protected noteCount(index: number): number {
    return this.checkout.counts()[index] ?? 0;
  }

  protected onHide(): void {
    void this.checkout.close();
  }

  protected async submitManual(): Promise<void> {
    const errors: ConfirmationErrors & { note?: string } = {};
    const note = this.manualNote().trim();
    if (note === '') {
      errors.note = 'Vui lòng nhập bằng chứng đã nhận tiền';
    }
    let approver;
    if (this.needsApprover()) {
      const check = checkConfirmation(
        this.manualApproverId(),
        this.manualApproverPassword(),
        this.auth.employee()?.employeeId,
      );
      if (check.ok) {
        approver = check.value;
      } else {
        Object.assign(errors, check.errors);
      }
    }
    this.manualErrors.set(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }
    const problem = await this.checkout.manualConfirm({
      note,
      reference: this.manualReference().trim() || undefined,
      approver,
    });
    this.manualError.set(problem ? describe(problem) : null);
  }
}
