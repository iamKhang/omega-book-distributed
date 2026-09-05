import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ToastModule } from 'primeng/toast';

@Component({
  selector: 'ob-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, ToastModule],
  template: `
    <a class="ob-skip" href="#main">Bỏ qua tới nội dung</a>
    <router-outlet />
    <p-toast key="app" position="top-right" />
  `,
})
export class App {}
