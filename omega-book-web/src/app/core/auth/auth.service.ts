import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, firstValueFrom, map, tap } from 'rxjs';

import { AuthControllerService } from '../api/endpoints/auth-controller/auth-controller.service';
import type {
  ChangePasswordRequest,
  EmployeeDto,
  LoginRequest,
  LoginResponse,
  SessionDto,
} from '../api/model';
import { Access } from '../access/access';
import { silentErrors } from '../errors/http-context';
import { hasCookie } from './cookies';

/** Cookie đọc được do máy chủ đặt khi đăng nhập web (không mang token): có thì hỏi lại phiên khi mở trang. */
export const SIGNED_IN_COOKIE = 'OMEGA_SIGNED_IN';
/** Cookie chống CSRF (token đôi); Angular gửi lại trong header `X-XSRF-TOKEN`. */
export const XSRF_COOKIE = 'XSRF-TOKEN';
export const XSRF_HEADER = 'X-XSRF-TOKEN';

/**
 * Phiên đăng nhập: nhân viên và quyền. Token (JWT) nằm trong cookie HttpOnly `OMEGA_SESSION` do máy
 * chủ đặt, JavaScript không đọc được và không lưu ở đâu cả; trình duyệt tự gửi kèm mọi yêu cầu
 * `/api` cùng nguồn. Mọi phần khác đọc qua signal, nên menu, nút, guard cập nhật ngay khi đăng
 * nhập, đăng xuất.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(AuthControllerService);
  private readonly router = inject(Router);

  private readonly sessionState = signal<SessionDto | null>(null);

  readonly session = this.sessionState.asReadonly();

  /**
   * Đã bấm đăng xuất (hoặc phiên vừa hết) và chưa đăng nhập lại: trang đang đóng có thể còn yêu cầu
   * đổi dữ liệu đang chờ gửi (báo giá lại, lưu tạm…). Gửi lúc này máy chủ chỉ trả lỗi (cookie phiên
   * đã xoá), nên `apiInterceptor` bỏ chúng.
   */
  private readonly signedOutState = signal(false);
  readonly signedOut = this.signedOutState.asReadonly();
  readonly isAuthenticated = computed(() => this.sessionState() !== null);
  readonly employee = computed<EmployeeDto | null>(() => this.sessionState()?.employee ?? null);
  readonly access = computed(() => {
    const access = this.sessionState()?.access;
    return access ? new Access(access) : Access.NONE;
  });

  /**
   * Mở trang (kể cả F5, thẻ mới): còn cookie báo đã đăng nhập thì đọc lại nhân viên, quyền từ máy
   * chủ bằng cookie phiên; lỗi gì cũng chỉ về trang đăng nhập (401 thì máy chủ xoá cookie). Chưa có
   * cookie chống CSRF thì xin trước, để yêu cầu đổi dữ liệu đầu tiên (đăng nhập) gửi được header.
   */
  async restore(): Promise<void> {
    if (hasCookie(SIGNED_IN_COOKIE)) {
      try {
        const session = await firstValueFrom(this.api.authMe({ context: silentErrors() }));
        this.signedOutState.set(false);
        this.sessionState.set(session);
      } catch {
        this.sessionState.set(null);
      }
    }
    if (!hasCookie(XSRF_COOKIE)) {
      try {
        await firstValueFrom(this.api.authCsrf({ context: silentErrors() }));
      } catch {
        // mất mạng: đăng nhập sẽ báo lỗi kết nối
      }
    }
  }

  login(request: LoginRequest): Observable<LoginResponse> {
    return this.api.authLogin(request, { context: silentErrors() }).pipe(
      tap((response) => {
        this.signedOutState.set(false);
        this.sessionState.set({
          shiftId: response.shiftId,
          employee: response.employee,
          access: response.access,
        });
      }),
    );
  }

  changePassword(request: ChangePasswordRequest): Observable<void> {
    return this.api
      .authChangePassword(request, { context: silentErrors() })
      .pipe(map(() => undefined));
  }

  /** Đọc lại quyền (sau khi được phân quyền lại). */
  async reload(): Promise<void> {
    const session = await firstValueFrom(this.api.authMe());
    this.sessionState.set(session);
  }

  /**
   * Đăng xuất: đóng phiên ở máy chủ, máy chủ xoá cookie phiên (bỏ qua lỗi mạng: phiên vẫn bị xoá ở
   * trang này), xoá đơn đang lập, về trang đăng nhập.
   */
  async logout(): Promise<void> {
    this.signedOutState.set(true);
    if (this.sessionState()) {
      try {
        await firstValueFrom(this.api.authLogout({ context: silentErrors() }));
      } catch (error) {
        if (!(error instanceof HttpErrorResponse)) {
          throw error;
        }
      }
    }
    this.sessionState.set(null);
    clearWorkInProgress();
    await this.router.navigate(['/login']);
  }

  /** Phiên hết hạn hoặc bị đăng xuất từ máy khác (401): xoá phiên, về đăng nhập, nhớ trang đang mở. */
  expire(): void {
    if (!this.sessionState()) {
      return;
    }
    const returnUrl = this.router.url;
    this.signedOutState.set(true);
    this.sessionState.set(null);
    void this.router.navigate(['/login'], {
      queryParams: returnUrl && !returnUrl.startsWith('/login') ? { returnUrl } : {},
    });
  }
}

/**
 * Đăng xuất chủ động: bỏ đơn đang lập giữ trong thẻ trình duyệt (`omega.sales.*`, có tên, số điện
 * thoại khách) để người sau dùng chung máy không thấy. Hết phiên (401) thì giữ để đăng nhập lại
 * vẫn còn đơn.
 */
function clearWorkInProgress(): void {
  try {
    const storage = globalThis.sessionStorage;
    for (let i = storage.length - 1; i >= 0; i--) {
      const key = storage.key(i);
      if (key?.startsWith('omega.sales.')) {
        storage.removeItem(key);
      }
    }
  } catch {
    // trình duyệt chặn sessionStorage: không có gì để xoá
  }
}
