import { Access } from '../../../core/access/access';
import { ALL_PERMISSIONS, storeScoped } from '../../../core/access/permission-catalog';
import type {
  AccessDto,
  AccessRequest,
  EmployeeAccessDto,
  Permission,
  RoleDto,
} from '../../../core/api/model';

/** Một phân công: vai trò tại cửa hàng (`storeId`) hoặc toàn chuỗi (`null`). */
export interface Assignment {
  readonly roleId: string;
  readonly roleName: string;
  readonly storeId: string | null;
}

/** Một quyền lẻ: cộng (`grant`) hoặc trừ, tại cửa hàng hoặc toàn chuỗi (`null`). */
export interface Adjustment {
  readonly permission: Permission;
  readonly storeId: string | null;
  readonly grant: boolean;
}

interface RoleGrant {
  readonly permissions: readonly Permission[];
  readonly storeId: string | null;
  readonly admin: boolean;
}

const appliesTo = (scope: string | null, store: string) => scope === null || scope === store;

/**
 * Quyền thực tế từ phân công và quyền lẻ (AccessMath.compute của máy quầy, cùng luật với máy chủ):
 * Trừ luôn thắng Cộng; Quản trị toàn chuỗi có mọi quyền. Chỉ để xem trước, máy chủ tính lại khi lưu.
 */
export function computeAccess(
  homeStoreId: string | null,
  allStores: readonly string[],
  roles: readonly RoleGrant[],
  adjustments: readonly Adjustment[],
): AccessDto {
  if (roles.some((role) => role.admin && role.storeId === null)) {
    const storePermissions = ALL_PERMISSIONS.filter(storeScoped);
    return {
      admin: true,
      homeStoreId: homeStoreId ?? undefined,
      chain: ALL_PERMISSIONS.filter((p) => !storeScoped(p)),
      stores: Object.fromEntries(allStores.map((store) => [store, storePermissions])),
    };
  }
  const chain = new Set<Permission>();
  for (const role of roles) {
    if (!role.admin) {
      role.permissions.filter((p) => !storeScoped(p)).forEach((p) => chain.add(p));
    }
  }
  const chainAdjustments = adjustments.filter(
    (a) => !storeScoped(a.permission) && a.storeId === null,
  );
  chainAdjustments.filter((a) => a.grant).forEach((a) => chain.add(a.permission));
  chainAdjustments.filter((a) => !a.grant).forEach((a) => chain.delete(a.permission));
  const stores: Record<string, Permission[]> = {};
  for (const store of allStores) {
    const permissions = new Set<Permission>();
    for (const role of roles) {
      if (!role.admin && appliesTo(role.storeId, store)) {
        role.permissions.filter(storeScoped).forEach((p) => permissions.add(p));
      }
    }
    for (const a of adjustments) {
      if (a.grant && storeScoped(a.permission) && appliesTo(a.storeId, store)) {
        permissions.add(a.permission);
      }
    }
    for (const a of adjustments) {
      if (!a.grant && appliesTo(a.storeId, store)) {
        permissions.delete(a.permission);
      }
    }
    if (permissions.size > 0) {
      stores[store] = ALL_PERMISSIONS.filter((p) => permissions.has(p));
    }
  }
  return {
    admin: false,
    homeStoreId: homeStoreId ?? undefined,
    chain: ALL_PERMISSIONS.filter((p) => chain.has(p)),
    stores,
  };
}

/** Có quyền ở mọi cửa hàng (điều kiện để thêm quyền vào vai trò, AccessMath.holdsEverywhere). */
export function holdsEverywhere(
  access: Access,
  permission: Permission,
  allStores: readonly string[],
): boolean {
  if (access.admin) {
    return true;
  }
  if (!storeScoped(permission)) {
    return access.canAnywhere(permission);
  }
  return allStores.length > 0 && allStores.every((store) => access.holdsAt(permission, store));
}

/** Số quyền có ít nhất một ô được đánh dấu ở bảng quyền thực tế (EffectiveGrid). */
export function effectiveCount(access: AccessDto, allStores: readonly string[]): number {
  return effectiveRows(access, allStores, true).length;
}

/** Một dòng của bảng quyền thực tế: cột toàn chuỗi và từng cửa hàng. */
export interface EffectiveRow {
  readonly permission: Permission;
  readonly chain: boolean;
  readonly stores: readonly boolean[];
}

/**
 * Các dòng của bảng "Quyền thực tế theo cửa hàng": quyền toàn chuỗi chỉ đánh dấu cột Toàn chuỗi,
 * quyền gắn cửa hàng đánh dấu cửa hàng dùng được (Access.canAt: quyền "tại cửa hàng gốc" chỉ ở gốc).
 */
export function effectiveRows(
  access: AccessDto,
  allStores: readonly string[],
  heldOnly: boolean,
): EffectiveRow[] {
  const model = new Access(access);
  return ALL_PERMISSIONS.map((permission) => {
    const chain = !storeScoped(permission);
    return {
      permission,
      chain: chain && model.canAnywhere(permission),
      stores: allStores.map((store) => !chain && model.canAt(permission, store)),
    };
  }).filter((row) => !heldOnly || row.chain || row.stores.some(Boolean));
}

/**
 * Bản nháp phân quyền một nhân viên (AccessDraft của máy quầy): thêm, gỡ phân công, quyền lẻ; trả
 * câu lỗi khi không thêm được. Bất biến: mỗi lần sửa trả bản nháp mới (dùng trong signal).
 */
export class AccessDraft {
  private constructor(
    readonly employeeId: string,
    readonly employeeName: string,
    readonly homeStoreId: string | null,
    readonly roles: readonly RoleDto[],
    readonly stores: readonly { readonly storeId: string; readonly name: string }[],
    readonly assignments: readonly Assignment[],
    readonly adjustments: readonly Adjustment[],
    readonly dirty: boolean,
  ) {}

  static of(
    access: EmployeeAccessDto,
    roles: readonly RoleDto[],
    stores: readonly { readonly storeId?: string; readonly name?: string }[],
  ): AccessDraft {
    return new AccessDraft(
      access.employeeId ?? '',
      access.employeeName ?? '',
      access.homeStoreId ?? null,
      roles,
      stores.map((s) => ({ storeId: s.storeId ?? '', name: s.name ?? s.storeId ?? '' })),
      (access.assignments ?? []).map((a) => ({
        roleId: a.roleId ?? '',
        roleName: a.roleName ?? '',
        storeId: a.storeId ?? null,
      })),
      (access.overrides ?? [])
        .filter((o) => !!o.permission)
        .map((o) => ({
          permission: o.permission!,
          storeId: o.storeId ?? null,
          grant: o.grant,
        })),
      false,
    );
  }

  get storeIds(): string[] {
    return this.stores.map((s) => s.storeId);
  }

  scope(storeId: string | null): string {
    return storeId === null
      ? 'Toàn chuỗi'
      : (this.stores.find((s) => s.storeId === storeId)?.name ?? storeId);
  }

  private with(
    assignments: readonly Assignment[],
    adjustments: readonly Adjustment[],
  ): AccessDraft {
    return new AccessDraft(
      this.employeeId,
      this.employeeName,
      this.homeStoreId,
      this.roles,
      this.stores,
      assignments,
      adjustments,
      true,
    );
  }

  /** Thêm phân công; trả câu lỗi (string) hoặc bản nháp mới. */
  addAssignment(role: RoleDto | null | undefined, storeId: string | null): string | AccessDraft {
    if (!role) {
      return 'Vui lòng chọn vai trò';
    }
    if (role.admin && storeId !== null) {
      return 'Quản trị hệ thống chỉ phân công ở phạm vi toàn chuỗi';
    }
    if (this.assignments.some((a) => a.roleId === role.roleId && a.storeId === storeId)) {
      return 'Nhân viên đã có vai trò này ở phạm vi đó';
    }
    return this.with(
      [...this.assignments, { roleId: role.roleId ?? '', roleName: role.name ?? '', storeId }],
      this.adjustments,
    );
  }

  addAdjustment(
    permission: Permission | null | undefined,
    storeId: string | null,
    grant: boolean,
    name: (p: Permission) => string,
  ): string | AccessDraft {
    if (!permission) {
      return 'Vui lòng chọn quyền';
    }
    if (!storeScoped(permission) && storeId !== null) {
      return `Quyền "${name(permission)}" là quyền toàn chuỗi, chỉ đặt ở phạm vi toàn chuỗi`;
    }
    if (this.adjustments.some((a) => a.permission === permission && a.storeId === storeId)) {
      return 'Đã có quyền lẻ này ở phạm vi đó; gỡ trước khi thêm lại';
    }
    return this.with(this.assignments, [...this.adjustments, { permission, storeId, grant }]);
  }

  removeAssignment(assignment: Assignment): AccessDraft {
    return this.with(
      this.assignments.filter((a) => a !== assignment),
      this.adjustments,
    );
  }

  removeAdjustment(adjustment: Adjustment): AccessDraft {
    return this.with(
      this.assignments,
      this.adjustments.filter((a) => a !== adjustment),
    );
  }

  request(): AccessRequest {
    return {
      assignments: this.assignments.map((a) => ({
        roleId: a.roleId,
        ...(a.storeId === null ? {} : { storeId: a.storeId }),
      })),
      overrides: this.adjustments.map((o) => ({
        permission: o.permission,
        grant: o.grant,
        ...(o.storeId === null ? {} : { storeId: o.storeId }),
      })),
    };
  }

  /** Quyền thực tế xem trước, `null` khi có vai trò không còn trong danh sách. */
  preview(): AccessDto | null {
    const grants: RoleGrant[] = [];
    for (const a of this.assignments) {
      const role = this.roles.find((r) => r.roleId === a.roleId);
      if (!role) {
        return null;
      }
      grants.push({ permissions: role.permissions ?? [], storeId: a.storeId, admin: role.admin });
    }
    return computeAccess(this.homeStoreId, this.storeIds, grants, this.adjustments);
  }
}

/** Câu gợi ý cho lỗi chốt chặn phân quyền (AccessErrors.hint), `null` với mã khác. */
export function accessHint(code: string | null | undefined): string | null {
  switch (code) {
    case 'SELF_ACCESS_CHANGE':
      return 'Bạn không tự đổi quyền, cửa hàng gốc hay trạng thái của chính mình được; nhờ một người quản lý khác thực hiện.';
    case 'EMPLOYEE_OUTRANKS':
      return 'Nhân viên này có quyền mà bạn không có. Chỉ người có đủ các quyền đó (hoặc Quản trị hệ thống) mới sửa hồ sơ, đặt lại mật khẩu, đăng xuất hay phân quyền cho họ được.';
    case 'PERMISSION_NOT_HELD':
      return 'Bạn chỉ giao được vai trò, quyền mà mình đang có ở đúng phạm vi đó. Bỏ quyền này ra, hoặc nhờ người có quyền thực hiện.';
    case 'LAST_ADMIN':
      return 'Hãy giao vai trò Quản trị hệ thống cho một người khác đang làm việc trước.';
    case 'ADMIN_ROLE_LOCKED':
      return 'Vai trò Quản trị hệ thống luôn có mọi quyền ở mọi cửa hàng, không sửa hay xoá được.';
    case 'ROLE_IN_USE':
      return 'Gỡ vai trò này khỏi các nhân viên ở màn hình Quản lí nhân viên rồi xoá lại.';
    case 'ROLE_NAME_TAKEN':
      return 'Chọn một tên vai trò khác.';
    default:
      return null;
  }
}
