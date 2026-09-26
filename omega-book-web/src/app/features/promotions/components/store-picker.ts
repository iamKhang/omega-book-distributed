import { ChangeDetectionStrategy, Component, computed, inject, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CheckboxModule } from 'primeng/checkbox';
import { RadioButtonModule } from 'primeng/radiobutton';

import { AccessService } from '../../../core/access/access.service';
import type { Permission, StoreDto } from '../../../core/api/model';
import { StoreChoice } from '../data/store-choice';

/**
 * Nơi áp dụng của chương trình, đợt voucher (StorePicker của máy quầy): toàn chuỗi (cần quyền ở mọi
 * cửa hàng) hoặc chọn từng cửa hàng; cửa hàng không có quyền quản lí thì không chọn được.
 */
@Component({
  selector: 'ob-store-picker',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, CheckboxModule, RadioButtonModule],
  template: `
    <fieldset class="flex flex-col gap-2" data-testid="store-picker">
      <legend class="sr-only">Nơi áp dụng</legend>
      <div class="flex flex-wrap gap-4">
        <span
          class="flex items-center gap-2"
          [title]="everyStore() ? '' : 'Áp dụng toàn chuỗi cần quyền quản lí ở mọi cửa hàng'"
        >
          <p-radiobutton
            name="stores-mode"
            [value]="true"
            inputId="stores-all"
            [disabled]="locked() || !everyStore()"
            [ngModel]="value().allStores"
            (ngModelChange)="setAll(true)"
          />
          <label for="stores-all">Toàn chuỗi</label>
        </span>
        <span class="flex items-center gap-2">
          <p-radiobutton
            name="stores-mode"
            [value]="false"
            inputId="stores-some"
            [disabled]="locked()"
            [ngModel]="value().allStores"
            (ngModelChange)="setAll(false)"
          />
          <label for="stores-some">Chọn cửa hàng</label>
        </span>
      </div>
      <div class="flex flex-wrap gap-x-4 gap-y-2">
        @for (store of stores(); track store.storeId) {
          <span
            class="flex items-center gap-2"
            [title]="
              allowed(store) ? tooltip(store) : 'Bạn không có quyền quản lí tại cửa hàng này'
            "
          >
            <p-checkbox
              [binary]="true"
              [inputId]="'store-' + store.storeId"
              [disabled]="value().allStores || locked() || !allowed(store)"
              [ngModel]="value().storeIds.includes(store.storeId!)"
              (ngModelChange)="toggle(store.storeId!, $event)"
            />
            <label [for]="'store-' + store.storeId">{{ store.name }}</label>
          </span>
        }
      </div>
      @if (error(); as message) {
        <small class="ob-field-error" role="alert" data-testid="stores-error">{{ message }}</small>
      }
    </fieldset>
  `,
})
export class StorePicker {
  readonly stores = input.required<readonly StoreDto[]>();
  readonly permission = input.required<Permission>();
  readonly value = input.required<StoreChoice>();
  readonly locked = input(false);
  readonly error = input<string | null>(null);
  readonly changed = output<StoreChoice>();

  private readonly access = inject(AccessService);

  protected readonly everyStore = computed(() => {
    const list = this.stores();
    return list.length > 0 && list.every((s) => this.allowed(s));
  });

  protected allowed(store: StoreDto): boolean {
    return this.access.canAt(this.permission(), store.storeId);
  }

  protected tooltip(store: StoreDto): string {
    return store.storeId + (store.address ? ' - ' + store.address : '');
  }

  protected setAll(allStores: boolean): void {
    this.changed.emit({ ...this.value(), allStores });
  }

  protected toggle(storeId: string, checked: boolean): void {
    const ids = this.value().storeIds.filter((id) => id !== storeId);
    // giữ thứ tự cửa hàng như danh sách
    const next = checked ? [...ids, storeId] : ids;
    const order = this.stores().map((s) => s.storeId);
    next.sort((a, b) => order.indexOf(a) - order.indexOf(b));
    this.changed.emit({ ...this.value(), storeIds: next });
  }
}
