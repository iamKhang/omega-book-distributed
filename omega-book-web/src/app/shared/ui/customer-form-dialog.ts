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
import { Field } from './field';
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
  imports: [ButtonModule, DialogModule, InputTextModule, SelectModule, FormsModule, Field],
  template: `
    <p-dialog
      [header]="editing() ? 'Sửa khách hàng ' + editing()!.customerId : 'Thêm khách hàng'"
      [visible]="visible()"
      (visibleChange)="visible.set($event)"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(36rem, 95vw)' }"
    >
      <form
        class="ob-form"
        novalidate
        aria-label="Thông tin khách hàng"
        (submit)="$event.preventDefault(); submit()"
      >
        <div class="ob-form-grid">
          <ob-field label="Họ và tên" inputId="customer-name" [error]="errors()['name']" wide>
            <input
              pInputText
              id="customer-name"
              name="name"
              autocomplete="off"
              aria-describedby="customer-name-error"
              [ngModel]="value().name"
              (ngModelChange)="patch({ name: $event })"
            />
          </ob-field>
          <ob-field
            label="Số điện thoại"
            inputId="customer-phone"
            [error]="errors()['phoneNumber']"
          >
            <input
              pInputText
              id="customer-phone"
              name="phoneNumber"
              inputmode="tel"
              autocomplete="off"
              placeholder="Ví dụ: 0901234567"
              aria-describedby="customer-phone-error"
              [ngModel]="value().phoneNumber"
              (ngModelChange)="patch({ phoneNumber: $event })"
            />
          </ob-field>
          <ob-field label="Giới tính" inputId="customer-gender" [error]="errors()['gender']">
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
          </ob-field>
          <ob-field
            label="Ngày sinh"
            inputId="customer-birthday"
            [error]="errors()['dateOfBirth']"
            wide
          >
            <input
              pInputText
              id="customer-birthday"
              name="dateOfBirth"
              autocomplete="off"
              placeholder="Ví dụ: 25/04/1990"
              aria-describedby="customer-birthday-error"
              [ngModel]="value().dateOfBirth"
              (ngModelChange)="patch({ dateOfBirth: $event })"
            />
          </ob-field>
          <ob-field label="Địa chỉ" inputId="customer-address" [error]="errors()['address']" wide>
            <input
              pInputText
              id="customer-address"
              name="address"
              autocomplete="off"
              aria-describedby="customer-address-error"
              [ngModel]="value().address"
              (ngModelChange)="patch({ address: $event })"
            />
          </ob-field>
        </div>
        @if (error(); as message) {
          <p class="ob-callout ob-callout-danger text-sm" role="alert">
            <i class="pi pi-exclamation-circle" aria-hidden="true"></i>{{ message }}
          </p>
        }
        <div class="ob-form-actions">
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
