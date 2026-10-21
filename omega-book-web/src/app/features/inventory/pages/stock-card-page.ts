import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';
import { TagModule } from 'primeng/tag';

import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DateRangeFilter } from '../../../shared/ui/date-range-filter';
import { ListView } from '../../../shared/ui/list-view';
import { EmptyState } from '../../../shared/ui/states';
import { DateRange } from '../../../shared/utils/date-range';
import {
  MOVEMENT_TYPES,
  STOCK_BUCKETS,
  bucketLabel,
  movementLabel,
  movementTone,
  signed,
  signedClass,
} from '../../../shared/utils/stock-text';
import { CardFilters, StockCardStore } from '../data/stock-card.store';
import { PageHeader } from '../../../shared/ui/page-header';
import { Section } from '../../../shared/ui/section';

/**
 * Thẻ kho (StockCardView của máy quầy): tab "Thẻ kho" (sổ cái từng lần tồn thay đổi) và tab
 * "Nhập – xuất – tồn" (báo cáo theo kỳ). Mở từ Tồn kho với `?store=&product=` thì lọc sẵn.
 */
@Component({
  selector: 'ob-stock-card-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    PageHeader,
    Section,
    FormsModule,
    ButtonModule,
    InputTextModule,
    SelectModule,
    TableModule,
    TabsModule,
    TagModule,
    DateRangeFilter,
    EmptyState,
    ListView,
  ],
  providers: [StockCardStore],
  templateUrl: './stock-card-page.html',
  styleUrls: ['../documents.css', './stock-card-page.css'],
})
export class StockCardPage {
  protected readonly store = inject(StockCardStore);
  protected readonly list = this.store.list;
  protected readonly tab = signal<string | number | undefined>('card');

  protected readonly types = [{ label: 'Nghiệp vụ: Tất cả', value: null }, ...MOVEMENT_TYPES];
  protected readonly buckets = [{ label: 'Kho: Tất cả', value: null }, ...STOCK_BUCKETS];
  protected readonly reportBuckets = STOCK_BUCKETS;
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly signed = signed;
  protected readonly signedClass = signedClass;
  protected readonly movement = movementLabel;
  protected readonly movementTone = movementTone;
  protected readonly bucket = bucketLabel;
  protected readonly reference = signal('');

  constructor() {
    const params = inject(ActivatedRoute).snapshot.queryParamMap;
    this.store.init(params.get('store'), params.get('product'));
  }

  protected setFilters(patch: Partial<CardFilters>): void {
    void this.list.setFilters(patch);
  }

  protected setDates(range: DateRange): void {
    void this.list.setFilters({ from: range.from, to: range.to });
  }

  protected applyReference(): void {
    const value = this.reference().trim();
    void this.list.setFilters({ referenceId: value === '' ? null : value });
  }
}
