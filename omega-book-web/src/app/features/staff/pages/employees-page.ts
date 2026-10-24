import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { AccessService } from '../../../core/access/access.service';
import { CanDirective } from '../../../core/access/can.directive';
import { permissionName } from '../../../core/access/permission-catalog';
import type { EmployeeDetailDto, EmployeeSummaryDto } from '../../../core/api/model';
import { formatDate } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { EmptyState, LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { AccessEditor } from '../components/access-editor';
import { EffectiveGrid } from '../components/effective-grid';
import { EmployeeFormDialog } from '../components/employee-form-dialog';
import { PasswordDialog, TemporaryPassword } from '../components/password-dialog';
import { effectiveCount } from '../data/access-math';
import { EMPLOYEE_STATUSES, EmployeeFilters, EmployeesStore } from '../data/employees.store';
import { auditLabel, auditTone, initials } from '../data/staff-rules';

export const MANAGE_HINT = 'Cần quyền "Quản lý nhân viên" tại cửa hàng của nhân viên';
export const RESET_HINT =
  'Cần quyền "Quản lý nhân viên" tại cửa hàng của nhân viên; không đặt lại cho chính mình';
export const TERMINATE_HINT =
  'Không tự cho mình thôi việc; cần quyền "Quản lý nhân viên" tại cửa hàng của nhân viên';
export const SELF_ACCESS_HINT = 'Bạn không tự sửa quyền của mình được';

/** Nhân viên (EmployeesView của máy quầy). */
@Component({
  selector: 'ob-employees-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    Badge,
    FormsModule,
    ButtonModule,
    CheckboxModule,
    ConfirmDialogModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TabsModule,
    TagModule,
    TooltipModule,
    AccessEditor,
    CanDirective,
    DetailHeader,
    DocFilters,
    EffectiveGrid,
    EmployeeFormDialog,
    EmptyState,
    ListRow,
    ListView,
    LoadingState,
    PageHeader,
    PasswordDialog,
  ],
  providers: [EmployeesStore, ConfirmationService],
  templateUrl: './employees-page.html',
  styleUrl: './staff-ui.css',
})
export class EmployeesPage {
  protected readonly store = inject(EmployeesStore);
  private readonly confirmation = inject(ConfirmationService);
  private readonly accessService = inject(AccessService);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly statuses = [...EMPLOYEE_STATUSES];
  protected readonly date = formatDate;
  protected readonly initials = initials;
  protected readonly auditLabel = auditLabel;
  protected readonly auditTone = auditTone;
  protected readonly permissionName = permissionName;
  protected readonly effectiveCount = effectiveCount;
  protected readonly MANAGE_HINT = MANAGE_HINT;
  protected readonly RESET_HINT = RESET_HINT;
  protected readonly TERMINATE_HINT = TERMINATE_HINT;
  protected readonly SELF_ACCESS_HINT = SELF_ACCESS_HINT;
  protected readonly tab = signal<'info' | 'access' | 'audit'>('info');
  protected readonly heldOnly = signal(true);
  /** Mật khẩu tạm đang hiện: chỉ ở đây, xoá ngay khi đóng hộp thoại. */
  protected readonly password = signal<TemporaryPassword | null>(null);

  constructor() {
    void this.list.searchNow();
    void this.store.storeList().catch(() => undefined);
  }

  /** Tên vai trò của nhân viên (theo dòng danh sách, như thẻ chi tiết của máy quầy). */
  protected rolesOf(employeeId: string | undefined): string[] {
    return this.list.items().find((i) => i.employeeId === employeeId)?.roles ?? [];
  }

  protected canAudit(): boolean {
    return this.accessService.canAnywhere('ROLE_MANAGE');
  }

  protected setStoreFilter(patch: Partial<DocFilterValue>): void {
    if ('storeId' in patch) {
      void this.list.setFilters({ storeId: patch.storeId ?? null });
    }
  }

  protected setFilters(patch: Partial<EmployeeFilters>): void {
    void this.list.setFilters(patch);
  }

  protected storeFilterValue(): DocFilterValue {
    return {
      status: null,
      supplierId: null,
      from: null,
      to: null,
      storeId: this.list.filters().storeId,
    };
  }

  protected openRow(item: EmployeeSummaryDto): void {
    this.tab.set('info');
    this.store.open(item);
  }

  protected setTab(value: string | number | undefined): void {
    const tab = value === 'access' || value === 'audit' ? value : 'info';
    this.tab.set(tab);
    const id = this.detail.selectedId();
    if (!id) {
      return;
    }
    if (tab === 'access' && !this.store.access()) {
      void this.store.loadAccess(id);
    }
    if (tab === 'audit' && this.canAudit() && !this.store.audit()) {
      void this.store.loadAudit(id);
    }
  }

  protected storeColumns(): { storeId: string; name: string }[] {
    return this.store
      .stores()
      .filter((s) => !!s.storeId)
      .map((s) => ({ storeId: s.storeId!, name: s.name ?? s.storeId! }));
  }

  protected scopeName(storeId: string | null | undefined): string {
    if (!storeId) {
      return 'Toàn chuỗi';
    }
    return this.store.stores().find((s) => s.storeId === storeId)?.name ?? storeId;
  }

  protected showPassword(shown: TemporaryPassword): void {
    this.password.set(shown);
  }

  protected closePassword(): void {
    this.password.set(null);
  }

  protected async resetPassword(e: EmployeeDetailDto): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: 'Đặt lại mật khẩu',
      message: `Đặt lại mật khẩu của ${e.name}? Mật khẩu cũ hết dùng được và phiên đăng nhập đang mở của nhân viên sẽ bị đóng.`,
      acceptLabel: 'Đặt lại mật khẩu',
      danger: true,
    });
    if (!ok) {
      return;
    }
    const password = await this.store.resetPassword(e);
    if (password) {
      this.password.set({
        employeeId: e.employeeId ?? '',
        name: e.name ?? '',
        password,
        message: 'Đã đặt lại mật khẩu.',
      });
    }
  }

  protected async terminate(e: EmployeeDetailDto): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: 'Cho thôi việc',
      message: `Cho ${e.name} thôi việc? Phiên đăng nhập đang mở của nhân viên sẽ bị đóng; nhân viên không đăng nhập được nữa.`,
      acceptLabel: 'Cho thôi việc',
      danger: true,
    });
    if (ok) {
      await this.store.setActive(e, false);
    }
  }

  protected async reactivate(e: EmployeeDetailDto): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: 'Cho làm việc lại',
      message: `Cho ${e.name} làm việc lại? Nhân viên đăng nhập lại được bằng mật khẩu cũ.`,
      acceptLabel: 'Cho làm việc lại',
    });
    if (ok) {
      await this.store.setActive(e, true);
    }
  }
}
