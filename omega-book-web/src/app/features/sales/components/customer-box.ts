import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { TooltipModule } from 'primeng/tooltip';

import { AccessService } from '../../../core/access/access.service';
import type { CustomerDto } from '../../../core/api/model';
import { CustomerFormDialog } from '../../../shared/ui/customer-form-dialog';
import { initials } from '../../../shared/utils/text';
import { customerDetail, customerName, digits } from '../data/sales-text';

/**
 * Khách hàng của đơn (CustomerBox của máy quầy): chưa chọn là ô số điện thoại (đủ 10 số thì tự tìm),
 * nút "Khách lẻ" và "Thêm khách" (quyền sửa khách hàng); đã chọn là chip tên, hạng, điểm. Đổi khách
 * được khi giỏ còn trống.
 */
@Component({
  selector: 'ob-customer-box',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './customer-box.css',
  imports: [ButtonModule, InputTextModule, TooltipModule, CustomerFormDialog],
  template: `
    @if (customer(); as c) {
      <div
        class="ob-customer-chip"
        [class.ob-customer-walkin]="c.defaultCustomer"
        data-testid="customer-chip"
      >
        <span class="ob-customer-avatar" aria-hidden="true">
          @if (c.defaultCustomer) {
            <i class="pi pi-user"></i>
          } @else {
            {{ initial() }}
          }
        </span>
        <div class="min-w-0 grow">
          <div class="ob-customer-name" data-testid="customer-name">{{ name() }}</div>
          <div class="ob-customer-detail">{{ detail() }}</div>
        </div>
        <p-button
          icon="pi pi-times"
          [text]="true"
          severity="secondary"
          ariaLabel="Đổi khách (chỉ khi giỏ còn trống)"
          [disabled]="!cartEmpty()"
          (onClick)="clear.emit()"
        />
      </div>
    } @else {
      <div class="flex flex-col gap-2">
        <label class="ob-label" for="sales-phone">Khách hàng</label>
        <div class="ob-customer-row">
          <span class="ob-customer-phone">
            <i class="pi pi-phone" aria-hidden="true"></i>
            <input
              #phone
              pInputText
              id="sales-phone"
              inputmode="tel"
              autocomplete="off"
              placeholder="Số điện thoại khách (F8)"
              [value]="phoneText()"
              (input)="onPhone($any($event.target).value)"
              (keydown.enter)="lookupNow()"
            />
          </span>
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
        @if (detail()) {
          <span class="ob-customer-detail">{{ detail() }}</span>
        }
      </div>
    }

    <ob-customer-form-dialog (saved)="created.emit($event.customer)" />
  `,
})
export class CustomerBox {
  private readonly access = inject(AccessService);
  readonly customer = input<CustomerDto | null>(null);
  readonly cartEmpty = input(true);
  readonly phoneText = input('');
  readonly phoneChange = output<string>();
  readonly lookup = output<string>();
  readonly chooseDefault = output<void>();
  readonly created = output<CustomerDto>();
  readonly clear = output<void>();

  private readonly phone = viewChild<ElementRef<HTMLInputElement>>('phone');
  private readonly dialog = viewChild.required(CustomerFormDialog);
  protected readonly name = computed(() => customerName(this.customer()));
  protected readonly detail = computed(() => customerDetail(this.customer()));
  protected readonly initial = computed(() => {
    const c = this.customer();
    return c?.defaultCustomer ? 'KL' : initials(c?.name ?? '?');
  });
  protected readonly canCreate = computed(() => this.access.canAnywhere('CUSTOMER_EDIT'));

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
    this.dialog().openCreate(digits(this.phoneText()));
  }
}
