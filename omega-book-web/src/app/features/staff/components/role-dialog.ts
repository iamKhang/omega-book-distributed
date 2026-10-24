import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TextareaModule } from 'primeng/textarea';

import { RolesStore } from '../data/roles.store';

/** Thêm vai trò (chép quyền từ vai trò khác), sửa tên và mô tả (RolesView của máy quầy). */
@Component({
  selector: 'ob-role-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, SelectModule, TextareaModule],
  template: `
    <p-dialog
      [header]="header()"
      [visible]="!!store.dialog()"
      (visibleChange)="$event ? null : store.closeDialog()"
      [modal]="true"
      [style]="{ width: 'min(32rem, 95vw)' }"
      [draggable]="false"
    >
      <div class="flex flex-col gap-3" data-testid="role-dialog">
        @if (renaming() && pending()) {
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Chỉ đổi tên và mô tả; các quyền đang sửa của vai trò này vẫn chờ "Lưu thay đổi".
          </p>
        }
        <div class="flex flex-col gap-1">
          <label for="role-name" class="ob-label">Tên vai trò</label>
          <input
            pInputText
            id="role-name"
            maxlength="120"
            [value]="name()"
            (input)="name.set($any($event.target).value); nameError.set(null)"
          />
          @if (nameError(); as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label for="role-description" class="ob-label">Mô tả</label>
          <textarea
            pTextarea
            id="role-description"
            rows="2"
            [value]="description()"
            (input)="description.set($any($event.target).value); descriptionError.set(null)"
          ></textarea>
          @if (descriptionError(); as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        @if (!renaming()) {
          <div class="flex flex-col gap-1">
            <label for="role-copy" class="ob-label">Sao chép quyền từ</label>
            <p-select
              appendTo="body"
              inputId="role-copy"
              ariaLabel="Sao chép quyền từ"
              [options]="copyOptions()"
              optionLabel="label"
              optionValue="value"
              [ngModel]="copyFrom()"
              (ngModelChange)="copyFrom.set($event)"
            />
            <small class="ob-muted">Chỉ chép những quyền bạn có ở mọi cửa hàng.</small>
          </div>
        }
        @if (error(); as e) {
          <p class="ob-danger text-sm whitespace-pre-line" role="alert">{{ e }}</p>
        }
      </div>
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="store.closeDialog()"
        />
        <p-button
          [label]="renaming() ? 'Lưu' : 'Thêm vai trò'"
          data-testid="role-save"
          [loading]="store.busy()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class RoleDialog {
  protected readonly store = inject(RolesStore);
  protected readonly name = signal('');
  protected readonly description = signal('');
  protected readonly copyFrom = signal('');
  protected readonly nameError = signal<string | null>(null);
  protected readonly descriptionError = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);

  protected readonly renaming = computed(() => this.store.dialog()?.mode === 'rename');
  protected readonly header = computed(() => {
    const dialog = this.store.dialog();
    return dialog?.mode === 'rename' ? `Sửa vai trò ${dialog.role.roleId}` : 'Thêm vai trò';
  });
  protected readonly pending = computed(() => {
    const dialog = this.store.dialog();
    this.store.version();
    return dialog?.mode === 'rename' && this.store.matrix.isDirty(dialog.role.roleId ?? '');
  });
  protected readonly copyOptions = computed(() => [
    { label: 'Không sao chép (vai trò trống)', value: '' },
    ...this.store
      .roles()
      .filter((r) => !r.admin)
      .map((r) => ({ label: r.name ?? r.roleId ?? '', value: r.roleId ?? '' })),
  ]);

  constructor() {
    effect(() => {
      const dialog = this.store.dialog();
      if (dialog) {
        this.name.set(dialog.mode === 'rename' ? (dialog.role.name ?? '') : '');
        this.description.set(dialog.mode === 'rename' ? (dialog.role.description ?? '') : '');
        this.copyFrom.set('');
        this.nameError.set(null);
        this.descriptionError.set(null);
        this.error.set(null);
      }
    });
  }

  protected async submit(): Promise<void> {
    const dialog = this.store.dialog();
    if (!dialog || this.store.busy()) {
      return;
    }
    const name = this.name().trim();
    const nameError =
      name === ''
        ? 'Tên vai trò không được để trống'
        : name.length > 100
          ? 'Tên vai trò tối đa 100 kí tự'
          : null;
    const descriptionError = this.description().length > 500 ? 'Mô tả tối đa 500 kí tự' : null;
    this.nameError.set(nameError);
    this.descriptionError.set(descriptionError);
    if (nameError || descriptionError) {
      return;
    }
    const error =
      dialog.mode === 'rename'
        ? await this.store.rename(dialog.role, name, this.description())
        : await this.store.create(name, this.description(), this.copyFrom() || null);
    this.error.set(error);
  }
}
