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
      [style]="{ width: 'min(36rem, 95vw)' }"
      (onShow)="reset(search)"
    >
      <input
        #search
        pInputText
        class="mb-3 w-full"
        placeholder="Gõ tên màn hình, ví dụ: ton kho"
        aria-label="Tìm màn hình"
        [value]="query()"
        (input)="query.set(search.value); active.set(0)"
        (keydown)="onKey($event)"
      />
      <ul role="listbox" aria-label="Màn hình" class="max-h-96 overflow-auto">
        @for (item of results(); track item.key; let i = $index) {
          <li
            role="option"
            tabindex="-1"
            [attr.aria-selected]="i === active()"
            class="ob-palette-item"
            [class.ob-palette-active]="i === active()"
            (click)="open(item)"
            (keydown.enter)="open(item)"
            (mouseenter)="active.set(i)"
          >
            <i class="pi {{ item.icon }}" aria-hidden="true"></i>
            <span class="grow">{{ item.title }}</span>
            <span class="ob-muted text-xs">{{ item.area }}</span>
          </li>
        } @empty {
          <li class="ob-muted p-2">Không có màn hình phù hợp</li>
        }
      </ul>
    </p-dialog>
  `,
})
export class CommandPalette {
  private readonly access = inject(AccessService);
  private readonly router = inject(Router);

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
    } else if (event.key === 'ArrowUp' && count > 0) {
      event.preventDefault();
      this.active.update((i) => (i - 1 + count) % count);
    } else if (event.key === 'Enter') {
      const item = this.results()[this.active()];
      if (item) {
        event.preventDefault();
        this.open(item);
      }
    }
  }

  protected open(item: PaletteItem): void {
    this.visible.set(false);
    void this.router.navigateByUrl(item.url);
  }
}
