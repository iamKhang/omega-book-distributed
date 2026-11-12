import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ButtonModule } from 'primeng/button';

@Component({
  selector: 'ob-not-found',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ButtonModule],
  template: `
    <section class="ob-card mx-auto mt-8 max-w-lg p-8 text-center">
      <h1 class="mb-6 text-2xl font-semibold">Không tìm thấy trang</h1>
      <p-button label="Về trang chủ" icon="pi pi-home" routerLink="/" />
    </section>
  `,
})
export class NotFound {}
