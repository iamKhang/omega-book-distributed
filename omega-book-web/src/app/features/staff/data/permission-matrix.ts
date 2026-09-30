import {
  ALL_PERMISSIONS,
  PERMISSION_GROUPS,
  PERMISSION_INFO,
  type PermissionGroup,
} from '../../../core/access/permission-catalog';
import type { Permission, RoleDto } from '../../../core/api/model';

/**
 * Vì sao một ô của bảng quyền không sửa được (PermissionMatrix.Lock của máy quầy):
 * - ADMIN: vai trò Quản trị hệ thống luôn có mọi quyền;
 * - READ_ONLY: người dùng không có quyền "Tạo, sửa, xoá vai trò";
 * - NOT_HELD: thêm quyền mà người dùng không có ở mọi cửa hàng (máy chủ báo PERMISSION_NOT_HELD).
 *   Bỏ quyền thì luôn được; tích lại quyền vai trò vốn có cũng được.
 */
export type MatrixLock = 'NONE' | 'ADMIN' | 'READ_ONLY' | 'NOT_HELD';

export type GroupState = 'ALL' | 'SOME' | 'NONE';

export interface MatrixGroup {
  readonly group: PermissionGroup;
  readonly label: string;
  readonly permissions: readonly Permission[];
}

/** Bỏ dấu, chữ thường, gạch dưới thành khoảng trắng (tìm "ban hang" ra "Bán hàng", "SALE_CREATE"). */
export function fold(text: string | null | undefined): string {
  return (text ?? '')
    .trim()
    .normalize('NFD')
    .replace(/\p{M}+/gu, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .replace(/_/g, ' ')
    .toLowerCase();
}

/** Các nhóm có quyền khớp chữ tìm (tên, mã hoặc tên nhóm: tên nhóm khớp thì hiện cả nhóm). */
export function matrixGroups(filter?: string | null): MatrixGroup[] {
  const needle = fold(filter);
  const result: MatrixGroup[] = [];
  for (const { group, label } of PERMISSION_GROUPS) {
    const groupMatches = needle !== '' && fold(label).includes(needle);
    const permissions = ALL_PERMISSIONS.filter(
      (p) =>
        PERMISSION_INFO[p].group === group &&
        (needle === '' ||
          groupMatches ||
          fold(PERMISSION_INFO[p].name).includes(needle) ||
          fold(p).includes(needle)),
    );
    if (permissions.length > 0) {
      result.push({ group, label, permissions });
    }
  }
  return result;
}

/**
 * Bảng quyền của các vai trò đang sửa (chưa lưu) so với bản trên máy chủ. Có trạng thái bên trong:
 * nơi dùng (RolesStore) tăng một signal phiên bản sau mỗi lần sửa để màn hình vẽ lại.
 */
export class PermissionMatrix {
  private roleMap = new Map<string, RoleDto>();
  private working = new Map<string, Set<Permission>>();

  constructor(
    /** Có quyền sửa vai trò không (đọc mỗi lần: quyền của mình có thể vừa đổi). */
    private readonly manage: () => boolean,
    private readonly heldEverywhere: (permission: Permission) => boolean,
  ) {}

  get canManage(): boolean {
    return this.manage();
  }

  /** Nạp lại các vai trò từ máy chủ, bỏ mọi thay đổi chưa lưu. */
  setRoles(roles: readonly RoleDto[]): void {
    this.roleMap = new Map(roles.map((r) => [r.roleId ?? '', r]));
    this.working = new Map(roles.map((r) => [r.roleId ?? '', new Set(r.permissions ?? [])]));
  }

  /** Một vai trò vừa lưu (thêm mới, đổi tên, lưu quyền). */
  saved(role: RoleDto, keepWorking = false): void {
    const id = role.roleId ?? '';
    this.roleMap.set(id, role);
    if (!keepWorking || !this.working.has(id)) {
      this.working.set(id, new Set(role.permissions ?? []));
    }
  }

  /** Vai trò vừa xoá. */
  removed(roleId: string): void {
    this.roleMap.delete(roleId);
    this.working.delete(roleId);
  }

  roles(): RoleDto[] {
    return [...this.roleMap.values()];
  }

  role(roleId: string | null | undefined): RoleDto | undefined {
    return roleId ? this.roleMap.get(roleId) : undefined;
  }

  has(roleId: string, permission: Permission): boolean {
    return this.working.get(roleId)?.has(permission) ?? false;
  }

  /** Bản đang sửa của vai trò theo thứ tự enum. */
  permissionsOf(roleId: string): Permission[] {
    return ALL_PERMISSIONS.filter((p) => this.has(roleId, p));
  }

  private savedHas(roleId: string, permission: Permission): boolean {
    return (this.roleMap.get(roleId)?.permissions ?? []).includes(permission);
  }

  /** Ô có khác bản đã lưu không. */
  changed(roleId: string, permission: Permission): boolean {
    return (
      this.roleMap.has(roleId) && this.savedHas(roleId, permission) !== this.has(roleId, permission)
    );
  }

  lock(roleId: string, permission: Permission): MatrixLock {
    const role = this.roleMap.get(roleId);
    if (!role) {
      return 'READ_ONLY';
    }
    if (role.admin) {
      return 'ADMIN';
    }
    if (!this.canManage) {
      return 'READ_ONLY';
    }
    if (
      !this.has(roleId, permission) &&
      !this.savedHas(roleId, permission) &&
      !this.heldEverywhere(permission)
    ) {
      return 'NOT_HELD';
    }
    return 'NONE';
  }

  /** Tích/bỏ tích; `false` nếu ô không sửa được (không đổi gì). */
  set(roleId: string, permission: Permission, value: boolean): boolean {
    if (this.lock(roleId, permission) !== 'NONE') {
      return false;
    }
    const permissions = this.working.get(roleId)!;
    if (value) {
      permissions.add(permission);
    } else {
      permissions.delete(permission);
    }
    return true;
  }

  state(roleId: string, permissions: readonly Permission[]): GroupState {
    if (this.roleMap.get(roleId)?.admin) {
      return 'ALL';
    }
    const on = permissions.filter((p) => this.has(roleId, p)).length;
    return on === 0 ? 'NONE' : on === permissions.length ? 'ALL' : 'SOME';
  }

  /** Số quyền đang có trong các quyền đang hiện (Quản trị: mọi quyền). */
  countOn(roleId: string, permissions: readonly Permission[]): number {
    return this.roleMap.get(roleId)?.admin
      ? permissions.length
      : permissions.filter((p) => this.has(roleId, p)).length;
  }

  /** Nhóm có ô sửa được không. */
  groupEditable(roleId: string, permissions: readonly Permission[]): boolean {
    return permissions.some((p) => this.lock(roleId, p) === 'NONE');
  }

  /**
   * Bấm ô chọn cả nhóm (RolesView.toggleGroup): chưa đủ thì chọn các ô sửa được, đủ rồi thì bỏ; không
   * thêm được gì thì bỏ chọn. Trả số ô bỏ qua vì thiếu quyền (để báo).
   */
  toggleGroup(roleId: string, permissions: readonly Permission[]): number {
    const select = this.state(roleId, permissions) !== 'ALL';
    let changed = 0;
    for (const p of permissions) {
      if (this.has(roleId, p) !== select && this.set(roleId, p, select)) {
        changed++;
      }
    }
    const skipped = select
      ? permissions.filter((p) => this.lock(roleId, p) === 'NOT_HELD').length
      : 0;
    if (changed === 0 && select) {
      permissions.forEach((p) => this.set(roleId, p, false));
    }
    return skipped;
  }

  isDirty(roleId?: string): boolean {
    if (roleId !== undefined) {
      const role = this.roleMap.get(roleId);
      return !!role && ALL_PERMISSIONS.some((p) => this.changed(roleId, p));
    }
    return this.roles().some((r) => this.isDirty(r.roleId ?? ''));
  }

  dirtyRoles(): RoleDto[] {
    return this.roles().filter((r) => this.isDirty(r.roleId ?? ''));
  }

  /** Bỏ thay đổi chưa lưu (về như bản trên máy chủ). */
  discard(): void {
    this.setRoles(this.roles());
  }
}
