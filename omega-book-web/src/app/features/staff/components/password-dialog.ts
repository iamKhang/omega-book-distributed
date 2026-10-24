import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';

import { Notifier } from '../../../core/errors/notifier';

/** Mật khẩu tạm vừa tạo (thêm nhân viên, đặt lại mật khẩu): chỉ sống tới khi đóng hộp thoại. */
export interface TemporaryPassword {
  readonly employeeId: string;
  readonly name: string;
  readonly password: string;
  readonly message: string;
}

/**
 * Hiện mật khẩu tạm một lần (PasswordDialog của máy quầy). Trang giữ mật khẩu trong một signal của
 * riêng nó và xoá ngay khi đóng; không ghi vào store, nhật kí hay bộ nhớ trình duyệt.
 */
@Component({
  selector: 'ob-password-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, InputTextModule],
  template: `
    <p-dialog
      [header]="shown() ? 'Mật khẩu tạm của ' + shown()!.name : ''"
      [visible]="!!shown()"
      (visibleChange)="$event ? null : closed.emit()"
      [modal]="true"
      [closable]="false"
      [closeOnEscape]="false"
      [style]="{ width: 'min(32rem, 95vw)' }"
      [draggable]="false"
    >
      @if (shown(); as s) {
        <div class="flex flex-col gap-3" data-testid="password-dialog">
          <p class="text-sm">{{ s.message }}</p>
          <label for="temp-password" class="ob-label">Mật khẩu tạm</label>
          <div class="flex gap-2">
            <input
              pInputText
              id="temp-password"
              class="grow font-mono"
              readonly
              autocomplete="off"
              data-testid="temp-password"
              [value]="s.password"
            />
            <p-button
              label="Sao chép"
              icon="pi pi-copy"
              severity="secondary"
              [outlined]="true"
              (onClick)="copy(s.password)"
            />
          </div>
          <p class="ob-callout ob-callout-warn text-sm">
            <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
            Mật khẩu chỉ hiện một lần cho {{ s.name }} ({{ s.employeeId }}). Hãy giao cho nhân viên
            và nhắc đổi mật khẩu sau khi đăng nhập.
          </p>
        </div>
      }
      <ng-template #footer>
        <p-button label="Đã giao mật khẩu" data-testid="password-done" (onClick)="closed.emit()" />
      </ng-template>
    </p-dialog>
  `,
})
export class PasswordDialog {
  readonly shown = input<TemporaryPassword | null>(null);
  readonly closed = output<void>();
  private readonly notifier = inject(Notifier);

  protected async copy(password: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(password);
      this.notifier.info('Đã chép mật khẩu tạm');
    } catch {
      this.notifier.warn('Trình duyệt không cho sao chép', 'Hãy chọn ô mật khẩu rồi chép tay.');
    }
  }
}
