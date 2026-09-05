import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ButtonModule } from 'primeng/button';

@Component({
  selector: 'ob-not-found',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ButtonModule],
  template: `
    <section class="ob-card mx-auto mt-8 max-w-lg p-8 text-center">
      <h1 class="mb-2 text-2xl font-semibold">Không tìm thấy trang</h1>
      <p class="ob-muted mb-6">Đường dẫn không đúng hoặc màn hình đã được đổi chỗ.</p>
      <p-button label="Về trang chủ" icon="pi pi-home" routerLink="/" />
    </section>
  `,
})
export class NotFound {}
