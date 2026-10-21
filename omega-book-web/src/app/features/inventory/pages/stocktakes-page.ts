import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { StocktakeDto } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { ProgressCell } from '../../../shared/ui/progress-cell';
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { StatusTimeline } from '../../../shared/ui/status-timeline';
import { ask } from '../../../shared/utils/ask';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import {
  STOCKTAKE_STATUSES,
  orDash,
  signed,
  signedClass,
  stocktakeStatusLabel,
  stocktakeSteps,
  stocktakeTone,
} from '../../../shared/utils/stock-text';
import { CountSheetDialog } from '../components/count-sheet-dialog';
import { StocktakeOpenDialog } from '../components/stocktake-open-dialog';
import { balanceMessage, missingReasons } from '../data/count-sheet';
import {
  NOT_MINE_COUNT,
  NO_BALANCE,
  NO_CANCEL,
  StocktakesStore,
  isOpen,
} from '../data/stocktakes.store';
import { DetailHeader } from '../../../shared/ui/detail-header';

/** Kiểm kê (StocktakesView của máy quầy). */
@Component({
  selector: 'ob-stocktakes-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DetailHeader,
    ErrorState,
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    DocFilters,
    ListRow,
    ListView,
    LoadingState,
    PageHeader,
    ProgressCell,
    StatusTimeline,
    CountSheetDialog,
    StocktakeOpenDialog,
  ],
  providers: [StocktakesStore, ConfirmationService],
  templateUrl: './stocktakes-page.html',
  styleUrls: ['../documents.css', './stocktakes-page.css'],
})
export class StocktakesPage {
  protected readonly store = inject(StocktakesStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly statuses = STOCKTAKE_STATUSES;
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly orDash = orDash;
  protected readonly signed = signed;
  protected readonly signedClass = signedClass;
  protected readonly statusLabel = stocktakeStatusLabel;
  protected readonly statusTone = stocktakeTone;
  protected readonly steps = stocktakeSteps;
  protected readonly isOpen = isOpen;
  protected readonly missing = missingReasons;
  protected readonly NOT_MINE_COUNT = NOT_MINE_COUNT;
  protected readonly NO_BALANCE = NO_BALANCE;
  protected readonly NO_CANCEL = NO_CANCEL;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected async balance(shown: StocktakeDto): Promise<void> {
    const fresh = await this.store.prepareBalance(shown);
    if (!fresh) {
      return;
    }
    const yes = await ask(this.confirmation, {
      header: `Cân bằng kho ${fresh.stocktakeId}`,
      message: balanceMessage(fresh),
      acceptLabel: 'Cân bằng kho',
    });
    if (yes) {
      await this.store.balance(fresh);
    }
  }

  protected async cancel(stocktake: StocktakeDto): Promise<void> {
    const yes = await ask(this.confirmation, {
      header: 'Huỷ phiếu',
      message: 'Huỷ phiếu kiểm kê? Số đếm sẽ không được dùng và tồn kho giữ nguyên.',
      acceptLabel: 'Huỷ phiếu',
      danger: true,
    });
    if (yes) {
      await this.store.cancel(stocktake);
    }
  }

  /** Phần trăm sản phẩm đã đếm (thanh dưới ô "Sản phẩm đã đếm"). */
  protected countedPercent(stocktake: StocktakeDto): number {
    return stocktake.lineCount > 0
      ? Math.round((stocktake.countedCount / stocktake.lineCount) * 100)
      : 0;
  }

  protected retry(): void {
    const id = this.detail.selectedId();
    if (id) {
      void this.detail.show(id);
    }
  }
}
