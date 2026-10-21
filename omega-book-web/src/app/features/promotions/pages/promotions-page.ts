import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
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
import type {
  PromotionDetailDto,
  PromotionLogDto,
  PromotionStatus,
  PromotionSummaryDto,
} from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { ReasonDialog, ReasonQuestion } from '../../../shared/ui/reason-dialog';
import { LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { labelOf } from '../../../shared/utils/catalog-labels';
import { EventItem, EventList } from '../../../shared/ui/event-list';
import { PromotionEditor } from '../components/promotion-editor';
import {
  PROMOTION_ACTIONS,
  PROMOTION_KINDS,
  PROMOTION_STATUSES,
  promotionActionTone,
  promotionEditable,
  promotionKindLabel,
  promotionStatusLabel,
  promotionTone,
} from '../data/promo-labels';
import {
  activateMessage,
  audience,
  conditions,
  details,
  discountText,
  draftOf,
  headline,
  period,
  timing,
  todayIso,
  warningText,
  where,
} from '../data/promotion-text';
import { periodProgress } from '../data/period-progress';
import { NO_RIGHT, PromotionFilters, PromotionsStore } from '../data/promotions.store';

/**
 * Chương trình khuyến mãi (PromotionsView của máy quầy): danh sách lọc theo loại, trạng thái, cửa
 * hàng áp dụng; ngăn kéo chi tiết với câu "chương trình này", cảnh báo, sản phẩm, lịch sử; lưu
 * nháp, kích hoạt, dừng có lí do, xoá nháp.
 */
@Component({
  selector: 'ob-promotions-page',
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
    Badge,
    CanDirective,
    DetailHeader,
    EventList,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
    PromotionEditor,
    ReasonDialog,
  ],
  providers: [PromotionsStore, ConfirmationService],
  templateUrl: './promotions-page.html',
  styles: `
    .ob-promo-icon {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 2.25rem;
      height: 2.25rem;
      border-radius: var(--ob-radius-md);
      background: var(--ob-accent-soft);
      color: var(--ob-accent);
    }
    .ob-promo-icon-order {
      background: var(--ob-success-soft);
      color: var(--ob-success);
    }
    .ob-promo-discount {
      color: var(--ob-text-primary);
      font-size: var(--ob-text-md);
      font-weight: 700;
    }
    .ob-promo-bar {
      width: 100%;
      max-width: 12rem;
    }
    .ob-promo-summary {
      display: flex;
      gap: 0.875rem;
      padding: 1rem 1.125rem;
      border: 1px solid var(--ob-accent-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-accent-softer);
    }
    .ob-promo-summary-icon {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 2.25rem;
      height: 2.25rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-accent-soft);
      color: var(--ob-accent);
    }
    .ob-promo-summary-lines {
      display: flex;
      flex-direction: column;
      gap: 0.2rem;
      margin: 0.25rem 0 0;
      padding-left: 1.1rem;
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-sm);
      list-style: disc;
    }
  `,
})
export class PromotionsPage {
  protected readonly store = inject(PromotionsStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly discountText = discountText;
  protected readonly conditions = conditions;
  protected readonly period = period;
  protected readonly statusLabel = promotionStatusLabel;
  protected readonly statusTone = promotionTone;
  protected readonly kindLabel = promotionKindLabel;
  protected readonly editable = promotionEditable;
  protected readonly warningText = warningText;
  protected readonly audience = audience;
  protected readonly NO_RIGHT = NO_RIGHT;
  private readonly today = todayIso();

  protected kindIcon(kind: string | null | undefined): string {
    return kind === 'ORDER' ? 'pi-receipt' : 'pi-tag';
  }

  protected progressOf(start: string | null | undefined, end: string | null | undefined) {
    return periodProgress(start, end, this.today);
  }

  protected rowTiming(
    status: PromotionStatus | null | undefined,
    start: string | null | undefined,
    end: string | null | undefined,
  ): string {
    return status === 'STOPPED' ? '' : timing(status, start, end, this.today);
  }

  protected readonly kindOptions = [
    { label: 'Loại: Tất cả', value: null },
    ...PROMOTION_KINDS.map((k) => ({ label: k.label, value: k.value })),
  ];
  protected readonly statusOptions = [
    { label: 'Trạng thái: Tất cả', value: null },
    ...PROMOTION_STATUSES.map((s) => ({ label: s.label, value: s.value })),
  ];
  protected readonly storeOptions = computed(() => [
    { label: 'Áp dụng tại: Tất cả', value: null as string | null },
    ...this.store
      .stores()
      .map((s) => ({ label: s.name ?? s.storeId ?? '', value: s.storeId ?? null })),
  ]);

  protected readonly reasonFor = signal<PromotionDetailDto | null>(null);
  protected readonly reasonQuestion = signal<ReasonQuestion | null>(null);

  constructor() {
    this.store.init();
  }

  protected setFilters(patch: Partial<PromotionFilters>): void {
    void this.list.setFilters(patch);
  }

  protected whereOf(item: PromotionSummaryDto): string {
    return where(item.allStores, item.storeNames ?? []);
  }

  protected whereDetail(d: PromotionDetailDto): string {
    return where(
      d.allStores,
      (d.stores ?? []).map((s) => s.name ?? s.storeId ?? ''),
    );
  }

  protected is(d: PromotionDetailDto, ...statuses: PromotionStatus[]): boolean {
    return !!d.status && statuses.includes(d.status);
  }

  protected summary(d: PromotionDetailDto): { headline: string; lines: string[] } {
    const draft = draftOf(d);
    return { headline: headline(draft), lines: details(draft) };
  }

  protected timingOf(d: PromotionDetailDto): string {
    return timing(d.status, d.promotion?.startedDate, d.promotion?.endedDate, todayIso());
  }

  protected history(d: PromotionDetailDto): EventItem[] {
    return (d.history ?? []).map((log: PromotionLogDto) => ({
      label: labelOf(PROMOTION_ACTIONS, log.action),
      tone: promotionActionTone(log.action),
      meta: `${formatDate(log.at, 'datetime')} · ${log.employeeName ?? ''}`,
      detail: log.detail,
    }));
  }

  protected async activate(d: PromotionDetailDto): Promise<void> {
    const yes = await ask(this.confirmation, {
      header: 'Kích hoạt khuyến mãi',
      message: activateMessage(d),
      acceptLabel: 'Kích hoạt',
    });
    if (yes) {
      await this.store.activate(d);
    }
  }

  protected askStop(d: PromotionDetailDto): void {
    this.reasonFor.set(d);
    this.reasonQuestion.set({
      header: 'Dừng khuyến mãi',
      message: `Dừng chương trình "${d.promotion?.name}" ngay bây giờ? Hoá đơn tính tiền sau lúc này không còn được hưởng. Lí do:`,
    });
  }

  protected closeReason(): void {
    this.reasonFor.set(null);
    this.reasonQuestion.set(null);
  }

  protected async reasonGiven(reason: string): Promise<void> {
    const d = this.reasonFor();
    if (d) {
      await this.store.stop(d, reason);
    }
    this.closeReason();
  }

  protected async remove(d: PromotionDetailDto): Promise<void> {
    const yes = await ask(this.confirmation, {
      header: 'Xoá nháp',
      message: `Xoá chương trình nháp "${d.promotion?.name}"?\n\nKhông khôi phục được.`,
      acceptLabel: 'Xoá nháp',
      danger: true,
    });
    if (yes) {
      await this.store.remove(d);
    }
  }
}
