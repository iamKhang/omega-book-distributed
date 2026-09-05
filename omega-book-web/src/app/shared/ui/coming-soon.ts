import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ButtonModule } from 'primeng/button';

import { FEATURES, areaOf, fullTitle } from '../../core/layout/features';

const PHASES: Record<string, string> = {
  W1: 'Bán hàng, thanh toán, in hoá đơn, thanh ca thu ngân',
  W2: 'Hàng hoá, khách hàng, nhà cung cấp, thương hiệu',
  W3: 'Đơn hàng, đổi trả, hoàn tiền',
  W4: 'Mua hàng và kho',
  W5: 'Khuyến mãi và voucher',
  W6: 'Nhân sự, quỹ tiền mặt, đối soát thanh toán',
  W7: 'Thống kê',
  W8: 'Quản trị hệ thống',
};

/** Màn hình chưa chuyển sang web: cho biết giai đoạn sẽ làm, nhắc dùng máy quầy JavaFX trong lúc chờ. */
@Component({
  selector: 'ob-coming-soon',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ButtonModule],
  template: `
    @let info = feature();
    <section class="ob-card mx-auto mt-8 max-w-xl p-8 text-center">
      <i class="pi pi-hammer mb-3 text-4xl ob-accent" aria-hidden="true"></i>
      <p class="ob-muted text-sm">{{ area() }}</p>
      <h1 class="mb-2 text-2xl font-semibold">{{ title() }}</h1>
      @if (info) {
        <p class="mb-1">
          Màn hình này đang được chuyển sang web ở giai đoạn
          <strong data-testid="phase">{{ info.phase }}</strong>.
        </p>
        <p class="ob-muted mb-6 text-sm">{{ phaseText() }}</p>
      }
      <p class="ob-muted mb-6 text-sm">Trong lúc chờ, dùng máy quầy JavaFX cho chức năng này.</p>
      <p-button label="Về trang chủ" icon="pi pi-home" routerLink="/" />
    </section>
  `,
})
export class ComingSoon {
  private readonly route = inject(ActivatedRoute);
  protected readonly feature = computed(() => {
    const key: unknown = this.route.snapshot.data['feature'];
    return FEATURES.find((item) => item.key === key) ?? null;
  });
  protected readonly title = computed(() => {
    const info = this.feature();
    return info ? fullTitle(info) : 'Chức năng';
  });
  protected readonly area = computed(() => {
    const info = this.feature();
    return info ? areaOf(info.area).title : '';
  });
  protected readonly phaseText = computed(() => PHASES[this.feature()?.phase ?? ''] ?? '');
}
