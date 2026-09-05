import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterNextRender,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { FormField, form, required } from '@angular/forms/signals';
import { ActivatedRoute, Router } from '@angular/router';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';

import { AuthService } from '../../../core/auth/auth.service';
import { APP_NAME, CLIENT_VERSION } from '../../../core/config/client-info';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { UpdateRequired } from '../../../core/errors/update-required';
import {
  MESSAGES,
  rememberId,
  rememberedId,
  safeReturnUrl,
  validateChange,
} from '../data/login-rules';

interface LoginModel {
  employeeId: string;
  password: string;
}

interface ChangeModel {
  employeeId: string;
  currentPassword: string;
  newPassword: string;
  confirmPassword: string;
}

/** Đăng nhập, đổi mật khẩu: cùng câu chữ và quy tắc với máy quầy JavaFX. */
@Component({
  selector: 'ob-login-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormField, ButtonModule, InputTextModule, MessageModule, ConfirmDialogModule],
  providers: [ConfirmationService],
  templateUrl: './login-page.html',
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly confirm = inject(ConfirmationService);
  private readonly notifier = inject(Notifier);
  protected readonly update = inject(UpdateRequired);

  protected readonly appName = APP_NAME;
  protected readonly version = CLIENT_VERSION;
  protected readonly server = location.origin;
  protected readonly features = [
    { icon: 'pi-shopping-cart', text: 'Bán hàng nhanh, in hoá đơn ngay tại quầy' },
    { icon: 'pi-shop', text: 'Tồn kho, chuyển kho, kiểm kê theo từng cửa hàng' },
    { icon: 'pi-chart-line', text: 'Báo cáo doanh thu, quỹ tiền mặt cho cả chuỗi' },
  ];

  protected readonly mode = signal<'login' | 'change'>('login');
  protected readonly busy = signal(false);
  protected readonly submitted = signal(false);
  protected readonly loginError = signal<string | null>(null);
  protected readonly changeError = signal<string | null>(null);

  protected readonly loginModel = signal<LoginModel>({ employeeId: rememberedId(), password: '' });
  protected readonly loginForm = form(this.loginModel, (path) => {
    required(path.employeeId, { message: MESSAGES.employeeIdRequired });
    required(path.password, { message: MESSAGES.passwordRequired });
  });

  protected readonly changeModel = signal<ChangeModel>({
    employeeId: '',
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
  });
  protected readonly changeForm = form(this.changeModel);

  private readonly idInput = viewChild<ElementRef<HTMLInputElement>>('idInput');
  private readonly passwordInput = viewChild<ElementRef<HTMLInputElement>>('passwordInput');
  private readonly changeIdInput = viewChild<ElementRef<HTMLInputElement>>('changeIdInput');

  constructor() {
    afterNextRender(() => this.focusFirst());
  }

  /** Lỗi của ô mã nhân viên (sau khi bấm đăng nhập). */
  protected idError(): string | null {
    if (!this.submitted()) {
      return null;
    }
    return this.loginModel().employeeId.trim() === '' ? MESSAGES.employeeIdRequired : null;
  }

  /** Lỗi ô mật khẩu: chỉ hiện khi mã nhân viên đã có, như máy quầy báo từng lỗi một. */
  protected passwordError(): string | null {
    if (!this.submitted() || this.idError()) {
      return null;
    }
    return this.loginModel().password === '' ? MESSAGES.passwordRequired : null;
  }

  protected onLogin(event?: Event): void {
    event?.preventDefault();
    if (this.busy()) {
      return;
    }
    this.submitted.set(true);
    this.loginError.set(null);
    const id = this.loginModel().employeeId.trim();
    const password = this.loginModel().password;
    if (id === '') {
      this.idInput()?.nativeElement.focus();
      return;
    }
    if (password === '') {
      this.focusPassword();
      return;
    }
    this.login(id, password, false);
  }

  private login(employeeId: string, password: string, force: boolean): void {
    this.busy.set(true);
    this.auth.login({ employeeId, password, force }).subscribe({
      next: () => {
        rememberId(employeeId);
        this.busy.set(false);
        this.loginModel.update((m) => ({ ...m, password: '' }));
        void this.router.navigateByUrl(
          safeReturnUrl(this.route.snapshot.queryParamMap.get('returnUrl')),
        );
      },
      error: (error: unknown) => {
        this.busy.set(false);
        const problem = toProblem(error);
        if (problem.code === 'ALREADY_LOGGED_IN' && !force) {
          this.confirm.confirm({
            header: MESSAGES.alreadyLoggedInTitle,
            message: `${MESSAGES.alreadyLoggedIn} ${MESSAGES.alreadyLoggedInDetail}`,
            icon: 'pi pi-exclamation-triangle',
            acceptLabel: MESSAGES.loginHere,
            rejectLabel: 'Huỷ',
            rejectButtonStyleClass: 'p-button-secondary p-button-text',
            accept: () => this.login(employeeId, password, true),
          });
          return;
        }
        if (problem.code === 'CLIENT_UPDATE_REQUIRED') {
          this.loginModel.update((m) => ({ ...m, password: '' }));
          this.update.raise(problem.message);
          return;
        }
        this.loginError.set(problem.message ? describe(problem) : problem.title);
        this.focusPassword(true);
      },
    });
  }

  protected showChangePassword(): void {
    this.changeModel.set({
      employeeId: this.loginModel().employeeId.trim(),
      currentPassword: '',
      newPassword: '',
      confirmPassword: '',
    });
    this.changeError.set(null);
    this.mode.set('change');
    setTimeout(() => this.changeIdInput()?.nativeElement.focus());
  }

  protected showLogin(): void {
    this.mode.set('login');
    setTimeout(() => this.focusFirst());
  }

  protected onChangePassword(event?: Event): void {
    event?.preventDefault();
    if (this.busy()) {
      return;
    }
    const value = this.changeModel();
    const id = value.employeeId.trim();
    const problem = validateChange(
      id,
      value.currentPassword,
      value.newPassword,
      value.confirmPassword,
    );
    if (problem) {
      this.changeError.set(problem);
      return;
    }
    this.changeError.set(null);
    this.busy.set(true);
    this.auth
      .changePassword({
        employeeId: id,
        currentPassword: value.currentPassword,
        newPassword: value.newPassword,
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.notifier.success(MESSAGES.changed);
          this.loginModel.set({ employeeId: id, password: '' });
          this.submitted.set(false);
          this.showLogin();
        },
        error: (error: unknown) => {
          this.busy.set(false);
          const p = toProblem(error);
          this.changeError.set(MESSAGES.changeFailed + (p.message ? describe(p) : p.title));
        },
      });
  }

  private focusFirst(): void {
    if (this.loginModel().employeeId.trim() === '') {
      this.idInput()?.nativeElement.focus();
    } else {
      this.focusPassword();
    }
  }

  private focusPassword(select = false): void {
    const input = this.passwordInput()?.nativeElement;
    input?.focus();
    if (select) {
      input?.select();
    }
  }
}
