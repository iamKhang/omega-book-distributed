import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { ProgressBarModule } from 'primeng/progressbar';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type {
  CustomerBillDto,
  CustomerPurchaseSummaryDto,
  ReturnOrderSummaryDto,
} from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { BillDetail } from '../../../shared/ui/bill-detail';
import { DateRangeFilter } from '../../../shared/ui/date-range-filter';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { Section } from '../../../shared/ui/section';
import { StatCard } from '../../../shared/ui/stat-card';
import { EmptyState, ErrorState, LoadingState } from '../../../shared/ui/states';
import { methodTone } from '../../../shared/utils/bill-text';
import { methodName } from '../../../shared/utils/payment-methods';
import { statusLabel, statusTone, typeLabel, typeTone } from '../../../shared/utils/return-labels';
import { initials } from '../../../shared/utils/text';
import {
  billState,
  historyTiles,
  itemsText,
  productDetail,
  productShare,
  rangeCaption,
} from '../data/customer-history';
import { CustomerHistoryStore, HistoryTab } from '../data/customer-history.store';
import { rankLabel, rankProgress, rankTone, toNextRank } from '../data/customer-text';

/** Ô chỉ số khi chưa có số liệu (đang tải lần đầu). */
const LOADING_SUMMARY: CustomerPurchaseSummaryDto = {
  billCount: 0,
  totalSpent: 0,
  averageBill: 0,
  itemCount: 0,
  returnCount: 0,
  pendingReturnCount: 0,
  refunded: 0,
  netSpent: 0,
};

/**
 * Lịch sử mua hàng của một khách (`/sales/customers/:id`, chỉ có ở bản web): chỉ số theo khoảng
 * ngày, hoá đơn (mở chi tiết, in lại), đơn đổi trả, sản phẩm hay mua, điểm và hạng. Hoá đơn đang mở
 * ghi trên đường dẫn (`?bill=HD...`) để gửi lại hoặc tải lại trang vẫn mở đúng hoá đơn. Hoá đơn,
 * chỉ số cần BILL_VIEW; đổi trả cần RETURN_VIEW.
 */
@Component({
  selector: 'ob-customer-history-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    ButtonModule,
    DrawerModule,
    ProgressBarModule,
    TableModule,
    TabsModule,
    TagModule,
    TooltipModule,
    CanDirective,
    BillDetail,
    DateRangeFilter,
    EmptyState,
    ErrorState,
    ListRow,
    ListView,
    LoadingState,
    PageHeader,
    Section,
    StatCard,
  ],
  providers: [CustomerHistoryStore],
  templateUrl: './customer-history-page.html',
})
export class CustomerHistoryPage {
  protected readonly store = inject(CustomerHistoryStore);
  private readonly router = inject(Router);

  /** Mã khách trên đường dẫn. */
  readonly id = input.required<string>();
  /** Hoá đơn đang mở (`?bill=`). */
  readonly bill = input<string | undefined>(undefined);

  private readonly chosenTab = signal<HistoryTab | null>(null);
  protected readonly tab = computed<HistoryTab>(
    () => this.chosenTab() ?? (this.store.canBills() ? 'bills' : 'returns'),
  );

  protected readonly tiles = computed(() =>
    this.store.summary() ? this.store.tiles() : historyTiles(LOADING_SUMMARY),
  );
  protected readonly caption = computed(() => rangeCaption(this.store.range()));
  protected readonly ranged = computed(() => {
    const range = this.store.range();
    return range.from !== null || range.to !== null;
  });
  protected readonly subtitle = computed(() => {
    const customer = this.store.customer();
    if (!customer) {
      return this.store.customerId() ?? '';
    }
    return [customer.name, customer.customerId, customer.phoneNumber].filter(Boolean).join(' · ');
  });
  protected readonly progress = computed(() => {
    const customer = this.store.customer();
    const value = customer ? rankProgress(customer) : null;
    return value === null ? null : Math.round(value * 100);
  });

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly methodName = methodName;
  protected readonly methodTone = methodTone;
  protected readonly typeLabel = typeLabel;
  protected readonly typeTone = typeTone;
  protected readonly statusLabel = statusLabel;
  protected readonly statusTone = statusTone;
  protected readonly rankLabel = rankLabel;
  protected readonly rankTone = rankTone;
  protected readonly toNextRank = toNextRank;
  protected readonly billState = billState;
  protected readonly itemsText = itemsText;
  protected readonly productDetail = productDetail;
  protected readonly share = (quantity: number) =>
    productShare({ quantity }, this.store.topProducts());
  protected readonly initials = initials;

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => {
        void this.store.load(id);
        const bill = this.bill();
        if (bill && this.store.canBills()) {
          void this.store.openBill({ orderId: bill, returnCount: 0 });
        }
      });
    });
  }

  protected setTab(value: string | number | undefined): void {
    this.chosenTab.set(value === 'returns' ? 'returns' : 'bills');
  }

  protected openBill(row: CustomerBillDto): void {
    void this.store.openBill(row);
    this.setBillParam(row.orderId ?? null);
  }

  protected billVisible(visible: boolean): void {
    if (!visible) {
      this.store.closeBill();
      this.setBillParam(null);
    }
  }

  protected openReturn(row: ReturnOrderSummaryDto): void {
    void this.router.navigate(['/sales/returns'], { queryParams: { q: row.returnOrderId } });
  }

  protected createReturn(orderId: string | undefined): void {
    void this.router.navigate(['/sales/returns/new'], { queryParams: { bill: orderId } });
  }

  private setBillParam(orderId: string | null): void {
    void this.router.navigate([], {
      queryParams: { bill: orderId },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
