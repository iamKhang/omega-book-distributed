import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { IconFieldModule } from 'primeng/iconfield';
import { InputIconModule } from 'primeng/inputicon';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { AccessService } from '../../../core/access/access.service';
import { PERMISSION_INFO, SCOPE_LABELS, scopeHint } from '../../../core/access/permission-catalog';
import { PERMISSION_SCOPES } from '../../../core/access/permission-scopes';
import type { AccessAuditDto, Permission, RoleDto } from '../../../core/api/model';
import { Notifier } from '../../../core/errors/notifier';
import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import { formatDate } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { DateRangeFilter } from '../../../shared/ui/date-range-filter';
import { ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { SaveBar } from '../../../shared/ui/save-bar';
import { EmptyState, ErrorState, LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { DateRange } from '../../../shared/utils/date-range';
import { RoleDialog } from '../components/role-dialog';
import { accessHint } from '../data/access-math';
import { AuditFilters, RolesStore } from '../data/roles.store';
import { AUDIT_ACTIONS, auditLabel, auditTone } from '../data/staff-rules';

/** Vai trò và quyền, nhật ký phân quyền (RolesView, AuditView của máy quầy). */
@Component({
  selector: 'ob-roles-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    SaveBar,
    FormsModule,
    ButtonModule,
    CheckboxModule,
    ConfirmDialogModule,
    IconFieldModule,
    InputIconModule,
    InputTextModule,
    SelectModule,
    TableModule,
    TabsModule,
    TagModule,
    TooltipModule,
    Badge,
    DateRangeFilter,
    EmptyState,
    ErrorState,
    ListView,
    LoadingState,
    PageHeader,
    RoleDialog,
  ],
  providers: [RolesStore, ConfirmationService],
  templateUrl: './roles-page.html',
  styleUrl: './roles-page.css',
})
export class RolesPage {
  protected readonly store = inject(RolesStore);
  private readonly confirmation = inject(ConfirmationService);
  private readonly accessService = inject(AccessService);
  private readonly notifier = inject(Notifier);
  protected readonly matrix = this.store.matrix;
  protected readonly info = PERMISSION_INFO;
  protected readonly hint = scopeHint;
  protected readonly date = formatDate;
  protected readonly auditLabel = auditLabel;
  protected readonly auditTone = auditTone;
  protected readonly actionOptions = [
    { label: 'Hành động: Tất cả', value: null },
    ...AUDIT_ACTIONS.map((a) => ({ label: a.label, value: a.value })),
  ];
  protected readonly tab = signal<'roles' | 'audit'>('roles');
  private auditLoaded = false;

  constructor() {
    void this.store.load();
    inject(HotkeyService).bind(
      'list.refresh',
      () => {
        if (this.tab() === 'roles') {
          void this.reloadAsked();
        }
      },
      inject(DestroyRef),
    );
  }

  protected canAudit(): boolean {
    return this.accessService.canAnywhere('ROLE_MANAGE');
  }

  protected setTab(value: string | number | undefined): void {
    const tab = value === 'audit' ? 'audit' : 'roles';
    this.tab.set(tab);
    if (tab === 'audit' && !this.auditLoaded) {
      this.auditLoaded = true;
      void this.store.audit.searchNow();
    }
  }

  protected scopeLabel(permission: Permission): string {
    return SCOPE_LABELS[PERMISSION_SCOPES[permission]];
  }

  protected meta(role: RoleDto): string {
    this.store.version();
    const dirty = this.matrix.isDirty(role.roleId ?? '');
    const count = role.admin
      ? 'Mọi quyền'
      : `${this.matrix.permissionsOf(role.roleId ?? '').length} quyền`;
    return `${count} · ${role.assignmentCount} phân công${dirty ? ' · chưa lưu' : ''}`;
  }

  protected dirty(role: RoleDto): boolean {
    this.store.version();
    return this.matrix.isDirty(role.roleId ?? '');
  }

  protected has(role: RoleDto, p: Permission): boolean {
    this.store.version();
    return role.admin || this.matrix.has(role.roleId ?? '', p);
  }

  protected lock(role: RoleDto, p: Permission): string {
    this.store.version();
    return this.matrix.lock(role.roleId ?? '', p);
  }

  protected flag(role: RoleDto, p: Permission): string {
    this.store.version();
    const id = role.roleId ?? '';
    if (this.matrix.lock(id, p) === 'NOT_HELD') {
      return 'Bạn chưa có ở mọi cửa hàng';
    }
    if (this.matrix.changed(id, p)) {
      return this.matrix.has(id, p) ? 'Thêm, chưa lưu' : 'Bỏ, chưa lưu';
    }
    return '';
  }

  protected groupState(role: RoleDto, permissions: readonly Permission[]): string {
    this.store.version();
    return this.matrix.state(role.roleId ?? '', permissions);
  }

  protected groupCount(role: RoleDto, permissions: readonly Permission[]): string {
    this.store.version();
    return `${this.matrix.countOn(role.roleId ?? '', permissions)}/${permissions.length} quyền`;
  }

  protected groupEditable(role: RoleDto, permissions: readonly Permission[]): boolean {
    this.store.version();
    return this.matrix.groupEditable(role.roleId ?? '', permissions);
  }

  protected status(): string {
    const dirty = this.store.dirtyCount();
    if (dirty > 0) {
      return `Có ${dirty} vai trò thay đổi chưa lưu`;
    }
    return this.store.canManage() ? 'Chỉ thêm được quyền mà bạn có ở mọi cửa hàng.' : 'Chỉ xem';
  }

  protected async reloadAsked(): Promise<void> {
    if (
      this.store.dirtyCount() > 0 &&
      !(await ask(this.confirmation, {
        header: 'Tải lại',
        message: 'Bỏ các thay đổi quyền chưa lưu? Các vai trò đang sửa sẽ trở về như trên server.',
        acceptLabel: 'Bỏ thay đổi',
        danger: true,
      }))
    ) {
      return;
    }
    await this.store.load();
  }

  protected async discardAll(): Promise<void> {
    const dirty = this.store.dirtyCount();
    if (
      dirty > 0 &&
      (await ask(this.confirmation, {
        header: 'Bỏ thay đổi',
        message: `Bỏ các thay đổi quyền chưa lưu? Có ${dirty} vai trò sẽ trở về như trên server.`,
        acceptLabel: 'Bỏ thay đổi',
        danger: true,
      }))
    ) {
      this.store.discard();
    }
  }

  protected rename(role: RoleDto): void {
    if (role.admin) {
      this.notifier.info('Sửa vai trò', accessHint('ADMIN_ROLE_LOCKED')!);
      return;
    }
    this.store.openDialog({ mode: 'rename', role });
  }

  protected async remove(role: RoleDto): Promise<void> {
    if (role.admin) {
      this.notifier.info('Xoá vai trò', accessHint('ADMIN_ROLE_LOCKED')!);
      return;
    }
    if (role.assignmentCount > 0) {
      this.notifier.warn(
        'Xoá vai trò',
        `Vai trò "${role.name}" đang có ${role.assignmentCount} phân công. Hãy gỡ vai trò khỏi các nhân viên trước khi xoá.`,
      );
      return;
    }
    if (
      await ask(this.confirmation, {
        header: 'Xoá vai trò',
        message: `Xoá vai trò "${role.name}"? Thao tác này không hoàn tác được.`,
        acceptLabel: 'Xoá vai trò',
        danger: true,
      })
    ) {
      await this.store.remove(role);
    }
  }

  protected setAuditFilters(patch: Partial<AuditFilters>): void {
    void this.store.audit.setFilters(patch);
  }

  protected setAuditDates(range: DateRange): void {
    void this.store.audit.setFilters(range);
  }

  protected actor(item: AccessAuditDto): string {
    return item.actorId ? `${item.actorId} - ${item.actorName ?? ''}` : '(hệ thống)';
  }
}
