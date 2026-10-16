import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, model, signal } from '@angular/core';
import { Router } from '@angular/router';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';

import { AccessService } from '../access/access.service';
import { fold } from '../../shared/utils/text';
import { AREAS, FEATURES, featureUrl, fullTitle } from './features';

interface PaletteItem {
  readonly key: string;
  readonly icon: string;
  readonly title: string;
  readonly area: string;
  readonly url: string;
}

/** Mục không phải màn hình nghiệp vụ (không cần quyền), như lệnh của bảng tìm nhanh máy quầy. */
const COMMANDS: readonly PaletteItem[] = [
  {
    key: 'APPEARANCE',
    icon: 'pi-palette',
    title: 'Giao diện: màu, sáng/tối',
    area: 'Cài đặt',
    url: '/appearance',
  },
];

/** Tìm nhanh màn hình (Ctrl+K), chỉ các màn hình được phép mở, và trang Giao diện. */
@Component({
  selector: 'ob-command-palette',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DialogModule, InputTextModule],
  template: `
    <p-dialog
      header="Tìm nhanh"
      [(visible)]="visible"
      [modal]="true"
      [dismissableMask]="true"
      [draggable]="false"
      position="top"
      styleClass="ob-palette mt-[12vh]"
      [style]="{ width: 'min(38rem, 95vw)' }"
      (onShow)="reset(search)"
    >
      <div class="ob-palette-search">
        <i class="pi pi-search" aria-hidden="true"></i>
        <input
          #search
          pInputText
          class="ob-palette-input"
          placeholder="Gõ tên màn hình, ví dụ: ton kho"
          aria-label="Tìm màn hình"
          aria-controls="ob-palette-list"
          [attr.aria-activedescendant]="results().length ? 'ob-palette-' + active() : null"
          [value]="query()"
          (input)="query.set(search.value); active.set(0)"
          (keydown)="onKey($event)"
        />
      </div>
      <ul id="ob-palette-list" role="listbox" aria-label="Màn hình" class="ob-palette-list">
        @for (item of results(); track item.key; let i = $index) {
          <li
            role="option"
            tabindex="-1"
            [id]="'ob-palette-' + i"
            [attr.aria-selected]="i === active()"
            class="ob-palette-item"
            [class.ob-palette-active]="i === active()"
            (click)="open(item)"
            (keydown.enter)="open(item)"
            (mouseenter)="active.set(i)"
          >
            <span class="ob-palette-icon" aria-hidden="true"
              ><i class="pi {{ item.icon }}"></i
            ></span>
            <span class="ob-palette-title">{{ item.title }}</span>
            <span class="ob-palette-area">{{ item.area }}</span>
          </li>
        } @empty {
          <li class="ob-palette-empty">Không có màn hình phù hợp</li>
        }
      </ul>
      <div class="ob-palette-foot" aria-hidden="true">
        <span><kbd class="ob-kbd">↑</kbd> <kbd class="ob-kbd">↓</kbd> chọn</span>
        <span><kbd class="ob-kbd">Enter</kbd> mở</span>
        <span><kbd class="ob-kbd">Esc</kbd> đóng</span>
      </div>
    </p-dialog>
  `,
})
export class CommandPalette {
  private readonly access = inject(AccessService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);

  readonly visible = model(false);
  protected readonly query = signal('');
  protected readonly active = signal(0);

  private readonly items = computed<PaletteItem[]>(() => [
    ...FEATURES.filter((f) => this.access.canAny(f.anyOf)).map((f) => ({
      key: f.key,
      icon: f.icon,
      title: fullTitle(f),
      area: AREAS.find((a) => a.key === f.area)?.title ?? '',
      url: featureUrl(f),
    })),
    ...COMMANDS,
  ]);

  protected readonly results = computed(() => {
    const words = fold(this.query()).split(/\s+/).filter(Boolean);
    return this.items().filter((item) => {
      const text = fold(`${item.title} ${item.area}`);
      return words.every((word) => text.includes(word));
    });
  });

  protected reset(input: HTMLInputElement): void {
    this.query.set('');
    this.active.set(0);
    input.focus();
  }

  protected onKey(event: KeyboardEvent): void {
    const count = this.results().length;
    if (event.key === 'ArrowDown' && count > 0) {
      event.preventDefault();
      this.active.update((i) => (i + 1) % count);
      this.reveal();
    } else if (event.key === 'ArrowUp' && count > 0) {
      event.preventDefault();
      this.active.update((i) => (i - 1 + count) % count);
      this.reveal();
    } else if (event.key === 'Enter') {
      const item = this.results()[this.active()];
      if (item) {
        event.preventDefault();
        this.open(item);
      }
    }
  }

  /** Cuộn mục đang chọn vào tầm nhìn khi đi bằng mũi tên. */
  private reveal(): void {
    const id = `ob-palette-${this.active()}`;
    setTimeout(() => this.document.getElementById(id)?.scrollIntoView({ block: 'nearest' }));
  }

  protected open(item: PaletteItem): void {
    this.visible.set(false);
    void this.router.navigateByUrl(item.url);
  }
}
