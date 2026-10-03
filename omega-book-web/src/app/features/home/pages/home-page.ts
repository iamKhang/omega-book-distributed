import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AccessService } from '../../../core/access/access.service';
import { AuthService } from '../../../core/auth/auth.service';
import { DeviceService, deviceLabel } from '../../../core/device/device.service';
import { FEATURES, featureUrl, fullTitle } from '../../../core/layout/features';
import { formatDate } from '../../../shared/pipes/format';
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
  imports: [RouterLink],
  providers: [HomeFigures],
  template: `
    <section class="mb-6">
      <h1 class="text-2xl font-semibold" data-testid="greeting">{{ hello() }}</h1>
      <p class="ob-muted">{{ today }} · {{ store() }}</p>
    </section>

    <section class="mb-6 grid gap-4 md:grid-cols-2">
      <article class="ob-card p-4" data-testid="home-device">
        <h2 class="ob-muted mb-1 text-sm">Máy này</h2>
        <p class="text-lg font-semibold">{{ device() }}</p>
        @if (canManageDevices() && !registered()) {
          <a class="ob-link text-sm" routerLink="/admin/devices">Đăng kí máy làm quầy thu ngân</a>
        }
      </article>
    </section>

    @if (figures().length > 0) {
      <section class="mb-6" aria-labelledby="figures-title" data-testid="home-figures">
        <h2 id="figures-title" class="mb-1 font-semibold">Chỉ số hôm nay</h2>
        <p class="ob-note mb-3">Chỉ hiện số liệu bạn có quyền xem</p>
        <div class="ob-report-tiles">
          @for (f of figures(); track f.id) {
            <article class="ob-tile" [attr.data-testid]="f.id" [attr.aria-busy]="f.loading">
              <span class="ob-tile-label">
                <i class="pi {{ f.icon }} ob-accent mr-1" aria-hidden="true"></i>{{ f.label }}
              </span>
              <span class="ob-tile-value">{{ f.loading ? '…' : f.value }}</span>
              <span class="ob-tile-delta">
                @if (f.delta !== null) {
                  <span
                    class="ob-delta"
                    [class.ob-delta-better]="f.delta > 0"
                    [class.ob-delta-worse]="f.delta < 0"
                  >
                    <i
                      class="pi {{
                        f.delta > 0 ? 'pi-arrow-up' : f.delta < 0 ? 'pi-arrow-down' : 'pi-minus'
                      }}"
                      aria-hidden="true"
                    ></i>
                    {{ deltaText(f.delta) }}
                  </span>
                }
                <span class="ob-muted">{{ f.caption }}</span>
              </span>
            </article>
          }
        </div>
      </section>
    }

    <section aria-labelledby="quick-title">
      <h2 id="quick-title" class="mb-3 font-semibold">Truy cập nhanh</h2>
      <div class="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
        @for (item of quick(); track item.key) {
          <a class="ob-card ob-quick" [routerLink]="item.url" [attr.data-feature]="item.key">
            <i class="pi {{ item.icon }} text-xl ob-accent" aria-hidden="true"></i>
            <span>{{ item.title }}</span>
          </a>
        }
      </div>
    </section>
  `,
})
export class HomePage {
  private readonly auth = inject(AuthService);
  private readonly access = inject(AccessService);
  private readonly devices = inject(DeviceService);
  private readonly home = inject(HomeFigures);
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
      .map((f) => ({ key: f.key, title: fullTitle(f), icon: f.icon, url: featureUrl(f) })),
  );

  constructor() {
    this.home.load();
  }
}
