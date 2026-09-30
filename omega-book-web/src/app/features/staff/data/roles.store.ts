import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { AccessAuditControllerService } from '../../../core/api/endpoints/access-audit-controller/access-audit-controller.service';
import { RoleControllerService } from '../../../core/api/endpoints/role-controller/role-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type {
  AccessAuditAction,
  AccessAuditDto,
  AccessAuditSearchParams,
  Permission,
  RoleDto,
} from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { ALL_DATES, DateRange } from '../../../shared/utils/date-range';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoresList } from '../../../shared/utils/stores-list';
import { accessHint, holdsEverywhere } from './access-math';
import { PermissionMatrix, matrixGroups } from './permission-matrix';

export interface AuditFilters extends DateRange {
  readonly action: AccessAuditAction | null;
}

export function auditParams(
  text: string | null,
  filters: AuditFilters,
  page: number,
  size: number,
): AccessAuditSearchParams {
  const params: AccessAuditSearchParams = { page, size };
  const q = (text ?? '').trim().toUpperCase();
  if (q) params.employeeId = q;
  if (filters.action) params.action = filters.action;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}

/** Hộp thoại thêm, sửa tên vai trò đang mở. */
export type RoleDialog = { mode: 'create' } | { mode: 'rename'; role: RoleDto } | null;

interface RolesState {
  loading: boolean;
  error: string | null;
  selectedId: string | null;
  filter: string;
  /** Tăng sau mỗi lần sửa bảng quyền (PermissionMatrix có trạng thái bên trong). */
  version: number;
  busy: boolean;
  dialog: RoleDialog;
  storeIds: string[];
}

/**
 * Vai trò và quyền (RolesView, PermissionMatrix của máy quầy): tích quyền cho từng vai trò rồi lưu
 * một lần; chỉ thêm được quyền người dùng có ở mọi cửa hàng (máy chủ báo PERMISSION_NOT_HELD).
 * Lưu xong đọc lại quyền của chính mình (vai trò của mình có thể vừa đổi) để menu, nút đúng ngay.
 */
export const RolesStore = signalStore(
  withState<RolesState>({
    loading: false,
    error: null,
    selectedId: null,
    filter: '',
    version: 0,
    busy: false,
    dialog: null,
    storeIds: [],
  }),
  withProps(() => {
    const access = inject(AccessService);
    const notifier = inject(Notifier);
    const audit = inject(AccessAuditControllerService);
    const holder: { storeIds: readonly string[] } = { storeIds: [] };
    return {
      _api: inject(RoleControllerService),
      _auth: inject(AuthService),
      _access: access,
      _notifier: notifier,
      _stores: new StoresList(inject(StockControllerService), notifier),
      _holder: holder,
      matrix: new PermissionMatrix(
        () => access.canAnywhere('ROLE_MANAGE'),
        (p) => holdsEverywhere(access.access(), p, holder.storeIds),
      ),
      audit: new PagedList<AccessAuditDto, AuditFilters>(
        async (query, page, size) =>
          toPage(
            await firstValueFrom(
              audit.accessAuditSearch(auditParams(query.text, query.filters, page, size), {
                context: silentErrors(),
              }),
            ),
          ),
        { ...ALL_DATES, action: null },
      ),
    };
  }),
  withComputed((store) => {
    const tick = () => store.version();
    return {
      canManage: computed(() => (tick(), store.matrix.canManage)),
      roles: computed(() => (tick(), store.matrix.roles())),
      selected: computed(() => (tick(), store.matrix.role(store.selectedId()) ?? null)),
      groups: computed(() => matrixGroups(store.filter())),
      dirtyCount: computed(() => (tick(), store.matrix.dirtyRoles().length)),
    };
  }),
  withMethods((store) => {
    const api = store._api;
    const notifier = store._notifier;
    const options = { context: silentErrors() };
    const bump = () => patchState(store, { version: store.version() + 1 });
    const heldEverywhere = (p: Permission) =>
      holdsEverywhere(store._access.access(), p, store._holder.storeIds);

    async function load(select: string | null = store.selectedId()): Promise<void> {
      patchState(store, { loading: true, error: null });
      try {
        const [roles, stores] = await Promise.all([
          firstValueFrom(api.roleList(options)),
          store._stores.load(),
        ]);
        store._holder.storeIds = stores.map((s) => s.storeId ?? '').filter(Boolean);
        store.matrix.setRoles(roles);
        const keep = roles.some((r) => r.roleId === select) ? select : (roles[0]?.roleId ?? null);
        patchState(store, {
          loading: false,
          selectedId: keep,
          storeIds: [...store._holder.storeIds],
        });
        bump();
      } catch (error) {
        patchState(store, { loading: false, error: describe(toProblem(error)) });
      }
    }

    const explain = (error: unknown) => {
      const problem = toProblem(error);
      const hint = accessHint(problem.code);
      return hint ? `${problem.message}\n${hint}` : problem.message;
    };

    return {
      load,
      heldEverywhere,
      select(roleId: string): void {
        patchState(store, { selectedId: roleId });
      },
      setFilter(filter: string): void {
        patchState(store, { filter });
      },
      toggle(roleId: string, permission: Permission, value: boolean): void {
        if (store.matrix.set(roleId, permission, value)) {
          bump();
        }
      },
      toggleGroup(roleId: string, permissions: readonly Permission[]): void {
        const skipped = store.matrix.toggleGroup(roleId, permissions);
        if (skipped > 0) {
          notifier.info(`Bỏ qua ${skipped} quyền bạn chưa có ở mọi cửa hàng`);
        }
        bump();
      },
      discard(): void {
        store.matrix.discard();
        bump();
      },

      /** Lưu lần lượt các vai trò đã sửa (RolesView.saveAll); dừng ở vai trò đầu tiên bị từ chối. */
      async saveAll(): Promise<void> {
        const dirty = store.matrix.dirtyRoles();
        if (store.busy() || dirty.length === 0) {
          return;
        }
        patchState(store, { busy: true });
        const saved: RoleDto[] = [];
        try {
          for (const role of dirty) {
            try {
              const result = await firstValueFrom(
                api.roleUpdate(
                  role.roleId!,
                  {
                    name: role.name ?? '',
                    description: role.description || undefined,
                    permissions: store.matrix.permissionsOf(role.roleId!),
                  },
                  options,
                ),
              );
              saved.push(result);
              store.matrix.saved(result);
            } catch (error) {
              const done =
                saved.length === 0 ? '' : `\n(đã lưu: ${saved.map((r) => r.name).join(', ')})`;
              notifier.warn(
                'Không lưu được quyền',
                `Vai trò "${role.name}": ${explain(error)}${done}`,
              );
              return;
            }
          }
          notifier.success(`Đã lưu quyền của ${saved.length} vai trò`);
        } finally {
          bump();
          patchState(store, { busy: false });
          if (saved.length > 0) {
            // Vai trò của chính mình có thể vừa đổi: đọc lại quyền để menu, nút đúng ngay.
            await store._auth.reload().catch(() => undefined);
          }
        }
      },

      openDialog(dialog: RoleDialog): void {
        patchState(store, { dialog });
      },
      closeDialog(): void {
        patchState(store, { dialog: null });
      },

      /** Thêm vai trò, chép các quyền có ở mọi cửa hàng của vai trò nguồn. Lỗi trả về câu báo. */
      async create(
        name: string,
        description: string,
        copyFrom: string | null,
      ): Promise<string | null> {
        const source = store.matrix.role(copyFrom)?.permissions ?? [];
        const permissions = source.filter(heldEverywhere);
        const skipped = source.length - permissions.length;
        patchState(store, { busy: true });
        try {
          const role = await firstValueFrom(
            api.roleCreate(
              { name: name.trim(), description: description.trim() || undefined, permissions },
              options,
            ),
          );
          store.matrix.saved(role);
          patchState(store, { dialog: null, selectedId: role.roleId ?? null });
          bump();
          notifier.success(`Đã thêm vai trò ${role.name}. Tích các quyền cho vai trò rồi bấm lưu.`);
          if (skipped > 0) {
            notifier.info(`Bỏ qua ${skipped} quyền bạn chưa có ở mọi cửa hàng`);
          }
          return null;
        } catch (error) {
          return explain(error);
        } finally {
          patchState(store, { busy: false });
        }
      },

      /** Đổi tên, mô tả (giữ quyền đã lưu; quyền đang sửa vẫn chờ "Lưu thay đổi"). */
      async rename(role: RoleDto, name: string, description: string): Promise<string | null> {
        patchState(store, { busy: true });
        try {
          const saved = await firstValueFrom(
            api.roleUpdate(
              role.roleId!,
              {
                name: name.trim(),
                description: description.trim() || undefined,
                permissions: role.permissions ?? [],
              },
              options,
            ),
          );
          store.matrix.saved(saved, true);
          patchState(store, { dialog: null });
          bump();
          notifier.success(`Đã lưu vai trò ${saved.name}`);
          return null;
        } catch (error) {
          return explain(error);
        } finally {
          patchState(store, { busy: false });
        }
      },

      async remove(role: RoleDto): Promise<void> {
        patchState(store, { busy: true });
        try {
          await firstValueFrom(api.roleDelete(role.roleId!, options));
          store.matrix.removed(role.roleId!);
          const next = store.matrix.roles()[0]?.roleId ?? null;
          patchState(store, { selectedId: next });
          bump();
          notifier.success(`Đã xoá vai trò ${role.name}`);
        } catch (error) {
          notifier.error('Không xoá được vai trò', explain(error));
        } finally {
          patchState(store, { busy: false });
        }
      },
    };
  }),
);
