import { Injectable, computed, inject } from '@angular/core';

import type { Permission } from '../api/model';
import { AuthService } from '../auth/auth.service';

/** Quyền của nhân viên đang đăng nhập dưới dạng signal (đổi ngay khi đăng nhập, đăng xuất). */
@Injectable({ providedIn: 'root' })
export class AccessService {
  private readonly auth = inject(AuthService);
  readonly access = this.auth.access;
  readonly admin = computed(() => this.access().admin);

  can(permission: Permission): boolean {
    return this.access().can(permission);
  }

  canAt(permission: Permission, storeId: string | null | undefined): boolean {
    return this.access().canAt(permission, storeId);
  }

  canAnywhere(permission: Permission): boolean {
    return this.access().canAnywhere(permission);
  }

  /** Có ít nhất một quyền (rỗng: ai cũng được), như Feature.allowedFor của máy quầy. */
  canAny(permissions: readonly Permission[]): boolean {
    return this.access().canAny(permissions);
  }
}
