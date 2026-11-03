import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import type { PettyCashDto } from '../../../core/api/model';
import {
  PETTY_KINDS,
  PETTY_STATUSES,
  VOID_REASON_MAX,
  canVoid,
  kindLabel,
  kindTone,
  pettyEvents,
  signedAmount,
  statusLabel,
  statusTone,
} from '../../../core/cash/petty-cash-rules';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { EventList } from '../../../shared/ui/event-list';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { NoteDialog, NoteQuestion } from '../../../shared/ui/note-dialog';
import { PageHeader } from '../../../shared/ui/page-header';
import { StatCard } from '../../../shared/ui/stat-card';
import { LoadingState } from '../../../shared/ui/states';
import { StoreScope } from '../../../shared/utils/store-scope';
import { PettyCashStore, PettyFilters } from '../data/petty-cash.store';

export const VOID_HINT =
  'Huỷ phiếu cần quyền "Duyệt phiếu chi vượt hạn mức, huỷ phiếu thu chi" tại cửa hàng, khi ca của phiếu còn mở';

/**
 * Phiếu thu, phiếu chi quỹ tiền mặt (chỉ ở web): tổng chi / tổng thu theo bộ lọc, danh sách, chi
 * tiết kèm lịch sử, in phiếu, huỷ phiếu, xuất Excel. Lập phiếu bằng hộp thoại của thanh ca.
 */
@Component({
  selector: 'ob-petty-cash-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    DetailHeader,
    DocFilters,
    EventList,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    NoteDialog,
    PageHeader,
    StatCard,
  ],
  providers: [PettyCashStore],
  templateUrl: './petty-cash-page.html',
  styleUrl: './cash-ui.css',
})
export class PettyCashPage {
  protected readonly store = inject(PettyCashStore);
  private readonly scope = inject(StoreScope);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly date = formatDate;
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly kindLabel = kindLabel;
  protected readonly kindTone = kindTone;
  protected readonly statusLabel = statusLabel;
  protected readonly statusTone = statusTone;
  protected readonly signedAmount = signedAmount;
  protected readonly pettyEvents = pettyEvents;
  protected readonly VOID_HINT = VOID_HINT;
  protected readonly statuses = [...PETTY_STATUSES];
  protected readonly kindOptions = [
    { label: 'Loại: Tất cả', value: null },
    ...PETTY_KINDS.map((k) => ({ label: k.label, value: k.value })),
  ];
  protected readonly categoryOptions = computed(() => {
    const kind = this.list.filters().kind;
    return [
      { label: 'Khoản mục: Tất cả', value: null },
      ...(this.store.policy()?.categories ?? [])
        .filter((c) => !kind || c.kind === kind)
        .map((c) => ({ label: c.label ?? '', value: c.category ?? null })),
    ];
  });
  protected readonly loadingKpi = computed(() => this.list.loading() && !this.store.summary());
  protected readonly net = computed(() => {
    const s = this.store.summary();
    return s ? s.inTotal - s.outTotal : 0;
  });
  protected readonly question = signal<NoteQuestion | null>(null);
  private voiding: string | null = null;

  constructor() {
    void this.store.loadPolicy();
    void this.list.searchNow();
    // Hộp thoại lập phiếu (ở thanh ca) vừa lập được phiếu: tải lại danh sách, mở chi tiết.
    let seen = this.store.cash.pettyVersion();
    effect(() => {
      const version = this.store.cash.pettyVersion();
      const slip = this.store.cash.pettyCreated();
      if (version !== seen) {
        seen = version;
        if (slip) {
          untracked(() => void this.detail.created(slip));
        }
      }
    });
  }

  protected setFilters(patch: Partial<PettyFilters>): void {
    if (patch.kind !== undefined) {
      const kind = patch.kind;
      const category = this.list.filters().category;
      const fits = (this.store.policy()?.categories ?? []).some(
        (c) => c.category === category && (!kind || c.kind === kind),
      );
      if (category && !fits) {
        patch = { ...patch, category: null };
      }
    }
    void this.list.setFilters(patch);
  }

  protected create(): void {
    void this.store.cash.showPetty(
      (this.list.filters().kind as PettyCashDto['kind']) ?? 'CASH_OUT',
    );
  }

  protected canVoid(p: PettyCashDto): boolean {
    return canVoid(p) && this.scope.canAt('PETTY_CASH_APPROVE', p.storeId);
  }

  protected askVoid(p: PettyCashDto): void {
    this.voiding = p.pettyCashId!;
    this.question.set({
      header: `Huỷ ${kindLabel(p.kind).toLowerCase()} ${p.pettyCashId}`,
      summary:
        `${p.categoryLabel} · ${signedAmount(p)}\n${p.reason}\n` +
        (p.kind === 'CASH_OUT'
          ? 'Tiền phải được trả lại vào két.'
          : 'Tiền phải được lấy ra khỏi két.'),
      label: 'Lí do huỷ',
      placeholder: 'Ví dụ: lập nhầm số tiền',
      acceptLabel: 'Huỷ phiếu',
      required: 'Vui lòng nhập lí do huỷ phiếu',
      maxLength: VOID_REASON_MAX,
      danger: true,
    });
  }

  protected closeNote(): void {
    this.question.set(null);
    this.voiding = null;
  }

  protected async noteGiven(reason: string): Promise<void> {
    const id = this.voiding;
    if (id && (await this.store.voidSlip(id, reason))) {
      this.closeNote();
    }
  }
}
