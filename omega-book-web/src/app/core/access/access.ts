import type { AccessDto, Permission } from '../api/model';
import { PERMISSION_SCOPES } from './permission-scopes';

/**
 * Quyền thực tế của nhân viên đang đăng nhập; cùng cách hiểu với AccessDto của Java
 * (can, canAt, canAnywhere, storesWith) để menu, nút, route ẩn hiện đúng như máy quầy.
 * Máy chủ vẫn kiểm quyền ở mọi yêu cầu.
 */
export class Access {
  static readonly NONE = new Access({ admin: false, chain: [], stores: {} });

  readonly admin: boolean;
  readonly homeStoreId: string | null;
  private readonly chain: ReadonlySet<Permission>;
  private readonly stores: ReadonlyMap<string, ReadonlySet<Permission>>;

  constructor(dto: AccessDto) {
    this.admin = dto.admin;
    this.homeStoreId = dto.homeStoreId ?? null;
    this.chain = new Set(dto.chain ?? []);
    this.stores = new Map(
      Object.entries(dto.stores ?? {})
        .filter(([, permissions]) => permissions.length > 0)
        .map(([store, permissions]) => [store, new Set(permissions)]),
    );
  }

  /** Có quyền ở cửa hàng gốc (với quyền gắn cửa hàng) hoặc ở toàn chuỗi. */
  can(permission: Permission): boolean {
    return PERMISSION_SCOPES[permission] === 'CHAIN'
      ? this.chain.has(permission)
      : this.canAt(permission, this.homeStoreId);
  }

  /** Có quyền tại một cửa hàng. Quyền "tại cửa hàng gốc" chỉ đúng ở cửa hàng gốc. */
  canAt(permission: Permission, storeId: string | null | undefined): boolean {
    const scope = PERMISSION_SCOPES[permission];
    if (scope === 'CHAIN') {
      return this.chain.has(permission);
    }
    if (!storeId || (scope === 'HOME' && storeId !== this.homeStoreId)) {
      return false;
    }
    return this.stores.get(storeId)?.has(permission) ?? false;
  }

  /** Có quyền ở ít nhất một nơi dùng được (để mở màn hình). */
  canAnywhere(permission: Permission): boolean {
    switch (PERMISSION_SCOPES[permission]) {
      case 'CHAIN':
        return this.chain.has(permission);
      case 'HOME':
        return this.canAt(permission, this.homeStoreId);
      case 'STORE':
        return [...this.stores.values()].some((set) => set.has(permission));
    }
  }

  /** Có ít nhất một trong các quyền (danh sách rỗng: ai đăng nhập cũng được). */
  canAny(permissions: readonly Permission[]): boolean {
    return permissions.length === 0 || permissions.some((p) => this.canAnywhere(p));
  }

  /** Các cửa hàng có một quyền gắn cửa hàng, theo thứ tự mã. */
  /**
   * Quyền có trong phân quyền ở một cửa hàng, không xét giới hạn "tại cửa hàng gốc" (để xét giao
   * quyền cho người khác, như AccessMath.holds của máy quầy). Quyền toàn chuỗi: có ở toàn chuỗi.
   */
  holdsAt(permission: Permission, storeId: string): boolean {
    if (this.admin) {
      return true;
    }
    if (PERMISSION_SCOPES[permission] === 'CHAIN') {
      return this.chain.has(permission);
    }
    return this.stores.get(storeId)?.has(permission) ?? false;
  }

  storesWith(permission: Permission): string[] {
    return [...this.stores.keys()].filter((store) => this.canAt(permission, store)).sort();
  }
}
