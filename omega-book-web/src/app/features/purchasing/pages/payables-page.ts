import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { SupplierBalanceDto, SupplierTransactionDto } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { Ledger } from '../components/ledger';
import { PaymentDialog } from '../components/payment-dialog';
import { PayablesStore } from '../data/payables.store';
import { OLDEST_FIRST, balanceState, balanceTone, pastDue } from '../data/payment-rules';

/** Công nợ nhà cung cấp (PayablesView của máy quầy): toàn chuỗi, kế toán thanh toán. */
@Component({
  selector: 'ob-payables-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
    Ledger,
    PaymentDialog,
  ],
  providers: [PayablesStore, ConfirmationService],
  template: `
    <ob-page-header
      title="Công nợ nhà cung cấp"
      subtitle="Toàn chuỗi; dòng đỏ có khoản quá hạn. Thanh toán trừ khoản nợ cũ nhất trước"
    />

    <div class="ob-stat-row mb-3" data-testid="payable-kpis">
      <div class="ob-stat">
        <span class="ob-stat-value" data-testid="payable-total">{{
          money(store.totalBalance())
        }}</span>
        <span class="ob-stat-label">Tổng phải trả</span>
      </div>
      <div class="ob-stat">
        <span class="ob-stat-value" [class.ob-danger]="store.totalOverdue() > 0">
          {{ money(store.totalOverdue()) }}
        </span>
        <span class="ob-stat-label">Quá hạn</span>
      </div>
      <div class="ob-stat">
        <span class="ob-stat-value">{{ number(store.owing()) }}</span>
        <span class="ob-stat-label">Nhà cung cấp còn nợ</span>
      </div>
    </div>

    <ob-list-view
      [list]="list"
      searchHint="Mã hoặc tên nhà cung cấp"
      emptyTitle="Không còn công nợ"
      emptyDetail="Mỗi lần nhận hàng ghi một khoản nợ nhà cung cấp, hạn = ngày nhận + số ngày nợ."
      emptyIcon="pi-wallet"
    >
      <ng-container filters>
        <p-select
          inputId="filter-outstanding"
          ariaLabel="Còn nợ"
          [options]="outstanding"
          optionLabel="label"
          optionValue="value"
          [ngModel]="list.filters().outstandingOnly"
          (ngModelChange)="list.setFilters({ outstandingOnly: $event })"
        />
      </ng-container>
      <p-table [value]="list.items()" dataKey="supplierId" styleClass="text-sm" [rowHover]="true">
        <ng-template #header>
          <tr>
            <th>Mã NCC</th>
            <th>Nhà cung cấp</th>
            <th class="text-right">Số ngày nợ</th>
            <th class="text-right">Còn phải trả</th>
            <th class="text-right">Quá hạn</th>
            <th>Hạn gần nhất</th>
            <th>Tình trạng</th>
          </tr>
        </ng-template>
        <ng-template #body let-b>
          <tr
            obListRow
            (rowOpen)="store.open(b)"
            [class.p-highlight]="detail.selectedId() === b.supplierId"
            [class.ob-row-alert]="b.overdueAmount > 0"
            [attr.data-testid]="'payable-row-' + b.supplierId"
          >
            <td class="whitespace-nowrap">{{ b.supplierId }}</td>
            <td>{{ b.supplierName }}</td>
            <td class="text-right">{{ number(b.paymentTermDays) }}</td>
            <td class="text-right whitespace-nowrap">{{ money(b.balance) }}</td>
            <td class="text-right whitespace-nowrap">
              {{ b.overdueAmount > 0 ? money(b.overdueAmount) : '' }}
            </td>
            <td class="whitespace-nowrap">
              {{ b.nextDueDate ? date(b.nextDueDate, 'date') : '' }}
            </td>
            <td><p-tag [value]="state(b)" [severity]="tone(state(b))" /></td>
          </tr>
        </ng-template>
      </p-table>
    </ob-list-view>

    <p-drawer
      position="right"
      [visible]="detail.open()"
      (visibleChange)="$event ? null : detail.close()"
      [header]="'Công nợ ' + (detail.selected()?.supplierName ?? detail.selectedId() ?? '')"
      styleClass="w-full md:w-[52rem]"
    >
      @if (detail.selected(); as b) {
        <div class="flex flex-col gap-4" data-testid="payable-detail">
          <div>
            <div class="flex flex-wrap items-center gap-2">
              <h3 class="text-lg font-semibold">{{ b.supplierName }}</h3>
              <p-tag [value]="state(b)" [severity]="tone(state(b))" />
            </div>
            <p class="ob-muted text-sm">
              Mã {{ b.supplierId }} · được nợ {{ b.paymentTermDays }} ngày kể từ ngày nhận
            </p>
          </div>
          <div class="grid gap-2 md:grid-cols-3">
            <ob-money-box
              label="Còn phải trả"
              [value]="money(b.balance)"
              testId="payable-balance"
            />
            <ob-money-box
              label="Quá hạn"
              [value]="money(b.overdueAmount)"
              [tone]="b.overdueAmount > 0 ? 'danger' : 'secondary'"
            />
            <ob-money-box
              label="Hạn gần nhất"
              [value]="b.nextDueDate ? date(b.nextDueDate, 'date') : '—'"
              [tone]="pastDue(b.nextDueDate) ? 'danger' : 'secondary'"
            />
          </div>
          @if (b.overdueAmount > 0) {
            <p class="ob-callout ob-callout-warn text-sm">
              <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
              Có {{ money(b.overdueAmount) }} đã quá hạn thanh toán. {{ oldestFirst }}
            </p>
          }
          <ob-ledger [supplierId]="b.supplierId ?? ''" [version]="store.ledgerVersion()" />
        </div>
      } @else if (detail.loadError(); as error) {
        <p class="ob-danger text-sm" role="alert">Không tải được công nợ: {{ error }}</p>
      } @else {
        <ob-loading-state text="Đang tải công nợ..." />
      }
      <ng-template #footer>
        @if (detail.selected(); as b) {
          <div class="flex justify-end gap-2">
            <span
              *obCan="'PAYABLE_PAY'"
              [pTooltip]="b.balance > 0 ? '' : 'Nhà cung cấp không còn nợ'"
            >
              <p-button
                label="Thanh toán"
                icon="pi pi-wallet"
                data-testid="payable-pay"
                [disabled]="b.balance <= 0"
                (onClick)="store.startPay(b)"
              />
            </span>
          </div>
        }
      </ng-template>
    </p-drawer>

    <ob-payment-dialog
      [balance]="store.paying()"
      (paid)="paid($event)"
      (cancelled)="store.closePay()"
    />
    <p-confirmdialog />
  `,
})
export class PayablesPage {
  protected readonly store = inject(PayablesStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly state = balanceState;
  protected readonly tone = balanceTone;
  protected readonly pastDue = pastDue;
  protected readonly oldestFirst = OLDEST_FIRST;
  protected readonly outstanding = [
    { label: 'Chỉ nhà cung cấp còn nợ', value: true },
    { label: 'Tất cả', value: false },
  ];

  constructor() {
    void this.list.searchNow();
  }

  protected paid(payment: SupplierTransactionDto): void {
    const balance: SupplierBalanceDto | null = this.store.paying();
    if (balance) {
      void this.store.paid(balance, payment);
    }
  }
}
