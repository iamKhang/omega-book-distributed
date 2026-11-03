import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { MenuItem } from 'primeng/api';
import { MenuModule } from 'primeng/menu';

import { CashDialogs } from './cash-dialogs';
import { CashRegisterStore } from './cash-register.store';

/**
 * Thanh ca ở khung ứng dụng (như CashBar của máy quầy): chip "Ca ..." / "Chưa mở ca" / "Chưa có
 * quầy" có chấm trạng thái (xanh đang mở, vàng chưa có quầy, xám chưa mở ca) và menu mở ca, nộp
 * tiền giữa ca, lập phiếu thu / chi, kết ca. Quầy là quầy của máy này (cookie mã máy). Khung
 * ứng dụng nạp lười thành phần này.
 */
@Component({
  selector: 'ob-cash-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MenuModule, CashDialogs],
  template: `
    <button
      type="button"
      class="ob-chip ob-chip-muted ob-shift-chip"
      [class.ob-chip-success]="cash.isOpen()"
      [class.ob-chip-warn]="!cash.registered()"
      data-testid="cash-chip"
      aria-haspopup="menu"
      [attr.aria-label]="'Ca thu ngân: ' + cash.label() + ' (Alt+C ở màn hình Bán hàng)'"
      (click)="cashMenu.toggle($event)"
    >
      <span class="ob-shift-dot" aria-hidden="true"></span>{{ cash.label() }}
      <i class="pi pi-angle-down ob-shift-caret" aria-hidden="true"></i>
    </button>
    <p-menu #cashMenu [model]="menu()" [popup]="true" appendTo="body" />
    <ob-cash-dialogs />
  `,
})
export class CashBar {
  protected readonly cash = inject(CashRegisterStore);

  protected readonly menu = computed<MenuItem[]>(() => {
    const items: MenuItem[] = [];
    if (this.cash.isOpen()) {
      items.push(
        {
          label: 'Nộp tiền giữa ca',
          icon: 'pi pi-wallet',
          command: () => void this.cash.showDrop(),
        },
        ...(this.cash.canPetty()
          ? [
              {
                label: 'Lập phiếu thu / chi',
                icon: 'pi pi-money-bill',
                command: () => void this.cash.showPetty(),
              },
            ]
          : []),
        {
          label: 'Kết ca',
          icon: 'pi pi-lock',
          disabled: !this.cash.canClose(),
          command: () => void this.cash.showClose(),
        },
      );
    } else {
      items.push({
        label: 'Mở ca',
        icon: 'pi pi-lock-open',
        disabled: !this.cash.registered(),
        command: () => this.cash.showOpen(),
      });
    }
    items.push(
      { separator: true },
      {
        label: 'Tải lại trạng thái ca',
        icon: 'pi pi-refresh',
        command: () => void this.cash.refresh(),
      },
    );
    return items;
  });
}
