import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TooltipModule } from 'primeng/tooltip';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { CustomerControllerService } from '../../../core/api/endpoints/customer-controller/customer-controller.service';
import type { CustomerDto, Gender } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { describe, toProblem } from '../../../core/errors/problem';
import { customerDetail, customerName, digits } from '../data/sales-text';

const PHONE = /^0[235789]\d{8}$/;
const PHONE_MESSAGE = 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 02, 03, 05, 07, 08 hoặc 09';

interface NewCustomer {
  name: string;
  phoneNumber: string;
  gender: Gender | null;
  dateOfBirth: string;
  address: string;
}

/** "dd/MM/yyyy" hoặc "yyyy-MM-dd" → "yyyy-MM-dd"; `null` nếu sai. */
export function parseBirthday(text: string): string | null {
  const value = text.trim();
  let y: number, m: number, d: number;
  const iso = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  const vn = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(value);
  if (iso) {
    [y, m, d] = [Number(iso[1]), Number(iso[2]), Number(iso[3])];
  } else if (vn) {
    [d, m, y] = [Number(vn[1]), Number(vn[2]), Number(vn[3])];
  } else {
    return null;
  }
  const date = new Date(y, m - 1, d);
  if (date.getFullYear() !== y || date.getMonth() !== m - 1 || date.getDate() !== d) {
    return null;
  }
  return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
}

/**
 * Khách hàng của đơn (CustomerBox của máy quầy): chưa chọn là ô số điện thoại (đủ 10 số thì tự tìm),
 * nút "Khách lẻ" và "Thêm khách" (quyền sửa khách hàng); đã chọn là chip tên, hạng, điểm. Đổi khách
 * được khi giỏ còn trống.
 */
@Component({
  selector: 'ob-customer-box',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './customer-box.css',
  imports: [ButtonModule, DialogModule, InputTextModule, SelectModule, TooltipModule, FormsModule],
  template: `
    @if (customer(); as c) {
      <div class="ob-customer-chip" data-testid="customer-chip">
        <span class="ob-avatar" aria-hidden="true">{{ initial() }}</span>
        <div class="min-w-0 grow">
          <div class="truncate font-semibold" data-testid="customer-name">{{ name() }}</div>
          <div class="ob-muted truncate text-xs">{{ detail() }}</div>
        </div>
        <p-button
          icon="pi pi-times"
          [text]="true"
          severity="secondary"
          size="small"
          ariaLabel="Đổi khách (chỉ khi giỏ còn trống)"
          [disabled]="!cartEmpty()"
          (onClick)="clear.emit()"
        />
      </div>
    } @else {
      <div class="flex flex-col gap-1">
        <label class="ob-label" for="sales-phone">Khách hàng</label>
        <div class="flex flex-wrap items-center gap-2">
          <input
            #phone
            pInputText
            id="sales-phone"
            class="min-w-0 grow"
            inputmode="tel"
            autocomplete="off"
            placeholder="Số điện thoại khách (F8)"
            [value]="phoneText()"
            (input)="onPhone($any($event.target).value)"
            (keydown.enter)="lookupNow()"
          />
          <p-button
            label="Khách lẻ"
            icon="pi pi-user"
            severity="secondary"
            [outlined]="true"
            pTooltip="Khách lẻ, không tích điểm (Alt+L)"
            (onClick)="chooseDefault.emit()"
            data-testid="walk-in"
          />
          @if (canCreate()) {
            <p-button
              label="Thêm khách"
              icon="pi pi-user-plus"
              severity="secondary"
              [text]="true"
              (onClick)="openCreate()"
            />
          }
        </div>
        <span class="ob-muted text-xs">{{ detail() }}</span>
      </div>
    }

    <p-dialog
      header="Thêm khách hàng"
      [(visible)]="creating"
      [modal]="true"
      [style]="{ width: 'min(34rem, 95vw)' }"
    >
      <form class="grid grid-cols-2 gap-3" (submit)="$event.preventDefault(); create()">
        <div class="col-span-2 flex flex-col gap-1">
          <label class="ob-label" for="new-customer-name">Họ tên</label>
          <input pInputText id="new-customer-name" [(ngModel)]="form.name" name="name" />
          <small class="ob-field-error">{{ errors()['name'] }}</small>
        </div>
        <div class="flex flex-col gap-1">
          <label class="ob-label" for="new-customer-phone">Số điện thoại</label>
          <input
            pInputText
            id="new-customer-phone"
            inputmode="tel"
            [(ngModel)]="form.phoneNumber"
            name="phoneNumber"
          />
          <small class="ob-field-error">{{ errors()['phoneNumber'] }}</small>
        </div>
        <div class="flex flex-col gap-1">
          <label class="ob-label" for="new-customer-gender">Giới tính</label>
          <p-select
            inputId="new-customer-gender"
            [options]="genders"
            optionLabel="label"
            optionValue="value"
            [(ngModel)]="form.gender"
            name="gender"
            placeholder="Chọn"
            appendTo="body"
          />
          <small class="ob-field-error">{{ errors()['gender'] }}</small>
        </div>
        <div class="flex flex-col gap-1">
          <label class="ob-label" for="new-customer-birthday">Ngày sinh</label>
          <input
            pInputText
            id="new-customer-birthday"
            placeholder="dd/MM/yyyy"
            [(ngModel)]="form.dateOfBirth"
            name="dateOfBirth"
          />
          <small class="ob-field-error">{{ errors()['dateOfBirth'] }}</small>
        </div>
        <div class="col-span-2 flex flex-col gap-1">
          <label class="ob-label" for="new-customer-address">Địa chỉ</label>
          <input pInputText id="new-customer-address" [(ngModel)]="form.address" name="address" />
          <small class="ob-field-error">{{ errors()['address'] }}</small>
        </div>
        @if (createError(); as message) {
          <p class="ob-danger col-span-2 text-sm" role="alert">{{ message }}</p>
        }
        <div class="col-span-2 flex justify-end gap-2">
          <p-button
            label="Đóng"
            severity="secondary"
            [text]="true"
            (onClick)="creating.set(false)"
          />
          <p-button type="submit" label="Thêm khách" [loading]="saving()" />
        </div>
      </form>
    </p-dialog>
  `,
})
export class CustomerBox {
  private readonly access = inject(AccessService);
  private readonly api = inject(CustomerControllerService);
  readonly customer = input<CustomerDto | null>(null);
  readonly cartEmpty = input(true);
  readonly phoneText = input('');
  readonly phoneChange = output<string>();
  readonly lookup = output<string>();
  readonly chooseDefault = output<void>();
  readonly created = output<CustomerDto>();
  readonly clear = output<void>();

  private readonly phone = viewChild<ElementRef<HTMLInputElement>>('phone');
  protected readonly name = computed(() => customerName(this.customer()));
  protected readonly detail = computed(() => customerDetail(this.customer()));
  protected readonly initial = computed(() => {
    const c = this.customer();
    return c?.defaultCustomer ? 'KL' : (c?.name ?? '?').trim().charAt(0).toUpperCase();
  });
  protected readonly canCreate = computed(() => this.access.canAnywhere('CUSTOMER_EDIT'));

  protected readonly creating = signal(false);
  protected readonly saving = signal(false);
  protected readonly errors = signal<Record<string, string>>({});
  protected readonly createError = signal<string | null>(null);
  protected form: NewCustomer = this.blank('');
  protected readonly genders = [
    { label: 'Nam', value: 'MALE' as Gender },
    { label: 'Nữ', value: 'FEMALE' as Gender },
  ];

  private blank(phone: string): NewCustomer {
    return { name: '', phoneNumber: phone, gender: null, dateOfBirth: '', address: '' };
  }

  protected onPhone(text: string): void {
    this.phoneChange.emit(text);
    const value = digits(text);
    if (value.length === 10) {
      this.lookup.emit(value);
    }
  }

  protected lookupNow(): void {
    const value = digits(this.phoneText());
    if (value.length > 0) {
      this.lookup.emit(value);
    }
  }

  focusPhone(): void {
    const input = this.phone()?.nativeElement;
    input?.focus();
    input?.select();
  }

  protected openCreate(): void {
    this.form = this.blank(digits(this.phoneText()));
    this.errors.set({});
    this.createError.set(null);
    this.creating.set(true);
  }

  protected async create(): Promise<void> {
    const f = this.form;
    const errors: Record<string, string> = {};
    if (!f.name.trim()) errors['name'] = 'Vui lòng nhập họ tên';
    const phone = digits(f.phoneNumber);
    if (!phone) errors['phoneNumber'] = 'Chưa nhập số điện thoại';
    else if (!PHONE.test(phone)) errors['phoneNumber'] = PHONE_MESSAGE;
    if (!f.gender) errors['gender'] = 'Vui lòng chọn giới tính';
    const birthday = parseBirthday(f.dateOfBirth);
    if (!birthday) errors['dateOfBirth'] = 'Ngày sinh không hợp lệ (dd/MM/yyyy)';
    if (!f.address.trim()) errors['address'] = 'Vui lòng nhập địa chỉ';
    this.errors.set(errors);
    if (Object.keys(errors).length > 0 || this.saving()) {
      return;
    }
    this.saving.set(true);
    this.createError.set(null);
    try {
      const customer = await firstValueFrom(
        this.api.customerCreate(
          {
            name: f.name.trim(),
            phoneNumber: phone,
            gender: f.gender!,
            dateOfBirth: birthday!,
            address: f.address.trim(),
          },
          { context: silentErrors() },
        ),
      );
      this.creating.set(false);
      this.created.emit(customer);
    } catch (error) {
      const problem = toProblem(error);
      if (Object.keys(problem.fieldErrors).length > 0) {
        this.errors.set({ ...problem.fieldErrors });
      } else {
        this.createError.set(describe(problem));
      }
    } finally {
      this.saving.set(false);
    }
  }
}
