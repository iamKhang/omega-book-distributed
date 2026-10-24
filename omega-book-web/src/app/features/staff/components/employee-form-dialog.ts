import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { RadioButtonModule } from 'primeng/radiobutton';
import { SelectModule } from 'primeng/select';
import { TextareaModule } from 'primeng/textarea';

import { toProblem } from '../../../core/errors/problem';
import { splitServerErrors } from '../../../shared/utils/field-errors';
import { StoreScope } from '../../../shared/utils/store-scope';
import { accessHint } from '../data/access-math';
import { EmployeesStore } from '../data/employees.store';
import {
  EMPTY_EMPLOYEE,
  EmployeeField,
  EmployeeFormValue,
  employeeErrors,
  employeeRequest,
  formOf,
} from '../data/staff-rules';
import type { TemporaryPassword } from './password-dialog';

const FIELDS: readonly EmployeeField[] = [
  'name',
  'title',
  'male',
  'dateOfBirth',
  'phoneNumber',
  'citizenId',
  'storeId',
  'address',
];

/**
 * Thêm, sửa hồ sơ nhân viên (EmployeeForm của máy quầy). Thêm xong trả mật khẩu tạm cho trang qua
 * `created` để hiện một lần.
 */
@Component({
  selector: 'ob-employee-form-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DialogModule,
    InputTextModule,
    RadioButtonModule,
    SelectModule,
    TextareaModule,
  ],
  template: `
    <p-dialog
      [header]="header()"
      [visible]="!!store.editing()"
      (visibleChange)="$event ? null : store.closeEdit()"
      [modal]="true"
      [style]="{ width: 'min(42rem, 95vw)' }"
      [draggable]="false"
    >
      <form class="grid gap-3 md:grid-cols-2" data-testid="employee-form" (ngSubmit)="submit()">
        @if (creating()) {
          <p class="ob-callout text-sm md:col-span-2">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Mã nhân viên do hệ thống sinh. Sau khi thêm, hệ thống tạo tài khoản với mật khẩu tạm
            (chỉ hiện một lần) và nhân viên chưa có vai trò nào.
          </p>
        } @else if (self()) {
          <p class="ob-callout text-sm md:col-span-2">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Đây là hồ sơ của bạn: không tự đổi cửa hàng gốc được.
          </p>
        }
        <div class="flex flex-col gap-1">
          <label for="employee-name" class="ob-label">Họ tên</label>
          <input
            pInputText
            id="employee-name"
            name="name"
            maxlength="120"
            [ngModel]="value().name"
            (ngModelChange)="set('name', $event)"
          />
          @if (errors().name; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label for="employee-title" class="ob-label">Chức danh</label>
          <input
            pInputText
            id="employee-title"
            name="title"
            maxlength="120"
            placeholder="Ví dụ: Thu ngân, Kế toán"
            [ngModel]="value().title"
            (ngModelChange)="set('title', $event)"
          />
          <small class="ob-muted">Chỉ để hiển thị; quyền theo vai trò được phân công</small>
          @if (errors().title; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1">
          <span class="ob-label" id="employee-gender">Giới tính</span>
          <div class="flex gap-4" role="radiogroup" aria-labelledby="employee-gender">
            <span class="flex items-center gap-2">
              <p-radiobutton
                inputId="employee-male"
                name="male"
                [value]="true"
                [ngModel]="value().male"
                (ngModelChange)="set('male', $event)"
              />
              <label for="employee-male">Nam</label>
            </span>
            <span class="flex items-center gap-2">
              <p-radiobutton
                inputId="employee-female"
                name="male"
                [value]="false"
                [ngModel]="value().male"
                (ngModelChange)="set('male', $event)"
              />
              <label for="employee-female">Nữ</label>
            </span>
          </div>
          @if (errors().male; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label for="employee-birth" class="ob-label">Ngày sinh</label>
          <input
            pInputText
            id="employee-birth"
            name="dateOfBirth"
            placeholder="dd/MM/yyyy"
            autocomplete="off"
            [ngModel]="value().dateOfBirth"
            (ngModelChange)="set('dateOfBirth', $event)"
          />
          @if (errors().dateOfBirth; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label for="employee-phone" class="ob-label">Số điện thoại</label>
          <input
            pInputText
            id="employee-phone"
            name="phoneNumber"
            inputmode="tel"
            placeholder="0901234567"
            autocomplete="off"
            [ngModel]="value().phoneNumber"
            (ngModelChange)="set('phoneNumber', $event)"
          />
          @if (errors().phoneNumber; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label for="employee-citizen" class="ob-label">Số CCCD</label>
          <input
            pInputText
            id="employee-citizen"
            name="citizenId"
            inputmode="numeric"
            placeholder="12 chữ số"
            autocomplete="off"
            [ngModel]="value().citizenId"
            (ngModelChange)="set('citizenId', $event)"
          />
          @if (errors().citizenId; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label for="employee-store" class="ob-label">Cửa hàng gốc</label>
          <p-select
            appendTo="body"
            inputId="employee-store"
            ariaLabel="Cửa hàng gốc"
            name="storeId"
            [options]="store.homeChoices()"
            optionLabel="label"
            optionValue="value"
            [disabled]="self()"
            [ngModel]="value().storeId"
            (ngModelChange)="set('storeId', $event)"
          />
          @if (errors().storeId; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        <div class="flex flex-col gap-1 md:col-span-2">
          <label for="employee-address" class="ob-label">Địa chỉ</label>
          <textarea
            pTextarea
            id="employee-address"
            name="address"
            rows="2"
            [ngModel]="value().address"
            (ngModelChange)="set('address', $event)"
          ></textarea>
          @if (errors().address; as e) {
            <small class="ob-field-error" role="alert">{{ e }}</small>
          }
        </div>
        @if (general(); as g) {
          <p class="ob-danger text-sm whitespace-pre-line md:col-span-2" role="alert">{{ g }}</p>
        }
        <button type="submit" hidden aria-hidden="true" tabindex="-1"></button>
      </form>
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="store.closeEdit()"
        />
        <p-button
          [label]="creating() ? 'Thêm nhân viên' : 'Lưu'"
          data-testid="employee-save"
          [loading]="store.saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class EmployeeFormDialog {
  protected readonly store = inject(EmployeesStore);
  /** Vừa thêm nhân viên: mật khẩu tạm để trang hiện một lần (không lưu lại ở đây). */
  readonly created = output<TemporaryPassword>();
  private readonly scope = inject(StoreScope);

  protected readonly value = signal<EmployeeFormValue>(EMPTY_EMPLOYEE);
  protected readonly errors = signal<Partial<Record<EmployeeField, string>>>({});
  protected readonly general = signal<string | null>(null);
  protected readonly creating = computed(() => this.store.editing() === 'new');
  protected readonly self = computed(() => {
    const editing = this.store.editing();
    return editing !== null && editing !== 'new' && this.store.isMe(editing.employeeId);
  });
  protected readonly header = computed(() => {
    const editing = this.store.editing();
    return editing === 'new' || !editing ? 'Thêm nhân viên' : `Sửa hồ sơ ${editing.employeeId}`;
  });

  constructor() {
    effect(() => {
      const editing = this.store.editing();
      if (editing) {
        this.value.set(
          editing === 'new' ? { ...EMPTY_EMPLOYEE, storeId: this.defaultStore() } : formOf(editing),
        );
        this.errors.set({});
        this.general.set(null);
      }
    });
  }

  private defaultStore(): string | null {
    const choices = this.store.homeChoices();
    const home = this.scope.home();
    return choices.some((c) => c.value === home) ? home : (choices[0]?.value ?? null);
  }

  protected set<K extends EmployeeField>(field: K, value: EmployeeFormValue[K]): void {
    this.value.update((v) => ({ ...v, [field]: value }));
    if (this.errors()[field]) {
      this.errors.update((e) => ({ ...e, [field]: undefined }));
    }
  }

  protected async submit(): Promise<void> {
    const editing = this.store.editing();
    if (!editing || this.store.saving()) {
      return;
    }
    const errors = employeeErrors(this.value());
    this.errors.set(errors);
    this.general.set(null);
    if (Object.keys(errors).length > 0) {
      return;
    }
    try {
      if (editing === 'new') {
        const created = await this.store.create(employeeRequest(this.value()));
        this.created.emit({
          employeeId: created.employee.employeeId ?? '',
          name: created.employee.name ?? '',
          password: created.password,
          message:
            'Đã thêm nhân viên. Nhân viên chưa có vai trò nào: bấm "Phân quyền" để phân công.',
        });
      } else {
        await this.store.update(editing.employeeId!, employeeRequest(this.value(), editing.active));
      }
    } catch (error) {
      const split = splitServerErrors(error, FIELDS);
      const hint = accessHint(toProblem(error).code);
      this.errors.set(split.fields);
      this.general.set(hint && split.general ? `${split.general}\n${hint}` : split.general);
    }
  }
}
