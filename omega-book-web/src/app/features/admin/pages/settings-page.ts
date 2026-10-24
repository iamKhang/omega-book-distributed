import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { InputGroupModule } from 'primeng/inputgroup';
import { InputGroupAddonModule } from 'primeng/inputgroupaddon';
import { InputTextModule } from 'primeng/inputtext';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';

import { Notifier } from '../../../core/errors/notifier';
import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import type { SystemSettingDto } from '../../../core/api/model';
import { formatDate, formatNumber } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { PageHeader } from '../../../shared/ui/page-header';
import { SaveBar } from '../../../shared/ui/save-bar';
import { EmptyState, ErrorState, LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { SettingsStore } from '../data/settings.store';
import {
  diffText,
  groupSettings,
  historyValue,
  inputId,
  parseSetting,
  settingHint,
} from '../data/settings-rules';

/**
 * Quản trị hệ thống › Cài đặt hệ thống (SystemSettingsView của máy quầy): các tham số theo nhóm,
 * kiểm giới hạn, hỏi lại danh sách "cũ → mới" trước khi lưu; thẻ "Lịch sử thay đổi".
 */
@Component({
  selector: 'ob-settings-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    SaveBar,
    ButtonModule,
    ConfirmDialogModule,
    InputGroupModule,
    InputGroupAddonModule,
    InputTextModule,
    TableModule,
    TabsModule,
    EmptyState,
    ErrorState,
    LoadingState,
    Badge,
    PageHeader,
  ],
  providers: [SettingsStore, ConfirmationService],
  templateUrl: './settings-page.html',
  styleUrl: './settings-page.css',
})
export class SettingsPage {
  protected readonly store = inject(SettingsStore);
  private readonly confirmation = inject(ConfirmationService);
  private readonly notifier = inject(Notifier);
  protected readonly tab = signal<'settings' | 'history'>('settings');
  protected readonly date = formatDate;
  protected readonly number = formatNumber;
  protected readonly inputId = inputId;
  protected readonly hint = settingHint;
  protected readonly historyValue = historyValue;
  protected readonly groups = computed(() => groupSettings(this.store.settings()));
  protected readonly dirtyCount = computed(() => Object.keys(this.store.changed()).length);

  protected isChanged(s: SystemSettingDto): boolean {
    return !!s.key && s.key in this.store.changed();
  }

  /** Biểu tượng của nhóm cài đặt (theo tên nhóm máy chủ gửi). */
  protected groupIcon(group: string): string {
    const name = group.toLowerCase();
    if (name.includes('voucher')) return 'pi-ticket';
    if (name.includes('đổi trả')) return 'pi-replay';
    if (name.includes('bán hàng')) return 'pi-shopping-cart';
    if (name.includes('ảnh')) return 'pi-image';
    if (name.includes('quỹ') || name.includes('tiền')) return 'pi-wallet';
    if (name.includes('kho')) return 'pi-box';
    return 'pi-sliders-h';
  }

  constructor() {
    void this.store.load();
    inject(HotkeyService).bind(
      'list.refresh',
      () => (this.tab() === 'history' ? void this.store.loadHistory(0) : void this.store.load()),
      inject(DestroyRef),
    );
  }

  protected setTab(value: unknown): void {
    const tab = value === 'history' ? 'history' : 'settings';
    this.tab.set(tab);
    if (tab === 'history') {
      void this.store.loadHistory(0);
    }
  }

  /** "Dùng mặc định" chỉ hiện khi ô khác giá trị mặc định. */
  protected showDefault(s: SystemSettingDto): boolean {
    const value = parseSetting(this.store.inputs()[s.key!]);
    return value === null || value !== s.defaultValue;
  }

  protected modified(s: SystemSettingDto): string {
    return s.updatedAt
      ? `Đổi lần cuối ${formatDate(s.updatedAt, 'datetime')} bởi ${s.updatedByName ?? ''}`
      : 'Chưa đổi lần nào';
  }

  protected slug(group: string): string {
    return group
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/đ/gi, 'd')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-|-$/g, '');
  }

  protected historyInfo(): string {
    const h = this.store.history();
    return !h || h.totalElements === 0
      ? ''
      : `Trang ${h.page + 1}/${Math.max(1, h.totalPages)} · ${formatNumber(h.totalElements)} thay đổi`;
  }

  protected async save(): Promise<void> {
    if (this.store.saving()) {
      return;
    }
    const changed = this.store.validate();
    if (!changed) {
      return;
    }
    const count = Object.keys(changed).length;
    if (count === 0) {
      this.notifier.info('Không có thay đổi nào để lưu');
      return;
    }
    const ok = await ask(this.confirmation, {
      header: `Lưu ${count} thay đổi?`,
      message: `${diffText(this.store.settings(), changed)}\n\nÁp dụng ngay cho mọi cửa hàng, không cần khởi động lại server.`,
      acceptLabel: 'Lưu cài đặt',
    });
    if (ok) {
      await this.store.save(changed);
    }
  }
}
