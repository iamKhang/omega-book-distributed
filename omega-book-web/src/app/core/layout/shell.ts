import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
  Type,
} from '@angular/core';
import { NgComponentOutlet } from '@angular/common';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MenuItem } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { MenuModule } from 'primeng/menu';
import { MessageModule } from 'primeng/message';
import { TooltipModule } from 'primeng/tooltip';

import { AccessService } from '../access/access.service';
import { AuthService } from '../auth/auth.service';
import { APP_NAME } from '../config/client-info';
import { DeviceIndicator } from '../device/device-indicator';
import { DeviceService } from '../device/device.service';
import { UpdateRequired } from '../errors/update-required';
import { HotkeyService } from '../hotkeys/hotkey.service';
import { ShortcutSheet } from '../hotkeys/shortcut-sheet';
import { CommandPalette } from './command-palette';
import { AREAS, FEATURES, featureUrl } from './features';
import { ThemeService } from './theme.service';

/**
 * Khung ứng dụng sau đăng nhập: thanh menu theo quyền (nhóm như máy quầy), thanh trên cùng có tìm
 * nhanh, cửa hàng, quầy của máy, ca, sáng/tối, menu người dùng.
 */
@Component({
  selector: 'ob-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    ButtonModule,
    MenuModule,
    MessageModule,
    TooltipModule,
    CommandPalette,
    ShortcutSheet,
    DeviceIndicator,
    NgComponentOutlet,
  ],
  templateUrl: './shell.html',
})
export class Shell {
  private readonly auth = inject(AuthService);
  private readonly access = inject(AccessService);
  private readonly devices = inject(DeviceService);
  protected readonly theme = inject(ThemeService);
  protected readonly hotkeys = inject(HotkeyService);
  protected readonly update = inject(UpdateRequired);
  private readonly router = inject(Router);

  protected readonly appName = APP_NAME;
  protected readonly collapsed = signal(false);
  protected readonly paletteOpen = signal(false);
  protected readonly employee = this.auth.employee;
  protected readonly storeLabel = computed(() => this.employee()?.storeName ?? 'Chưa có cửa hàng');
  protected readonly canSell = computed(() => this.access.canAnywhere('SALE_CREATE'));
  /** Thanh ca nạp lười (kèm hộp thoại đếm tiền), chỉ khi người dùng bán hàng được. */
  protected readonly cashBar = signal<Type<unknown> | null>(null);
  protected readonly cashLabel = computed(() => {
    const current = this.devices.current();
    if (current?.status !== 'ACTIVE') {
      return 'Chưa có quầy';
    }
    return current.openSessionId ? `Ca ${current.openSessionId}` : 'Chưa mở ca';
  });

  protected readonly groups = computed(() =>
    AREAS.map((area) => ({
      area,
      items: FEATURES.filter((f) => f.area === area.key && this.access.canAny(f.anyOf)).map(
        (f) => ({ ...f, url: featureUrl(f) }),
      ),
    })).filter((group) => group.items.length > 0),
  );

  protected readonly userMenu: MenuItem[] = [
    {
      label: 'Đổi sáng/tối',
      icon: 'pi pi-moon',
      command: () => this.theme.toggle(),
    },
    {
      label: 'Giao diện',
      icon: 'pi pi-palette',
      command: () => void this.router.navigateByUrl('/appearance'),
    },
    {
      label: 'Phím tắt (F1)',
      icon: 'pi pi-question-circle',
      command: () => this.hotkeys.openSheet(),
    },
    { separator: true },
    { label: 'Đăng xuất', icon: 'pi pi-sign-out', command: () => void this.logout() },
  ];

  constructor() {
    const destroyRef = inject(DestroyRef);
    const help = () => this.hotkeys.openSheet();
    this.hotkeys.bind('help', help, destroyRef);
    this.hotkeys.bind('help.question', help, destroyRef);
    this.hotkeys.bind('palette', () => this.paletteOpen.set(true), destroyRef);
    this.hotkeys.bind('sidebar', () => this.collapsed.update((c) => !c), destroyRef);
    effect(() => {
      if (this.auth.isAuthenticated()) {
        void this.devices.refresh();
      }
    });
    effect(() => {
      if (this.canSell() && !this.cashBar()) {
        void import('../cash/cash-bar').then((m) => this.cashBar.set(m.CashBar));
      }
    });
  }

  protected async logout(): Promise<void> {
    this.devices.clear();
    await this.auth.logout();
  }
}
