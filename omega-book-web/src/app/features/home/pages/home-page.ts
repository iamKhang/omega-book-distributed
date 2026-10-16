import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ButtonModule } from 'primeng/button';

import { AccessService } from '../../../core/access/access.service';
import { AuthService } from '../../../core/auth/auth.service';
import { DeviceService, deviceLabel } from '../../../core/device/device.service';
import { HOTKEYS, hotkeyLabel } from '../../../core/hotkeys/hotkeys';
import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import { AREAS, FEATURES, featureUrl, fullTitle } from '../../../core/layout/features';
import { formatDate } from '../../../shared/pipes/format';
import { Section } from '../../../shared/ui/section';
import { StatCard, StatTone } from '../../../shared/ui/stat-card';
import { givenName } from '../../../shared/utils/text';
import { HomeFigures, deltaText } from '../data/home-figures';

/** Lối tắt của trang chủ, như HomeController.QUICK của máy quầy. */
const QUICK = [
  'SALES',
  'BILLS',
  'RETURN_CREATE',
  'PRODUCTS',
  'CUSTOMERS',
  'STOCK_LEVELS',
  'PURCHASE_ORDERS',
  'SALES_REPORT',
  'CASH_SESSIONS',
  'VOUCHERS',
];

/** Màu ô chỉ số theo loại số liệu. */
const FIGURE_TONES: Record<string, StatTone> = {
  'kpi-sales': 'accent',
  'kpi-bills': 'info',
  'kpi-cash': 'success',
  'kpi-low-stock': 'warn',
  'kpi-returns': 'danger',
};

/** Phím tắt nhắc trên trang chủ (mã trong HOTKEYS, lời ngắn). */
const TIPS: readonly (readonly [string, string])[] = [
  ['palette', 'Tìm nhanh màn hình'],
  ['help', 'Bảng phím tắt'],
  ['sidebar', 'Ẩn/hiện thanh menu'],
  ['list.refresh', 'Tải lại danh sách'],
];

/** Lời chào theo giờ như máy quầy. */
export function greeting(hour: number): string {
  if (hour < 11) return 'Chào buổi sáng';
  if (hour < 14) return 'Chào buổi trưa';
  if (hour < 18) return 'Chào buổi chiều';
  return 'Chào buổi tối';
}

@Component({
  selector: 'ob-home-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ButtonModule, Section, StatCard],
  providers: [HomeFigures],
  template: `
    <section class="ob-home-hero">
      <div class="min-w-0">
        <p class="ob-home-date">{{ today }}</p>
        <h1 class="ob-home-greeting" data-testid="greeting">{{ hello() }}</h1>
        <p class="ob-home-store"><i class="pi pi-shop" aria-hidden="true"></i>{{ store() }}</p>
      </div>
      @if (primary(); as item) {
        <p-button
          [label]="item.title"
          [icon]="'pi ' + item.icon"
          [routerLink]="item.url"
          styleClass="ob-home-cta"
        />
      }
    </section>

    <div class="ob-home-layout">
      <div class="flex min-w-0 flex-col gap-8">
        @if (figures().length > 0) {
          <section aria-labelledby="figures-title" data-testid="home-figures">
            <div class="ob-home-heading">
              <h2 id="figures-title" class="ob-home-title">Chỉ số hôm nay</h2>
              <p class="ob-note">Chỉ hiện số liệu bạn có quyền xem</p>
            </div>
            <div class="ob-stat-grid">
              @for (f of figures(); track f.id) {
                <ob-stat-card
                  [attr.data-testid]="f.id"
                  [label]="f.label"
                  [icon]="f.icon"
                  [tone]="tone(f.id)"
                  [loading]="f.loading"
                  [value]="f.value"
                  [delta]="f.delta"
                  [deltaText]="f.delta === null ? null : deltaText(f.delta)"
                  [caption]="f.caption"
                />
              }
            </div>
          </section>
        }

        <section aria-labelledby="quick-title">
          <div class="ob-home-heading">
            <h2 id="quick-title" class="ob-home-title">Truy cập nhanh</h2>
          </div>
          <div class="ob-quick-grid">
            @for (item of quick(); track item.key) {
              <a
                class="ob-card ob-card-hover ob-quick"
                [routerLink]="item.url"
                [attr.data-feature]="item.key"
              >
                <span class="ob-quick-icon" aria-hidden="true"
                  ><i class="pi {{ item.icon }}"></i
                ></span>
                <span class="ob-quick-text">
                  <span class="ob-quick-title">{{ item.title }}</span>
                  <span class="ob-quick-area">{{ item.area }}</span>
                </span>
                <i class="pi pi-arrow-right ob-quick-arrow" aria-hidden="true"></i>
              </a>
            }
          </div>
        </section>
      </div>

      <aside class="flex flex-col gap-4" aria-label="Máy này và phím tắt">
        <ob-section title="Máy này" testId="home-device">
          <div class="flex items-center gap-3">
            <span
              class="ob-tile-icon"
              [class.ob-tile-icon-success]="registered()"
              [class.ob-tile-icon-neutral]="!registered()"
              aria-hidden="true"
            >
              <i class="pi pi-desktop"></i>
            </span>
            <p class="min-w-0 font-semibold">{{ device() }}</p>
          </div>
          @if (canManageDevices() && !registered()) {
            <a class="ob-link mt-3 inline-block text-sm" routerLink="/admin/devices"
              >Đăng kí máy làm quầy thu ngân</a
            >
          }
        </ob-section>

        <ob-section title="Phím tắt hữu ích">
          <ul class="flex flex-col gap-2.5 text-sm">
            @for (tip of tips; track tip.id) {
              <li class="flex items-center justify-between gap-3">
                <span class="ob-muted">{{ tip.label }}</span>
                <kbd class="ob-kbd">{{ tip.keys }}</kbd>
              </li>
            }
          </ul>
          <p-button
            footer
            label="Xem tất cả phím tắt"
            icon="pi pi-question-circle"
            [text]="true"
            size="small"
            (onClick)="hotkeys.openSheet()"
          />
        </ob-section>
      </aside>
    </div>
  `,
  styles: `
    .ob-home-hero {
      display: flex;
      flex-wrap: wrap;
      align-items: flex-end;
      justify-content: space-between;
      gap: 1rem 2rem;
      margin-bottom: 2rem;
      padding: 1.75rem 1.75rem 1.5rem;
      border: 1px solid var(--ob-accent-border);
      border-radius: var(--ob-radius-xl);
      background:
        radial-gradient(40rem 14rem at 100% 0%, var(--ob-accent-soft), transparent 70%),
        linear-gradient(180deg, var(--ob-surface), var(--ob-accent-softer));
      box-shadow: var(--ob-shadow-xs);
    }
    .ob-home-date {
      color: var(--ob-accent);
      font-size: var(--ob-text-xs);
      font-weight: 600;
      text-transform: capitalize;
    }
    .ob-home-greeting {
      margin-top: 0.25rem;
      font-size: var(--ob-text-2xl);
      font-weight: 750;
      letter-spacing: -0.025em;
      line-height: 1.2;
    }
    .ob-home-store {
      display: flex;
      align-items: center;
      gap: 0.45rem;
      margin-top: 0.4rem;
      color: var(--ob-text-secondary);
    }
    .ob-home-layout {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      gap: 2rem;
    }
    @media (min-width: 80rem) {
      .ob-home-layout {
        grid-template-columns: minmax(0, 1fr) 20rem;
      }
    }
    .ob-home-heading {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 0.25rem 0.75rem;
      margin-bottom: 0.875rem;
    }
    .ob-home-title {
      font-size: var(--ob-text-md);
      font-weight: 650;
    }
    .ob-quick-grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(15rem, 1fr));
      gap: 0.75rem;
    }
    .ob-quick {
      display: flex;
      align-items: center;
      gap: 0.875rem;
      padding: 0.875rem 1rem;
      color: inherit;
      text-decoration: none;
    }
    .ob-quick-icon {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 2.5rem;
      height: 2.5rem;
      border-radius: var(--ob-radius-md);
      background: var(--ob-accent-soft);
      color: var(--ob-accent);
      font-size: 1.05rem;
    }
    .ob-quick-text {
      display: flex;
      flex: 1;
      flex-direction: column;
      min-width: 0;
      line-height: 1.3;
    }
    .ob-quick-title {
      font-weight: 600;
    }
    .ob-quick-area {
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-xs);
    }
    .ob-quick-arrow {
      color: var(--ob-text-secondary);
      font-size: 0.75rem;
      opacity: 0;
      transform: translateX(-4px);
      transition:
        opacity var(--ob-duration-fast) ease,
        transform var(--ob-duration) var(--ob-ease);
    }
    .ob-quick:hover .ob-quick-arrow,
    .ob-quick:focus-visible .ob-quick-arrow {
      opacity: 1;
      transform: none;
    }
  `,
})
export class HomePage {
  private readonly auth = inject(AuthService);
  private readonly access = inject(AccessService);
  private readonly devices = inject(DeviceService);
  private readonly home = inject(HomeFigures);
  protected readonly hotkeys = inject(HotkeyService);
  protected readonly figures = this.home.figures;
  protected readonly deltaText = deltaText;

  protected readonly today = formatDate(new Date(), 'long');
  protected readonly hello = computed(
    () => `${greeting(new Date().getHours())}, ${givenName(this.auth.employee()?.name)}`,
  );
  protected readonly store = computed(() => this.auth.employee()?.storeName ?? 'Chưa có cửa hàng');
  protected readonly device = computed(() => deviceLabel(this.devices.current()));
  protected readonly registered = this.devices.registered;
  protected readonly canManageDevices = computed(() => this.access.canAnywhere('DEVICE_MANAGE'));
  protected readonly quick = computed(() =>
    QUICK.map((key) => FEATURES.find((f) => f.key === key))
      .filter((f) => f !== undefined)
      .filter((f) => this.access.canAny(f.anyOf))
      .map((f) => ({
        key: f.key,
        title: fullTitle(f),
        area: AREAS.find((a) => a.key === f.area)?.title ?? '',
        icon: f.icon,
        url: featureUrl(f),
      })),
  );
  /** Nút lớn trên đầu trang: Bán hàng nếu bán được. */
  protected readonly primary = computed(() => {
    const sales = this.quick().find((item) => item.key === 'SALES');
    return sales ? { ...sales, title: 'Mở màn hình bán hàng' } : null;
  });
  protected readonly tips = TIPS.flatMap(([id, label]) => {
    const def = HOTKEYS.find((d) => d.id === id);
    return def ? [{ id, label, keys: hotkeyLabel(def) }] : [];
  });

  protected tone(id: string): StatTone {
    return FIGURE_TONES[id] ?? 'accent';
  }

  constructor() {
    this.home.load();
  }
}
