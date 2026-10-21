import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { DialogModule } from 'primeng/dialog';
import { InputGroupModule } from 'primeng/inputgroup';
import { InputGroupAddonModule } from 'primeng/inputgroupaddon';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TooltipModule } from 'primeng/tooltip';

import { parseMoney } from '../../../core/cash/cash-dialogs';
import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import type { RegisterDto } from '../../../core/api/model';
import { formatDate, formatNumber } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { Field } from '../../../shared/ui/field';
import { PageHeader } from '../../../shared/ui/page-header';
import { Section } from '../../../shared/ui/section';
import { StatCard } from '../../../shared/ui/stat-card';
import { EmptyState, LoadingState } from '../../../shared/ui/states';
import { initials } from '../../../shared/utils/text';
import type { Tone } from '../../../shared/utils/tone';
import { RegistersStore } from '../data/registers.store';

/** Quầy thu ngân và cài đặt quỹ (RegistersView của máy quầy). */
@Component({
  selector: 'ob-registers-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    CheckboxModule,
    DialogModule,
    InputGroupModule,
    InputGroupAddonModule,
    InputTextModule,
    SelectModule,
    TooltipModule,
    Badge,
    EmptyState,
    Field,
    LoadingState,
    PageHeader,
    Section,
    StatCard,
  ],
  providers: [RegistersStore],
  templateUrl: './registers-page.html',
  styleUrls: ['./cash-ui.css', './registers-page.css'],
})
export class RegistersPage {
  protected readonly store = inject(RegistersStore);
  protected readonly date = formatDate;
  protected readonly count = formatNumber;
  protected readonly initials = initials;
  protected readonly openCount = computed(
    () => this.store.registers().filter((r) => !!r.openSessionId).length,
  );
  protected readonly readyCount = computed(
    () => this.store.registers().filter((r) => r.active && !r.openSessionId).length,
  );
  protected readonly offCount = computed(
    () => this.store.registers().filter((r) => !r.active && !r.openSessionId).length,
  );
  protected readonly selected = signal<RegisterDto | null>(null);
  protected readonly openingFloat = signal('');
  protected readonly tolerance = signal('');
  protected readonly name = signal('');
  protected readonly active = signal(true);
  protected readonly nameError = signal<string | null>(null);

  constructor() {
    void this.store.init();
    inject(HotkeyService).bind('list.refresh', () => void this.store.load(), inject(DestroyRef));
    effect(() => {
      const s = this.store.settings();
      this.openingFloat.set(s ? String(s.openingFloat) : '');
      this.tolerance.set(s ? String(s.varianceTolerance) : '');
    });
    effect(() => {
      const editing = this.store.editing();
      if (editing) {
        this.name.set(editing === 'new' ? '' : (editing.name ?? ''));
        this.active.set(editing === 'new' ? true : editing.active);
        this.nameError.set(null);
      }
    });
  }

  protected setStore(storeId: string | null): void {
    this.selected.set(null);
    void this.store.setStore(storeId);
  }

  /** Bấm thẻ quầy: chọn (bấm lại thì bỏ chọn), như chọn dòng của bảng cũ. */
  protected toggle(r: RegisterDto): void {
    this.selected.set(this.selected()?.registerId === r.registerId ? null : r);
  }

  protected stateLabel(r: RegisterDto): string {
    if (r.openSessionId) return 'Đang mở ca';
    return r.active ? 'Sẵn sàng' : 'Ngừng dùng';
  }

  protected stateTone(r: RegisterDto): Tone {
    if (r.openSessionId) return 'info';
    return r.active ? 'success' : 'secondary';
  }

  protected editHeader(): string {
    const editing = this.store.editing();
    return editing === 'new' || !editing ? 'Thêm quầy thu ngân' : `Sửa ${editing.name}`;
  }

  protected editingRegister(): RegisterDto | null {
    const editing = this.store.editing();
    return editing === 'new' ? null : editing;
  }

  protected async saveRegister(): Promise<void> {
    if (this.name().trim() === '') {
      this.nameError.set('Vui lòng nhập tên quầy');
      return;
    }
    if (await this.store.saveRegister(this.name(), this.active())) {
      this.selected.set(null);
    }
  }

  protected saveSettings(): void {
    void this.store.saveSettings(parseMoney(this.openingFloat()), parseMoney(this.tolerance()));
  }
}
