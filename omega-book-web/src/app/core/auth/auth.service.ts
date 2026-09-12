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
import { StoredToken, clearToken, readToken, writeToken } from './token-storage';

/**
 * Phiên đăng nhập của tab này: token (bộ nhớ + sessionStorage), nhân viên và quyền. Mọi phần khác
 * đọc qua signal, nên menu, nút, guard cập nhật ngay khi đăng nhập, đăng xuất.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(AuthControllerService);
  private readonly router = inject(Router);

  private readonly tokenState = signal<StoredToken | null>(null);
  private readonly sessionState = signal<SessionDto | null>(null);

  readonly token = computed(() => this.tokenState()?.accessToken ?? null);
  readonly session = this.sessionState.asReadonly();
  readonly isAuthenticated = computed(
    () => this.tokenState() !== null && this.sessionState() !== null,
  );
  readonly employee = computed<EmployeeDto | null>(() => this.sessionState()?.employee ?? null);
  readonly access = computed(() => {
    const access = this.sessionState()?.access;
    return access ? new Access(access) : Access.NONE;
  });

  /**
   * Khôi phục phiên khi mở lại trang (F5) trong cùng tab: token còn hạn thì đọc lại nhân viên, quyền
   * từ máy chủ. Lỗi gì cũng chỉ về trang đăng nhập.
   */
  async restore(): Promise<void> {
    const stored = readToken();
    if (!stored) {
      return;
    }
    this.tokenState.set(stored);
    try {
      const session = await firstValueFrom(this.api.authMe({ context: silentErrors() }));
      this.sessionState.set(session);
    } catch {
      this.clear();
    }
  }

  login(request: LoginRequest): Observable<LoginResponse> {
    return this.api.authLogin(request, { context: silentErrors() }).pipe(
      tap((response) => {
        if (!response.accessToken) {
          throw new Error('Máy chủ không trả token đăng nhập');
        }
        const token: StoredToken = {
          accessToken: response.accessToken,
          expiresAt: response.expiresAt ?? null,
          shiftId: response.shiftId ?? null,
        };
        writeToken(token);
        this.tokenState.set(token);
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

  /** Đăng xuất: đóng phiên ở máy chủ (bỏ qua lỗi mạng), xoá token, về trang đăng nhập. */
  async logout(): Promise<void> {
    if (this.tokenState()) {
      try {
        await firstValueFrom(this.api.authLogout({ context: silentErrors() }));
      } catch (error) {
        if (!(error instanceof HttpErrorResponse)) {
          throw error;
        }
      }
    }
    this.clear();
    clearWorkInProgress();
    await this.router.navigate(['/login']);
  }

  /** Phiên hết hạn hoặc bị đăng xuất từ máy khác (401): xoá phiên, về đăng nhập, nhớ trang đang mở. */
  expire(): void {
    if (!this.tokenState()) {
      return;
    }
    const returnUrl = this.router.url;
    this.clear();
    void this.router.navigate(['/login'], {
      queryParams: returnUrl && !returnUrl.startsWith('/login') ? { returnUrl } : {},
    });
  }

  private clear(): void {
    clearToken();
    this.tokenState.set(null);
    this.sessionState.set(null);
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
