import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';

import { CanDirective } from '../../../core/access/can.directive';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { EmptyState, LoadingState } from '../../../shared/ui/states';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { initials } from '../../../shared/utils/text';
import { DayCloseDialog } from '../components/day-close-dialog';
import {
  atmIn,
  attention,
  cashIn,
  differs,
  handling,
  statusLabel,
  varianceText,
  varianceTone,
} from '../data/cash-rules';
import { DayCloseStore } from '../data/day-close.store';

/** Kết toán ngày (DayCloseView của máy quầy). */
@Component({
  selector: 'ob-day-close-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    TableModule,
    TagModule,
    CanDirective,
    DayCloseDialog,
    DetailHeader,
    DocFilters,
    EmptyState,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
  ],
  providers: [DayCloseStore, ConfirmationService],
  templateUrl: './day-close-page.html',
  styleUrl: './cash-ui.css',
})
export class DayClosePage {
  protected readonly store = inject(DayCloseStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly date = formatDate;
  protected readonly money = formatMoney;
  protected readonly initials = initials;
  protected readonly cashIn = cashIn;
  protected readonly atmIn = atmIn;
  protected readonly varianceText = varianceText;
  protected readonly varianceTone = varianceTone;
  protected readonly differs = differs;
  protected readonly attention = attention;
  protected readonly handling = handling;
  protected readonly statusLabel = statusLabel;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  /** "Khớp", "Thừa 10.000 ₫"... viết thường cho câu "(khớp so với hệ thống)". */
  protected lower(text: string): string {
    return text.charAt(0).toLowerCase() + text.slice(1);
  }
}
