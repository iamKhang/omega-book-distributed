import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  signal,
  Type,
  viewChild,
} from '@angular/core';
import { DOCUMENT, NgComponentOutlet } from '@angular/common';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MenuItem } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { MenuModule } from 'primeng/menu';
import { TooltipModule } from 'primeng/tooltip';
import { filter, map } from 'rxjs';

import { AccessService } from '../access/access.service';
import { AuthService } from '../auth/auth.service';
import { APP_NAME } from '../config/client-info';
import { DeviceIndicator } from '../device/device-indicator';
import { DeviceService } from '../device/device.service';
import { UpdateRequired } from '../errors/update-required';
import { HotkeyService } from '../hotkeys/hotkey.service';
import { ShortcutSheet } from '../hotkeys/shortcut-sheet';
import { initials } from '../../shared/utils/text';
import { CommandPalette } from './command-palette';
import { AREAS, FEATURES, featureUrl, routeTrail } from './features';
import { ThemeService } from './theme.service';

const RAIL_KEY = 'omega.sidebar';
/** Màn hình hẹp hơn mức này (máy tính bảng dọc, điện thoại): menu thành ngăn kéo phủ lên trang. */
const NARROW_QUERY = '(max-width: 1023.98px)';

/**
 * Khung ứng dụng sau đăng nhập: thanh bên (thương hiệu, cửa hàng và quầy của máy, menu theo quyền
 * nhóm như máy quầy, tài khoản), thanh trên (vị trí trang, tìm nhanh, ca, sáng/tối). Ctrl+B thu
 * thanh bên thành cột biểu tượng (nhớ trên máy này); màn hình hẹp thì Ctrl+B / nút ☰ mở menu dạng
 * ngăn kéo, chọn mục hoặc Esc thì đóng.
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
    TooltipModule,
    CommandPalette,
    ShortcutSheet,
    DeviceIndicator,
    NgComponentOutlet,
  ],
  templateUrl: './shell.html',
  host: { '(document:keydown.escape)': 'closeDrawer(true)' },
})
export class Shell {
  private readonly auth = inject(AuthService);
  private readonly access = inject(AccessService);
  private readonly devices = inject(DeviceService);
  private readonly document = inject(DOCUMENT);
  protected readonly theme = inject(ThemeService);
  protected readonly hotkeys = inject(HotkeyService);
  protected readonly update = inject(UpdateRequired);
  protected readonly updateText = UpdateRequired.TEXT;
  private readonly router = inject(Router);

  protected readonly appName = APP_NAME;
  /** Thanh bên thu gọn (chỉ biểu tượng) trên màn hình rộng. */
  protected readonly collapsed = signal(readRail());
  /** Màn hình hẹp: thanh bên là ngăn kéo. */
  protected readonly narrow = signal(false);
  protected readonly drawerOpen = signal(false);
  protected readonly railed = computed(() => this.collapsed() && !this.narrow());
  protected readonly paletteOpen = signal(false);
  protected readonly employee = this.auth.employee;
  protected readonly initials = computed(() => initials(this.employee()?.name));
  protected readonly storeLabel = computed(() => this.employee()?.storeName ?? 'Chưa có cửa hàng');
  protected readonly canSell = computed(() => this.access.canAnywhere('SALE_CREATE'));
  /** Thanh ca nạp lười (kèm hộp thoại đếm tiền), chỉ khi người dùng bán hàng được. */
  protected readonly cashBar = signal<Type<unknown> | null>(null);
  protected readonly cashLabel = computed(() => {
    const current = this.devices.current();
    if (current?.status !== 'ACTIVE') {
      return 'Chưa có quầy';
    }
    return current.openSessionId ? current.openSessionId : 'Chưa mở ca';
  });
  /** Màu chip ca: xanh đang mở ca, vàng máy chưa có quầy, xám chưa mở ca (như thanh ca). */
  protected readonly cashState = computed(() => {
    const current = this.devices.current();
    if (current?.status !== 'ACTIVE') {
      return 'none';
    }
    return current.openSessionId ? 'open' : 'closed';
  });

  private readonly url = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map((event) => event.urlAfterRedirects),
    ),
    { initialValue: this.router.url },
  );
  /** Vị trí trang trên thanh trên: "Kho › Tồn kho". */
  protected readonly crumbs = computed(() => routeTrail(this.url()));

  private readonly menuToggle = viewChild<ElementRef<HTMLButtonElement>>('menuToggle');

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
    this.hotkeys.bind('sidebar', () => this.toggleMenu(), destroyRef);
    this.watchWidth(destroyRef);
    this.router.events
      .pipe(
        filter((event) => event instanceof NavigationEnd),
        takeUntilDestroyed(destroyRef),
      )
      .subscribe(() => this.closeDrawer(false));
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
    effect(() => writeRail(this.collapsed()));
  }

  /** Nút ☰ và Ctrl+B: màn hình rộng thì thu/mở thanh bên, hẹp thì mở/đóng ngăn kéo. */
  protected toggleMenu(): void {
    if (!this.narrow()) {
      this.collapsed.update((c) => !c);
    } else if (this.drawerOpen()) {
      this.closeDrawer(true);
    } else {
      this.drawerOpen.set(true);
      setTimeout(() =>
        this.document.querySelector<HTMLElement>('#ob-sidebar .ob-nav-item')?.focus(),
      );
    }
  }

  /** Đóng ngăn kéo menu (màn hình hẹp); `restoreFocus` thì trả con trỏ về nút ☰. */
  protected closeDrawer(restoreFocus: boolean): void {
    if (!this.drawerOpen()) {
      return;
    }
    this.drawerOpen.set(false);
    if (restoreFocus) {
      this.menuToggle()?.nativeElement.focus();
    }
  }

  protected async logout(): Promise<void> {
    this.devices.clear();
    await this.auth.logout();
  }

  private watchWidth(destroyRef: DestroyRef): void {
    const view = this.document.defaultView;
    if (typeof view?.matchMedia !== 'function') {
      return;
    }
    const query = view.matchMedia(NARROW_QUERY);
    const apply = () => {
      this.narrow.set(query.matches);
      if (!query.matches) {
        this.drawerOpen.set(false);
      }
    };
    apply();
    query.addEventListener('change', apply);
    destroyRef.onDestroy(() => query.removeEventListener('change', apply));
  }
}

function readRail(): boolean {
  try {
    return localStorage.getItem(RAIL_KEY) === 'rail';
  } catch {
    return false;
  }
}

function writeRail(rail: boolean): void {
  try {
    if (rail) {
      localStorage.setItem(RAIL_KEY, 'rail');
    } else {
      localStorage.removeItem(RAIL_KEY);
    }
  } catch {
    // trình duyệt không cho lưu: chỉ nhớ trong phiên này
  }
}
