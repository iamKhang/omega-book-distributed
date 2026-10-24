import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { DialogModule } from 'primeng/dialog';
import { SelectModule } from 'primeng/select';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TagModule } from 'primeng/tag';

import { AccessService } from '../../../core/access/access.service';
import {
  ALL_PERMISSIONS,
  permissionLabel,
  permissionName,
  scopeHint,
  storeScoped,
} from '../../../core/access/permission-catalog';
import type { Permission } from '../../../core/api/model';
import { ask } from '../../../shared/utils/ask';
import {
  AccessDraft,
  Adjustment,
  Assignment,
  accessHint,
  effectiveCount,
} from '../data/access-math';
import { EmployeesStore } from '../data/employees.store';
import { EffectiveGrid } from './effective-grid';

/** Ô chọn phạm vi: '' là toàn chuỗi (ô chọn không giữ được giá trị `null`). */
const CHAIN = '';

/**
 * Phân quyền một nhân viên (AccessEditor của máy quầy): phân công vai trò theo phạm vi, quyền lẻ
 * cộng/trừ, xem trước quyền thực tế. Người dùng không tự sửa quyền của mình; máy chủ chặn giao
 * vai trò, quyền mà người dùng không có ở phạm vi đó.
 */
@Component({
  selector: 'ob-access-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    CheckboxModule,
    DialogModule,
    SelectModule,
    SelectButtonModule,
    TagModule,
    EffectiveGrid,
  ],
  template: `
    <p-dialog
      [header]="header()"
      [visible]="!!store.editor()"
      (visibleChange)="$event ? null : requestClose()"
      [modal]="true"
      [closeOnEscape]="false"
      [style]="{ width: 'min(72rem, 98vw)' }"
      [draggable]="false"
    >
      @if (draft(); as d) {
        <div class="flex flex-col gap-3" data-testid="access-dialog">
          <p class="ob-callout text-sm" [class.ob-callout-warn]="self()" data-testid="access-note">
            <i class="pi" [class]="self() ? 'pi-lock' : 'pi-info-circle'" aria-hidden="true"></i>
            {{ note() }}
          </p>
          @if (saveError(); as e) {
            <p
              class="ob-callout ob-callout-warn ob-danger text-sm whitespace-pre-line"
              role="alert"
              data-testid="access-error"
            >
              {{ e }}
            </p>
          }
          <div class="grid gap-6 lg:grid-cols-[minmax(0,26rem)_minmax(0,1fr)]">
            <div class="flex flex-col gap-4">
              <section>
                <h4 class="ob-section-title">Vai trò được phân công</h4>
                <ul class="ob-acc-lines">
                  @for (a of d.assignments; track $index) {
                    <li
                      [attr.data-testid]="'assignment-' + a.roleId + '-' + (a.storeId ?? 'chain')"
                    >
                      <i class="pi pi-key ob-accent" aria-hidden="true"></i>
                      <span class="grow font-medium">{{ a.roleName }}</span>
                      <span class="ob-chip ob-chip-muted">{{ d.scope(a.storeId) }}</span>
                      @if (editable()) {
                        <p-button
                          icon="pi pi-times"
                          severity="secondary"
                          [text]="true"
                          ariaLabel="Gỡ phân công"
                          [attr.data-testid]="
                            'remove-assignment-' + a.roleId + '-' + (a.storeId ?? 'chain')
                          "
                          (onClick)="removeAssignment(a)"
                        />
                      }
                    </li>
                  } @empty {
                    <li class="ob-muted ob-acc-empty text-sm">Chưa được phân công vai trò nào.</li>
                  }
                </ul>
                @if (editable()) {
                  <div class="ob-acc-add">
                    <p-select
                      appendTo="body"
                      inputId="add-role"
                      ariaLabel="Vai trò"
                      placeholder="Chọn vai trò"
                      [options]="roleOptions()"
                      optionLabel="label"
                      optionValue="value"
                      [ngModel]="roleId()"
                      (ngModelChange)="pickRole($event)"
                    />
                    <p-select
                      appendTo="body"
                      inputId="add-role-scope"
                      ariaLabel="Phạm vi vai trò"
                      [options]="roleScopes()"
                      optionLabel="label"
                      optionValue="value"
                      [ngModel]="roleScope()"
                      (ngModelChange)="roleScope.set($event)"
                    />
                    @if (pickedRole()?.description; as text) {
                      <small class="ob-muted">{{ text }}</small>
                    }
                    @if (roleError(); as e) {
                      <small class="ob-field-error" role="alert" data-testid="add-role-error">{{
                        e
                      }}</small>
                    }
                    <div>
                      <p-button
                        label="Thêm phân công"
                        icon="pi pi-plus"
                        severity="secondary"
                        [outlined]="true"
                        data-testid="add-role-button"
                        (onClick)="addAssignment()"
                      />
                    </div>
                  </div>
                }
              </section>
              <section>
                <h4 class="ob-section-title">Quyền lẻ (cộng/trừ)</h4>
                <ul class="ob-acc-lines">
                  @for (o of d.adjustments; track $index) {
                    <li
                      [attr.data-testid]="
                        'adjustment-' + o.permission + '-' + (o.storeId ?? 'chain')
                      "
                    >
                      <p-tag
                        [value]="o.grant ? 'Cộng' : 'Trừ'"
                        [severity]="o.grant ? 'success' : 'danger'"
                      />
                      <span class="grow">{{ name(o.permission) }}</span>
                      <span class="ob-chip ob-chip-muted">{{ d.scope(o.storeId) }}</span>
                      @if (editable()) {
                        <p-button
                          icon="pi pi-times"
                          severity="secondary"
                          [text]="true"
                          ariaLabel="Gỡ quyền lẻ"
                          (onClick)="removeAdjustment(o)"
                        />
                      }
                    </li>
                  } @empty {
                    <li class="ob-muted ob-acc-empty text-sm">Không có quyền lẻ.</li>
                  }
                </ul>
                @if (editable()) {
                  <div class="ob-acc-add">
                    <p-select
                      appendTo="body"
                      inputId="add-permission"
                      ariaLabel="Quyền"
                      placeholder="Chọn quyền"
                      [filter]="true"
                      [options]="permissionOptions"
                      optionLabel="label"
                      optionValue="value"
                      [ngModel]="permission()"
                      (ngModelChange)="pickPermission($event)"
                    />
                    <p-select
                      appendTo="body"
                      inputId="add-permission-scope"
                      ariaLabel="Phạm vi quyền"
                      [options]="permissionScopes()"
                      optionLabel="label"
                      optionValue="value"
                      [ngModel]="permissionScope()"
                      (ngModelChange)="permissionScope.set($event)"
                    />
                    <p-selectbutton
                      [options]="grantOptions"
                      optionLabel="label"
                      optionValue="value"
                      [allowEmpty]="false"
                      [ngModel]="grant()"
                      (ngModelChange)="grant.set($event)"
                      ariaLabelledBy="add-permission"
                    />
                    @if (permission(); as p) {
                      <small class="ob-muted">{{ hint(p) }}. Trừ quyền thắng mọi vai trò.</small>
                    }
                    @if (permissionError(); as e) {
                      <small
                        class="ob-field-error"
                        role="alert"
                        data-testid="add-permission-error"
                        >{{ e }}</small
                      >
                    }
                    <div>
                      <p-button
                        label="Thêm quyền lẻ"
                        icon="pi pi-plus"
                        severity="secondary"
                        [outlined]="true"
                        data-testid="add-permission-button"
                        (onClick)="addAdjustment()"
                      />
                    </div>
                  </div>
                }
              </section>
            </div>
            <section class="min-w-0">
              <div class="mb-2 flex flex-wrap items-center gap-2">
                <h4 class="font-semibold" data-testid="access-effective-title">
                  {{ effectiveTitle() }}
                </h4>
                @if (d.dirty) {
                  <p-tag value="Xem trước, chưa lưu" severity="warn" data-testid="access-preview" />
                }
                <span class="grow"></span>
                <p-checkbox
                  inputId="access-only-held"
                  [binary]="true"
                  [ngModel]="heldOnly()"
                  (ngModelChange)="heldOnly.set($event)"
                />
                <label for="access-only-held" class="text-sm">Chỉ hiện quyền đang có</label>
              </div>
              @if (preview(); as p) {
                @if (p.admin) {
                  <p class="ob-callout mb-2 text-sm">
                    <i class="pi pi-shield" aria-hidden="true"></i>
                    Quản trị hệ thống: có mọi quyền ở mọi cửa hàng (quyền lẻ không áp dụng; quyền
                    "tại cửa hàng gốc" vẫn chỉ dùng ở cửa hàng gốc).
                  </p>
                }
                <ob-effective-grid [access]="p" [stores]="d.stores" [heldOnly]="heldOnly()" />
              } @else {
                <p class="ob-callout ob-callout-warn text-sm">
                  Không xem trước được (chưa tải được danh sách vai trò). Bấm "Lưu phân quyền" để
                  server tính lại quyền thực tế.
                </p>
              }
            </section>
          </div>
        </div>
      }
      <ng-template #footer>
        <p-button
          label="Đóng"
          severity="secondary"
          [text]="true"
          data-testid="access-close"
          (onClick)="requestClose()"
        />
        @if (editable()) {
          <p-button
            label="Lưu phân quyền"
            icon="pi pi-save"
            data-testid="access-save"
            [loading]="store.saving()"
            (onClick)="save()"
          />
        }
      </ng-template>
    </p-dialog>
  `,
  styles: `
    .ob-acc-lines {
      display: flex;
      flex-direction: column;
      margin: 0;
      padding: 0;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
      list-style: none;
    }
    .ob-acc-lines > li {
      display: flex;
      align-items: center;
      gap: 0.6rem;
      min-height: 2.6rem;
      padding: 0.3rem 0.4rem 0.3rem 0.75rem;
    }
    .ob-acc-lines > li + li {
      border-top: 1px solid var(--ob-border);
    }
    .ob-acc-empty {
      justify-content: center;
    }
    .ob-acc-add {
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
      margin-top: 0.6rem;
      padding: 0.75rem;
      border: 1px dashed var(--ob-border-strong);
      border-radius: var(--ob-radius-md);
      background: color-mix(in srgb, var(--ob-surface-muted) 50%, var(--ob-surface));
    }
  `,
})
export class AccessEditor {
  protected readonly store = inject(EmployeesStore);
  private readonly access = inject(AccessService);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly draft = signal<AccessDraft | null>(null);
  protected readonly heldOnly = signal(true);
  protected readonly saveError = signal<string | null>(null);
  protected readonly roleId = signal<string | null>(null);
  protected readonly roleScope = signal<string>(CHAIN);
  protected readonly roleError = signal<string | null>(null);
  protected readonly permission = signal<Permission | null>(null);
  protected readonly permissionScope = signal<string>(CHAIN);
  protected readonly grant = signal(true);
  protected readonly permissionError = signal<string | null>(null);

  protected readonly name = permissionName;
  protected readonly hint = scopeHint;
  protected readonly permissionOptions = ALL_PERMISSIONS.map((p) => ({
    label: permissionLabel(p),
    value: p,
  }));
  protected readonly grantOptions = [
    { label: 'Cộng quyền', value: true },
    { label: 'Trừ quyền', value: false },
  ];

  protected readonly self = computed(() => this.store.isMe(this.draft()?.employeeId));
  protected readonly editable = computed(
    () => !this.self() && this.access.canAnywhere('ACCESS_ASSIGN'),
  );
  protected readonly header = computed(() => {
    const d = this.draft();
    return d ? `Phân quyền · ${d.employeeName} (${d.employeeId})` : 'Phân quyền';
  });
  protected readonly note = computed(() =>
    this.self()
      ? 'Bạn không tự sửa quyền của mình được; nhờ người quản lý thực hiện.'
      : this.editable()
        ? 'Chỉ giao được vai trò, quyền mà bạn có tại phạm vi đó. Trừ quyền luôn thắng cộng quyền. Thay đổi chỉ có hiệu lực khi bấm "Lưu phân quyền".'
        : 'Bạn chỉ được xem phân quyền của nhân viên này.',
  );
  protected readonly roleOptions = computed(() =>
    (this.draft()?.roles ?? []).map((r) => ({
      label: r.name ?? r.roleId ?? '',
      value: r.roleId ?? '',
    })),
  );
  protected readonly pickedRole = computed(() =>
    this.draft()?.roles.find((r) => r.roleId === this.roleId()),
  );
  protected readonly roleScopes = computed(() => this.scopes(!!this.pickedRole()?.admin));
  protected readonly permissionScopes = computed(() => {
    const p = this.permission();
    return this.scopes(!!p && !storeScoped(p));
  });
  protected readonly preview = computed(() => this.draft()?.preview() ?? null);
  protected readonly effectiveTitle = computed(() => {
    const p = this.preview();
    const d = this.draft();
    return p && d ? `Quyền thực tế · ${effectiveCount(p, d.storeIds)} quyền` : 'Quyền thực tế';
  });

  constructor() {
    // Mở hộp thoại, hoặc vừa lưu (máy chủ trả phân quyền mới): dựng lại bản nháp.
    effect(() => {
      const editor = this.store.editor();
      untracked(() => {
        this.draft.set(
          editor ? AccessDraft.of(editor.access, editor.roles, this.store.stores()) : null,
        );
        this.saveError.set(null);
        this.roleError.set(null);
        this.permissionError.set(null);
      });
    });
  }

  private scopes(chainOnly: boolean): { label: string; value: string }[] {
    const choices = [{ label: 'Toàn chuỗi (mọi cửa hàng)', value: CHAIN }];
    if (!chainOnly) {
      for (const s of this.draft()?.stores ?? []) {
        choices.push({ label: s.name, value: s.storeId });
      }
    }
    return choices;
  }

  protected pickRole(roleId: string | null): void {
    this.roleId.set(roleId);
    this.roleError.set(null);
    if (!this.roleScopes().some((s) => s.value === this.roleScope())) {
      this.roleScope.set(CHAIN);
    }
  }

  protected pickPermission(permission: Permission | null): void {
    this.permission.set(permission);
    this.permissionError.set(null);
    if (!this.permissionScopes().some((s) => s.value === this.permissionScope())) {
      this.permissionScope.set(CHAIN);
    }
  }

  protected addAssignment(): void {
    const d = this.draft();
    if (!d) {
      return;
    }
    const result = d.addAssignment(this.pickedRole(), this.roleScope() || null);
    if (typeof result === 'string') {
      this.roleError.set(result);
      return;
    }
    this.roleError.set(null);
    this.draft.set(result);
  }

  protected addAdjustment(): void {
    const d = this.draft();
    if (!d) {
      return;
    }
    const result = d.addAdjustment(
      this.permission(),
      this.permissionScope() || null,
      this.grant(),
      permissionName,
    );
    if (typeof result === 'string') {
      this.permissionError.set(result);
      return;
    }
    this.permissionError.set(null);
    this.draft.set(result);
  }

  protected removeAssignment(a: Assignment): void {
    this.draft.update((d) => d?.removeAssignment(a) ?? null);
  }

  protected removeAdjustment(o: Adjustment): void {
    this.draft.update((d) => d?.removeAdjustment(o) ?? null);
  }

  protected async save(): Promise<void> {
    const d = this.draft();
    if (!d || this.store.saving()) {
      return;
    }
    const result = await this.store.saveAccess(d.employeeId, d.request());
    if ('status' in result && 'title' in result && 'raw' in result) {
      const hint = accessHint(result.code);
      this.saveError.set(hint ? `${result.message}\n${hint}` : result.message);
      return;
    }
  }

  protected async requestClose(): Promise<void> {
    if (
      this.draft()?.dirty &&
      !(await ask(this.confirmation, {
        header: 'Phân quyền',
        message: 'Bỏ các thay đổi phân quyền chưa lưu?',
        acceptLabel: 'Bỏ thay đổi',
        danger: true,
      }))
    ) {
      return;
    }
    this.store.closeAccess();
  }
}
