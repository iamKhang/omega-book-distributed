import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DialogModule } from 'primeng/dialog';
import { DrawerModule } from 'primeng/drawer';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';

import { CanDirective } from '../../../core/access/can.directive';
import type { StoreAdminDto } from '../../../core/api/model';
import { formatDate, formatNumber } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { EventItem, EventList } from '../../../shared/ui/event-list';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { splitServerErrors } from '../../../shared/utils/field-errors';
import {
  AUDIT_ACTIONS,
  DEACTIVATE_NOTE,
  FieldErrors,
  REACTIVATE_TEXT,
  STORE_FIELDS,
  StoreFormValue,
  blockersText,
  effectsText,
  inactiveText,
  registersText,
  storeFormOf,
  storeRequest,
  storeStatusText,
  storeStatusTone,
  validateStore,
} from '../data/store-rules';
import { StoreDetail, StoresAdminStore } from '../data/stores-admin.store';

/**
 * Quản trị hệ thống › Cửa hàng (StoresView, StoreForm của máy quầy): danh sách kèm trạng thái, số
 * quầy, ca đang mở; thêm, sửa, ngừng hoạt động (xem trước việc còn dở), cho hoạt động lại; nhật ký.
 */
@Component({
  selector: 'ob-stores-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    ConfirmDialogModule,
    DialogModule,
    DrawerModule,
    InputTextModule,
    SelectModule,
    TableModule,
    TagModule,
    CanDirective,
    Badge,
    DetailHeader,
    EventList,
    ListRow,
    ListView,
    LoadingState,
    PageHeader,
  ],
  providers: [StoresAdminStore, ConfirmationService],
  templateUrl: './stores-page.html',
  styleUrl: './stores-page.css',
})
export class StoresPage {
  protected readonly store = inject(StoresAdminStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly date = formatDate;
  protected readonly number = formatNumber;
  protected readonly statusText = storeStatusText;
  protected readonly statusTone = storeStatusTone;
  protected readonly registersText = registersText;
  protected readonly inactiveText = inactiveText;
  protected readonly statuses = [
    { label: 'Tất cả', value: null },
    { label: 'Đang hoạt động', value: true },
    { label: 'Ngừng hoạt động', value: false },
  ];

  protected readonly formOpen = signal(false);
  protected readonly editing = signal<StoreAdminDto | null>(null);
  protected readonly value = signal<StoreFormValue>(storeFormOf(null));
  protected readonly errors = signal<FieldErrors>({});
  protected readonly formError = signal<string | null>(null);
  protected readonly saving = signal(false);
  /** Đang xem trước việc còn dở (nút Ngừng hoạt động quay). */
  protected readonly checking = signal(false);

  protected readonly events = computed<EventItem[]>(() =>
    (this.detail.selected()?.history ?? []).map((entry) => ({
      label: entry.action ? AUDIT_ACTIONS[entry.action].label : '',
      tone: entry.action ? AUDIT_ACTIONS[entry.action].tone : 'secondary',
      meta: `${formatDate(entry.at, 'datetime')} · ${entry.actorName ?? ''}`,
      detail: entry.detail ?? null,
    })),
  );

  constructor() {
    void this.list.searchNow();
  }

  protected setStatus(active: boolean | null): void {
    void this.list.setFilters({ active });
  }

  protected open(s: StoreAdminDto): void {
    void this.detail.show(s.storeId!);
  }

  protected initial(name: string | undefined): string {
    return (name ?? '?').trim().charAt(0).toUpperCase();
  }

  // ---------------------------------------------------------------- thêm, sửa

  protected openForm(s: StoreAdminDto | null): void {
    this.editing.set(s);
    this.value.set(storeFormOf(s));
    this.errors.set({});
    this.formError.set(null);
    this.formOpen.set(true);
  }

  protected patch(change: Partial<StoreFormValue>): void {
    this.value.update((current) => ({ ...current, ...change }));
    const keys = Object.keys(change).map((k) => (k === 'phone' ? 'phoneNumber' : k));
    this.errors.update((errors) => {
      const next = { ...errors };
      keys.forEach((k) => delete next[k]);
      return next;
    });
  }

  protected async submit(): Promise<void> {
    const editing = this.editing();
    const errors = validateStore(this.value(), !editing);
    this.errors.set(errors);
    if (Object.keys(errors).length > 0 || this.saving()) {
      return;
    }
    this.saving.set(true);
    this.formError.set(null);
    try {
      await this.store.save(editing, storeRequest(this.value(), !editing));
      this.formOpen.set(false);
    } catch (error) {
      const split = splitServerErrors(error, STORE_FIELDS);
      this.errors.set(split.fields);
      this.formError.set(split.general);
    } finally {
      this.saving.set(false);
    }
  }

  // ---------------------------------------------------------------- ngừng, cho hoạt động lại

  /** Xem trước việc còn dở và ảnh hưởng, rồi hỏi xác nhận (hoặc giải thích vì sao chưa ngừng được). */
  protected async deactivate(d: StoreDetail): Promise<void> {
    if (this.checking()) {
      return;
    }
    this.checking.set(true);
    const check = await this.store.checkDeactivation(d.store.storeId!);
    this.checking.set(false);
    if (!check) {
      return;
    }
    const name = check.preview.storeName ?? d.store.name;
    if (!check.allowed) {
      await ask(this.confirmation, {
        header: `Chưa ngừng hoạt động được ${name}`,
        message: blockersText(check.preview),
        acceptLabel: 'Đóng',
        notice: true,
      });
      return;
    }
    const ok = await ask(this.confirmation, {
      header: `Ngừng hoạt động ${name}?`,
      message: `${effectsText(check.preview)}\n\n${DEACTIVATE_NOTE}`,
      acceptLabel: 'Ngừng hoạt động',
      danger: true,
    });
    if (ok) {
      await this.store.setActive(d.store, false);
    }
  }

  protected async reactivate(d: StoreDetail): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: `Cho ${d.store.name} hoạt động lại?`,
      message: REACTIVATE_TEXT,
      acceptLabel: 'Cho hoạt động lại',
    });
    if (ok) {
      await this.store.setActive(d.store, true);
    }
  }
}
