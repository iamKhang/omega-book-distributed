import { Injectable, computed, inject } from '@angular/core';

import type { Permission, StoreDto } from '../../core/api/model';
import { AccessService } from '../../core/access/access.service';
import { AuthService } from '../../core/auth/auth.service';

/**
 * Cửa hàng theo quyền của người đăng nhập (Stores của máy quầy): cửa hàng gốc (nơi lập, nhận, đếm
 * chứng từ), các cửa hàng xem được (lọc theo cửa hàng khi xem được ở hơn một nơi).
 */
@Injectable({ providedIn: 'root' })
export class StoreScope {
  private readonly access = inject(AccessService);
  private readonly auth = inject(AuthService);

  readonly home = computed(() => this.access.access().homeStoreId);
  readonly homeName = computed(() => this.auth.employee()?.storeName ?? null);

  isHome(storeId: string | null | undefined): boolean {
    return !!storeId && storeId === this.home();
  }

  canAt(permission: Permission, storeId: string | null | undefined): boolean {
    return this.access.canAt(permission, storeId);
  }

  /** Xem được ở hơn một cửa hàng: có bộ lọc cửa hàng. */
  canChoose(view: Permission): boolean {
    return this.access.access().storesWith(view).length > 1;
  }

  /** Cửa hàng xem mặc định: cửa hàng gốc nếu có quyền xem ở đó, không thì cửa hàng đầu tiên có quyền. */
  defaultStore(view: Permission): string | null {
    const home = this.home();
    const stores = this.access.access().storesWith(view);
    return home === null || stores.length === 0 || stores.includes(home) ? home : stores[0];
  }

  /** Lựa chọn cửa hàng của bộ lọc: các cửa hàng có quyền xem, theo thứ tự máy chủ trả về. */
  choices(view: Permission, stores: readonly StoreDto[]): { label: string; value: string }[] {
    return stores
      .filter((s) => !!s.storeId && this.canAt(view, s.storeId))
      .map((s) => ({ label: s.name ?? s.storeId!, value: s.storeId! }));
  }
}
