import { computed, inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { AccessAuditControllerService } from '../../../core/api/endpoints/access-audit-controller/access-audit-controller.service';
import { EmployeeControllerService } from '../../../core/api/endpoints/employee-controller/employee-controller.service';
import { RoleControllerService } from '../../../core/api/endpoints/role-controller/role-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type {
  AccessAuditDto,
  AccessRequest,
  EmployeeAccessDto,
  EmployeeDetailDto,
  EmployeeRequest,
  EmployeeSearchParams,
  EmployeeSummaryDto,
  RoleDto,
  StoreDto,
  TableExportRequest,
} from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { Problem, describe, toProblem } from '../../../core/errors/problem';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { StoresList } from '../../../shared/utils/stores-list';
import { TableExporter } from '../../../shared/utils/table-export';
import { accessHint } from './access-math';

export type EmployeeStatus = 'ACTIVE' | 'INACTIVE' | 'ALL';

export interface EmployeeFilters {
  readonly storeId: string | null;
  readonly status: EmployeeStatus;
}

export const EMPLOYEE_STATUSES: readonly { label: string; value: EmployeeStatus }[] = [
  { label: 'Đang làm việc', value: 'ACTIVE' },
  { label: 'Đã nghỉ việc', value: 'INACTIVE' },
  { label: 'Tất cả', value: 'ALL' },
];

export function employeeParams(
  text: string | null,
  filters: EmployeeFilters,
  page: number,
  size: number,
): EmployeeSearchParams {
  const params: EmployeeSearchParams = { page, size };
  const q = (text ?? '').trim();
  if (q) params.q = q;
  if (filters.storeId) params.storeId = filters.storeId;
  if (filters.status !== 'ALL') params.active = filters.status === 'ACTIVE';
  return params;
}

export function employeeTable(employees: readonly EmployeeSummaryDto[]): TableExportRequest {
  return {
    title: 'Danh sách nhân viên',
    fileName: 'NhanVien.xlsx',
    columns: [
      { name: 'Mã NV' },
      { name: 'Họ tên' },
      { name: 'Chức danh' },
      { name: 'SĐT' },
      { name: 'Cửa hàng' },
      { name: 'Trạng thái' },
      { name: 'Vai trò' },
    ],
    rows: employees.map((e) => [
      e.employeeId ?? null,
      e.name ?? null,
      e.title ?? '',
      e.phoneNumber ?? null,
      e.storeName ?? '',
      e.active ? 'Đang làm' : 'Đã nghỉ',
      (e.roles ?? []).join(', '),
    ]),
  };
}

/** Câu báo lỗi phân quyền: thông báo máy chủ và gợi ý (AccessErrors.explain). */
export function explainAccessError(problem: Problem): { message: string; hint: string | null } {
  return { message: problem.message, hint: accessHint(problem.code) };
}

/** Yêu cầu sửa giữ nguyên hồ sơ, chỉ đổi trạng thái làm việc. */
export function requestOf(e: EmployeeDetailDto, active: boolean): EmployeeRequest {
  return {
    name: e.name ?? '',
    title: e.title || undefined,
    male: e.male,
    dateOfBirth: e.dateOfBirth ?? '',
    phoneNumber: e.phoneNumber ?? '',
    citizenId: e.citizenId ?? '',
    storeId: e.storeId ?? '',
    address: e.address || undefined,
    active,
  };
}

interface EmployeesState {
  /** Hồ sơ đang sửa (`'new'`: thêm nhân viên), `null` khi đóng. */
  editing: EmployeeDetailDto | 'new' | null;
  /** Cửa hàng gốc chọn được của biểu mẫu. */
  homeChoices: { label: string; value: string }[];
  saving: boolean;
  exporting: boolean;
  /** Phân quyền của nhân viên đang xem (tab Phân quyền), tải khi mở tab. */
  access: EmployeeAccessDto | null;
  accessError: string | null;
  audit: AccessAuditDto[] | null;
  auditMore: boolean;
  auditError: string | null;
  /** Phân quyền đang sửa ở hộp thoại Phân quyền. */
  editor: { access: EmployeeAccessDto; roles: RoleDto[] } | null;
}

/**
 * Nhân viên (EmployeesView của máy quầy): hồ sơ, tài khoản (mật khẩu tạm chỉ trả về một lần cho
 * trang, không giữ ở đây), cho thôi việc, phân quyền. Máy chủ kiểm mọi chốt chặn (không tự sửa quyền
 * mình, không đụng người có quyền cao hơn).
 */
export const EmployeesStore = signalStore(
  withState<EmployeesState>({
    editing: null,
    homeChoices: [],
    saving: false,
    exporting: false,
    access: null,
    accessError: null,
    audit: null,
    auditMore: false,
    auditError: null,
    editor: null,
  }),
  withProps(() => {
    const api = inject(EmployeeControllerService);
    const notifier = inject(Notifier);
    const scope = inject(StoreScope);
    const list = new PagedList<EmployeeSummaryDto, EmployeeFilters>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.employeeSearch(employeeParams(query.text, query.filters, page, size), {
              context: silentErrors(),
            }),
          ),
        ),
      { storeId: null, status: 'ACTIVE' },
    );
    const auth = inject(AuthService);
    return {
      _api: api,
      _roles: inject(RoleControllerService),
      _audit: inject(AccessAuditControllerService),
      _notifier: notifier,
      _scope: scope,
      _access: inject(AccessService),
      _auth: auth,
      _exporter: inject(TableExporter),
      _stores: new StoresList(inject(StockControllerService), notifier),
      me: computed(() => auth.employee()?.employeeId ?? null),
      list,
      detail: new DocumentDetail<EmployeeDetailDto>(
        (id) => firstValueFrom(api.employeeGet(id, { context: silentErrors() })),
        (e) => e.employeeId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => {
    const api = store._api;
    const notifier = store._notifier;
    const options = { context: silentErrors() };

    /** Báo lỗi như AccessErrors.report: lỗi chốt chặn kèm gợi ý, lỗi khác thông báo nhanh. */
    const report = (title: string, error: unknown): Problem => {
      const problem = toProblem(error);
      const hint = accessHint(problem.code);
      notifier.error(title, hint ? `${problem.message}\n${hint}` : problem.message);
      return problem;
    };

    async function storeList(): Promise<readonly StoreDto[]> {
      return store._stores.load();
    }

    return {
      report,
      storeList,
      stores: () => store._stores.stores(),
      isMe: (id: string | null | undefined) => !!id && id === store.me(),
      /** Có quyền quản lý nhân viên tại cửa hàng của nhân viên. */
      manageHere: (e: EmployeeDetailDto) => store._scope.canAt('EMPLOYEE_MANAGE', e.storeId),

      open(item: EmployeeSummaryDto): void {
        if (item.employeeId) {
          patchState(store, { access: null, accessError: null, audit: null, auditError: null });
          void store.detail.show(item.employeeId);
        }
      },

      async loadAccess(employeeId: string): Promise<void> {
        patchState(store, { accessError: null });
        try {
          const access = await firstValueFrom(api.employeeAccess(employeeId, options));
          if (store.detail.selectedId() === employeeId) {
            patchState(store, { access });
          }
        } catch (error) {
          patchState(store, { access: null, accessError: describe(toProblem(error)) });
        }
      },

      async loadAudit(employeeId: string): Promise<void> {
        patchState(store, { auditError: null });
        try {
          const page = await firstValueFrom(
            store._audit.accessAuditSearch({ employeeId, page: 0, size: 30 }, options),
          );
          if (store.detail.selectedId() === employeeId) {
            patchState(store, {
              audit: page.content ?? [],
              auditMore: (page.page ?? 0) + 1 < (page.totalPages ?? 0),
            });
          }
        } catch (error) {
          patchState(store, { audit: null, auditError: describe(toProblem(error)) });
        }
      },

      /** Mở biểu mẫu hồ sơ: cửa hàng gốc chọn được là cửa hàng đang hoạt động có quyền quản lý. */
      async startEdit(employee: EmployeeDetailDto | 'new'): Promise<void> {
        if (store.editing()) {
          return;
        }
        try {
          const stores = await storeList();
          const current = employee === 'new' ? null : (employee.storeId ?? null);
          const choices = stores
            .filter(
              (s) =>
                !!s.storeId &&
                ((s.active !== false && store._scope.canAt('EMPLOYEE_MANAGE', s.storeId)) ||
                  s.storeId === current),
            )
            .map((s) => ({ label: s.name ?? s.storeId!, value: s.storeId! }));
          patchState(store, { editing: employee, homeChoices: choices });
        } catch (error) {
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
        }
      },

      closeEdit(): void {
        patchState(store, { editing: null });
      },

      /**
       * Thêm nhân viên: trả mật khẩu tạm cho trang (chỉ hiện một lần), không giữ trong store.
       * Lỗi được ném ra để biểu mẫu hiện theo ô.
       */
      async create(
        request: EmployeeRequest,
      ): Promise<{ employee: EmployeeDetailDto; password: string }> {
        patchState(store, { saving: true });
        try {
          const created = await firstValueFrom(api.employeeCreate(request, options));
          const employee = created.employee!;
          notifier.success(`Đã thêm nhân viên ${employee.name} (${employee.employeeId})`);
          patchState(store, { editing: null });
          await store.detail.created(employee);
          return { employee, password: created.temporaryPassword ?? '' };
        } finally {
          patchState(store, { saving: false });
        }
      },

      /** Lưu hồ sơ; lỗi được ném ra để biểu mẫu hiện theo ô. */
      async update(id: string, request: EmployeeRequest): Promise<EmployeeDetailDto> {
        patchState(store, { saving: true });
        try {
          const saved = await firstValueFrom(api.employeeUpdate(id, request, options));
          notifier.success(`Đã lưu hồ sơ ${saved.name}`);
          patchState(store, { editing: null });
          store.detail.display(saved);
          void store.list.reload();
          return saved;
        } finally {
          patchState(store, { saving: false });
        }
      },

      /** Cho thôi việc / làm việc lại (PUT hồ sơ với trạng thái mới). */
      async setActive(e: EmployeeDetailDto, active: boolean): Promise<boolean> {
        if (store.detail.acting()) {
          return false;
        }
        store.detail.acting.set(true);
        try {
          const saved = await firstValueFrom(
            api.employeeUpdate(e.employeeId!, requestOf(e, active), options),
          );
          notifier.success(
            active ? `Đã cho ${saved.name} làm việc lại` : `Đã cho ${saved.name} thôi việc`,
          );
          store.detail.display(saved);
          void store.list.reload();
          return true;
        } catch (error) {
          report(active ? 'Không cho làm việc lại được' : 'Không cho thôi việc được', error);
          void store.detail.refresh(e.employeeId!);
          return false;
        } finally {
          store.detail.acting.set(false);
        }
      },

      /** Đặt lại mật khẩu: trả mật khẩu tạm cho trang (chỉ hiện một lần), không giữ trong store. */
      async resetPassword(e: EmployeeDetailDto): Promise<string | null> {
        if (store.detail.acting()) {
          return null;
        }
        store.detail.acting.set(true);
        try {
          const reset = await firstValueFrom(api.employeeResetPassword(e.employeeId!, options));
          return reset.temporaryPassword ?? null;
        } catch (error) {
          report('Không đặt lại được mật khẩu', error);
          return null;
        } finally {
          store.detail.acting.set(false);
        }
      },

      /** Mở hộp thoại Phân quyền: phân quyền hiện tại, các vai trò, cửa hàng. */
      async startAccess(employeeId: string): Promise<void> {
        if (store.editor()) {
          return;
        }
        try {
          const [access, roles] = await Promise.all([
            firstValueFrom(api.employeeAccess(employeeId, options)),
            firstValueFrom(store._roles.roleList(options)),
            storeList(),
          ]);
          patchState(store, { editor: { access, roles } });
        } catch (error) {
          notifier.error('Không mở được phân quyền', toProblem(error).message);
        }
      },

      closeAccess(): void {
        patchState(store, { editor: null });
      },

      /** Lưu phân quyền; lỗi trả về để hộp thoại hiện kèm gợi ý. */
      async saveAccess(
        employeeId: string,
        request: AccessRequest,
      ): Promise<EmployeeAccessDto | Problem> {
        patchState(store, { saving: true });
        try {
          const saved = await firstValueFrom(
            api.employeeUpdateAccess(employeeId, request, options),
          );
          notifier.success(`Đã lưu phân quyền của ${saved.employeeName}`);
          patchState(store, { editor: { access: saved, roles: store.editor()?.roles ?? [] } });
          if (store.detail.selectedId() === employeeId) {
            patchState(store, { access: saved, audit: null });
          }
          void store.list.reload();
          return saved;
        } catch (error) {
          return toProblem(error);
        } finally {
          patchState(store, { saving: false });
        }
      },

      async export(): Promise<void> {
        if (store.exporting()) {
          return;
        }
        const query = store.list.query();
        patchState(store, { exporting: true });
        try {
          const all = await collectPages<EmployeeSummaryDto>(async (page) =>
            toPage(
              await firstValueFrom(
                api.employeeSearch(
                  employeeParams(query.text, query.filters, page, MAX_PAGE_SIZE),
                  options,
                ),
              ),
            ),
          );
          const table = employeeTable(all);
          await store._exporter.save(table, table.fileName!);
          notifier.success(`Đã xuất ${all.length} nhân viên ra ${table.fileName}`);
        } catch (error) {
          notifier.error('Không thể xuất file Excel', toProblem(error).message);
        } finally {
          patchState(store, { exporting: false });
        }
      },
    };
  }),
);
