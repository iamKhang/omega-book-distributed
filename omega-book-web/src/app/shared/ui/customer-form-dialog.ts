import { ChangeDetectionStrategy, Component, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { CustomerControllerService } from '../../core/api/endpoints/customer-controller/customer-controller.service';
import type { CustomerDto } from '../../core/api/model';
import { silentErrors } from '../../core/errors/http-context';
import { describe, toProblem } from '../../core/errors/problem';
import { GENDERS } from '../utils/catalog-labels';
import {
  CustomerFormValue,
  blankCustomer,
  customerFormOf,
  customerRequest,
  todayIso,
  validateCustomer,
} from '../utils/customer-form';

/**
 * Hộp thoại thêm, sửa khách hàng (CustomerForm của máy quầy), dùng ở quầy bán hàng và màn hình
 * Khách hàng: cùng ô, lời nhắn; lỗi trùng số điện thoại của máy chủ hiện dưới ô số điện thoại.
 */
@Component({
  selector: 'ob-customer-form-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, InputTextModule, SelectModule, FormsModule],
  template: `
    <p-dialog
      [header]="editing() ? 'Sửa khách hàng ' + editing()!.customerId : 'Thêm khách hàng'"
      [visible]="visible()"
      (visibleChange)="visible.set($event)"
      [modal]="true"
      [style]="{ width: 'min(34rem, 95vw)' }"
    >
      <form
        class="grid grid-cols-2 gap-3"
        novalidate
        aria-label="Thông tin khách hàng"
        (submit)="$event.preventDefault(); submit()"
      >
        <div class="col-span-2 flex flex-col gap-1">
          <label class="ob-label" for="customer-name">Họ và tên</label>
          <input
            pInputText
            id="customer-name"
            name="name"
            autocomplete="off"
            [ngModel]="value().name"
            (ngModelChange)="patch({ name: $event })"
          />
          <small class="ob-field-error">{{ errors()['name'] }}</small>
        </div>
        <div class="flex flex-col gap-1">
          <label class="ob-label" for="customer-phone">Số điện thoại</label>
          <input
            pInputText
            id="customer-phone"
            name="phoneNumber"
            inputmode="tel"
            autocomplete="off"
            placeholder="Ví dụ: 0901234567"
            [ngModel]="value().phoneNumber"
            (ngModelChange)="patch({ phoneNumber: $event })"
          />
          <small class="ob-field-error">{{ errors()['phoneNumber'] }}</small>
        </div>
        <div class="flex flex-col gap-1">
          <label class="ob-label" for="customer-gender">Giới tính</label>
          <p-select
            inputId="customer-gender"
            ariaLabel="Giới tính"
            name="gender"
            [options]="genders"
            optionLabel="label"
            optionValue="value"
            placeholder="Chọn"
            appendTo="body"
            [ngModel]="value().gender"
            (ngModelChange)="patch({ gender: $event })"
          />
          <small class="ob-field-error">{{ errors()['gender'] }}</small>
        </div>
        <div class="flex flex-col gap-1">
          <label class="ob-label" for="customer-birthday">Ngày sinh</label>
          <input
            pInputText
            id="customer-birthday"
            name="dateOfBirth"
            autocomplete="off"
            placeholder="dd/MM/yyyy"
            [ngModel]="value().dateOfBirth"
            (ngModelChange)="patch({ dateOfBirth: $event })"
          />
          <small class="ob-field-error">{{ errors()['dateOfBirth'] }}</small>
        </div>
        <div class="col-span-2 flex flex-col gap-1">
          <label class="ob-label" for="customer-address">Địa chỉ</label>
          <input
            pInputText
            id="customer-address"
            name="address"
            autocomplete="off"
            [ngModel]="value().address"
            (ngModelChange)="patch({ address: $event })"
          />
          <small class="ob-field-error">{{ errors()['address'] }}</small>
        </div>
        @if (error(); as message) {
          <p class="ob-danger col-span-2 text-sm" role="alert">{{ message }}</p>
        }
        <div class="col-span-2 flex justify-end gap-2">
          <p-button
            label="Đóng"
            severity="secondary"
            [text]="true"
            (onClick)="visible.set(false)"
          />
          <p-button
            type="submit"
            [label]="editing() ? 'Lưu thay đổi' : 'Thêm khách hàng'"
            [loading]="saving()"
          />
        </div>
      </form>
    </p-dialog>
  `,
})
export class CustomerFormDialog {
  private readonly api = inject(CustomerControllerService);
  /** Khách vừa thêm hoặc vừa sửa xong. */
  readonly saved = output<{ customer: CustomerDto; created: boolean }>();

  protected readonly visible = signal(false);
  protected readonly editing = signal<CustomerDto | null>(null);
  protected readonly value = signal<CustomerFormValue>(blankCustomer());
  protected readonly errors = signal<Partial<Record<string, string>>>({});
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly genders = GENDERS;

  /** Mở để thêm khách (điền sẵn số điện thoại đang gõ ở quầy). */
  openCreate(phone = ''): void {
    this.open(null, blankCustomer(phone));
  }

  openEdit(customer: CustomerDto): void {
    this.open(customer, customerFormOf(customer));
  }

  private open(customer: CustomerDto | null, value: CustomerFormValue): void {
    this.editing.set(customer);
    this.value.set(value);
    this.errors.set({});
    this.error.set(null);
    this.visible.set(true);
  }

  protected patch(change: Partial<CustomerFormValue>): void {
    this.value.update((current) => ({ ...current, ...change }));
  }

  protected async submit(): Promise<void> {
    const value = this.value();
    const errors = validateCustomer(value, todayIso());
    this.errors.set(errors);
    if (Object.keys(errors).length > 0 || this.saving()) {
      return;
    }
    const editing = this.editing();
    const request = customerRequest(value);
    this.saving.set(true);
    this.error.set(null);
    try {
      const customer = await firstValueFrom(
        editing
          ? this.api.customerUpdate(editing.customerId!, request, { context: silentErrors() })
          : this.api.customerCreate(request, { context: silentErrors() }),
      );
      this.visible.set(false);
      this.saved.emit({ customer, created: !editing });
    } catch (error) {
      const problem = toProblem(error);
      if (problem.code === 'PHONE_NUMBER_IN_USE') {
        this.errors.set({ phoneNumber: problem.message });
      } else if (Object.keys(problem.fieldErrors).length > 0) {
        this.errors.set({ ...problem.fieldErrors });
      } else {
        this.error.set(describe(problem));
      }
    } finally {
      this.saving.set(false);
    }
  }
}
