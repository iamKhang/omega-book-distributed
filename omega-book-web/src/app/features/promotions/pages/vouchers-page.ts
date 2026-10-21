import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DialogModule } from 'primeng/dialog';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type {
  VoucherBatchDetailDto,
  VoucherBatchStatus,
  VoucherBatchSummaryDto,
} from '../../../core/api/model';
import { formatMoney } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { ReasonDialog, ReasonQuestion } from '../../../shared/ui/reason-dialog';
import { LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { BatchPanel } from '../components/batch-panel';
import { NO_MANAGE } from '../components/issue-panel';
import { VoucherBatchEditor } from '../components/voucher-batch-editor';
import { VoucherLookupDialog, VoucherUnlockDialog } from '../components/voucher-dialogs';
import { BATCH_STATUSES, batchEditable, batchStatusLabel, batchTone } from '../data/promo-labels';
import { where } from '../data/promotion-text';
import { progressParts, progressText, validity, voucherDiscount } from '../data/voucher-text';
import { VoucherFilters, VouchersStore, activateBatchMessage } from '../data/vouchers.store';

/**
 * Voucher (VouchersView của máy quầy): đợt phát hành mã giảm giá dùng một lần; danh sách lọc theo
 * trạng thái, cửa hàng; ngăn kéo chi tiết; thêm đợt, tra mã, mở khoá nhập voucher.
 */
@Component({
  selector: 'ob-vouchers-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    ConfirmDialogModule,
    DialogModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    Badge,
    BatchPanel,
    CanDirective,
    ListRow,
    ListView,
    LoadingState,
    PageHeader,
    ReasonDialog,
    VoucherBatchEditor,
    VoucherLookupDialog,
    VoucherUnlockDialog,
  ],
  providers: [VouchersStore, ConfirmationService],
  templateUrl: './vouchers-page.html',
  styles: `
    .ob-batch-icon {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 2.25rem;
      height: 2.25rem;
      border-radius: var(--ob-radius-md);
      background: var(--ob-accent-soft);
      color: var(--ob-accent);
    }
    .ob-batch-discount {
      color: var(--ob-text-primary);
      font-size: var(--ob-text-md);
      font-weight: 700;
    }
  `,
})
export class VouchersPage {
  protected readonly store = inject(VouchersStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;

  protected readonly money = formatMoney;
  protected readonly discount = voucherDiscount;
  protected readonly validity = validity;
  protected readonly progress = progressText;
  protected readonly statusLabel = batchStatusLabel;
  protected readonly statusTone = batchTone;
  protected readonly editable = batchEditable;
  protected readonly NO_MANAGE = NO_MANAGE;

  protected readonly statusOptions = [
    { label: 'Trạng thái: Tất cả', value: null },
    ...BATCH_STATUSES.map((s) => ({ label: s.label, value: s.value })),
  ];
  protected readonly storeOptions = computed(() => [
    { label: 'Cửa hàng: Tất cả', value: null as string | null },
    ...this.store
      .stores()
      .map((s) => ({ label: s.name ?? s.storeId ?? '', value: s.storeId ?? null })),
  ]);

  protected readonly lookupOpen = signal(false);
  protected readonly unlockOpen = signal(false);
  protected readonly reasonFor = signal<VoucherBatchDetailDto | null>(null);
  protected readonly reasonQuestion = signal<ReasonQuestion | null>(null);

  constructor() {
    this.store.init();
  }

  protected setFilters(patch: Partial<VoucherFilters>): void {
    void this.list.setFilters(patch);
  }

  protected whereOf(item: VoucherBatchSummaryDto): string {
    return where(item.allStores, item.storeNames ?? []);
  }

  protected bar(item: VoucherBatchSummaryDto) {
    return progressParts(item.counts).filter((p) => p.key !== 'unissued');
  }

  protected is(d: VoucherBatchDetailDto, ...statuses: VoucherBatchStatus[]): boolean {
    return !!d.status && statuses.includes(d.status);
  }

  protected async activate(d: VoucherBatchDetailDto): Promise<void> {
    const yes = await ask(this.confirmation, {
      header: 'Kích hoạt đợt voucher',
      message: activateBatchMessage(d),
      acceptLabel: 'Kích hoạt',
    });
    if (yes) {
      await this.store.activate(d);
    }
  }

  protected askStop(d: VoucherBatchDetailDto): void {
    this.reasonFor.set(d);
    this.reasonQuestion.set({
      header: 'Dừng đợt voucher',
      message: `Dừng đợt "${d.batch?.name}" ngay bây giờ? Mọi mã chưa dùng của đợt mất hiệu lực, không chạy lại được. Lí do:`,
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

  protected async remove(d: VoucherBatchDetailDto): Promise<void> {
    const yes = await ask(this.confirmation, {
      header: 'Xoá nháp',
      message: `Xoá đợt nháp "${d.batch?.name}" cùng mọi mã của đợt?`,
      acceptLabel: 'Xoá nháp',
      danger: true,
    });
    if (yes) {
      await this.store.remove(d);
    }
  }
}
