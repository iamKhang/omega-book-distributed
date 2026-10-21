import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';
import { TagModule } from 'primeng/tag';

import type { CashCountLine } from '../../../core/api/model';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { DateRangeFilter } from '../../../shared/ui/date-range-filter';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { DateRange } from '../../../shared/utils/date-range';
import { LegacyCashStore } from '../data/legacy-cash.store';

/** Phiếu kiểm tiền, kết toán của hệ thống cũ (LegacyCashView của máy quầy), chỉ xem. */
@Component({
  selector: 'ob-legacy-cash-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    NgTemplateOutlet,
    DrawerModule,
    TableModule,
    TabsModule,
    TagModule,
    Badge,
    DateRangeFilter,
    DetailHeader,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
  ],
  providers: [LegacyCashStore],
  templateUrl: './legacy-cash-page.html',
  styleUrl: './cash-ui.css',
})
export class LegacyCashPage {
  protected readonly store = inject(LegacyCashStore);
  protected readonly tab = signal<'counts' | 'vouchers'>('counts');
  protected readonly date = formatDate;
  protected readonly money = formatMoney;
  private vouchersLoaded = false;

  constructor() {
    void this.store.counts.searchNow();
  }

  protected setTab(value: string | number | undefined): void {
    const tab = value === 'vouchers' ? 'vouchers' : 'counts';
    this.tab.set(tab);
    if (tab === 'vouchers' && !this.vouchersLoaded) {
      this.vouchersLoaded = true;
      void this.store.vouchers.searchNow();
    }
  }

  protected period(from: string | undefined, to: string | undefined): string {
    return `${formatDate(from, 'datetime')} - ${formatDate(to, 'datetime')}`;
  }

  protected setCountDates(range: DateRange): void {
    void this.store.counts.setFilters(range);
  }

  protected setVoucherDates(range: DateRange): void {
    void this.store.vouchers.setFilters(range);
  }

  protected amount(line: CashCountLine): number {
    return line.denomination * line.quantity;
  }
}
