import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
  output,
  viewChild,
} from '@angular/core';
import { MenuItem } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { Menu, MenuModule } from 'primeng/menu';

import type { DraftSummaryDto } from '../../../core/api/model';
import { parseLocal } from '../../../shared/pipes/format';

/** Tối đa số tab đơn tạm; đơn sau vào menu "Đơn tạm khác". */
export const MAX_TABS = 5;

const pad = (n: number) => String(n).padStart(2, '0');

export function draftTitle(draft: DraftSummaryDto): string {
  return draft.customerName?.trim() ? draft.customerName : (draft.orderId ?? '');
}

export function draftMeta(draft: DraftSummaryDto): string {
  const at = parseLocal(draft.createdAt);
  const time = at
    ? `${pad(at.getHours())}:${pad(at.getMinutes())} ${pad(at.getDate())}/${pad(at.getMonth() + 1)}`
    : draft.orderId;
  return `${draft.itemCount} sản phẩm · ${time}`;
}

/** Tab hiện ra và đơn dồn vào menu: đơn đang mở luôn có tab. */
export function splitDrafts(
  drafts: readonly DraftSummaryDto[],
  activeId: string | null,
): { tabs: DraftSummaryDto[]; overflow: DraftSummaryDto[] } {
  const tabs: DraftSummaryDto[] = [];
  const overflow: DraftSummaryDto[] = [];
  for (const draft of drafts) {
    if (tabs.length < MAX_TABS || draft.orderId === activeId) {
      tabs.push(draft);
    } else {
      overflow.push(draft);
    }
  }
  return { tabs, overflow };
}

/**
 * Đơn tạm của cửa hàng dạng tab ở đầu màn hình Bán hàng (DraftTabs của máy quầy): "Đơn mới" và mỗi
 * đơn tạm một tab (tối đa 5, còn lại vào "Đơn tạm khác"), F3 mở danh sách đơn tạm.
 */
@Component({
  selector: 'ob-draft-tabs',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './draft-tabs.css',
  imports: [ButtonModule, MenuModule],
  template: `
    <div class="ob-draft-tabs" role="tablist" aria-label="Đơn đang lập và đơn tạm">
      <button
        type="button"
        role="tab"
        class="ob-draft-tab"
        [class.ob-draft-active]="activeId() === null"
        [attr.aria-selected]="activeId() === null"
        data-testid="draft-tab-new"
        (click)="open.emit(null)"
      >
        <i class="pi pi-shopping-cart" aria-hidden="true"></i>
        <span class="flex flex-col items-start">
          <span class="ob-draft-title">Đơn mới</span>
          <span class="ob-muted text-xs">
            {{ activeId() === null && items() > 0 ? items() + ' sản phẩm' : 'Đang lập' }}
          </span>
        </span>
      </button>
      @for (draft of split().tabs; track draft.orderId) {
        <div
          role="tab"
          tabindex="0"
          class="ob-draft-tab"
          [class.ob-draft-active]="draft.orderId === activeId()"
          [attr.aria-selected]="draft.orderId === activeId()"
          [attr.data-testid]="'draft-tab-' + draft.orderId"
          [title]="tooltip(draft)"
          (click)="open.emit(draft.orderId ?? null)"
          (keydown.enter)="open.emit(draft.orderId ?? null)"
        >
          <i class="pi pi-file" aria-hidden="true"></i>
          <span class="flex min-w-0 flex-col items-start">
            <span class="ob-draft-title truncate">{{ title(draft) }}</span>
            <span class="ob-muted text-xs">{{ meta(draft) }}</span>
          </span>
          <button
            type="button"
            class="ob-chip-close"
            [attr.aria-label]="'Xoá đơn tạm ' + draft.orderId"
            (click)="$event.stopPropagation(); remove.emit(draft.orderId ?? '')"
          >
            <i class="pi pi-times" aria-hidden="true"></i>
          </button>
        </div>
      }
      <p-button
        icon="pi pi-ellipsis-h"
        [label]="
          split().overflow.length > 0 ? 'Đơn tạm khác (' + split().overflow.length + ')' : ''
        "
        [text]="true"
        severity="secondary"
        size="small"
        ariaLabel="Danh sách đơn tạm (F3)"
        data-testid="draft-more"
        (onClick)="more.toggle($event)"
      />
    </div>
    <p-menu #more [model]="moreItems()" [popup]="true" appendTo="body" />
    <p-menu #all [model]="allItems()" [popup]="true" appendTo="body" />
  `,
})
export class DraftTabs {
  readonly drafts = input<DraftSummaryDto[]>([]);
  readonly activeId = input<string | null>(null);
  readonly items = input(0);
  readonly open = output<string | null>();
  readonly remove = output<string>();
  readonly removeMine = output<void>();
  readonly reload = output<void>();
  private readonly allMenu = viewChild<Menu>('all');

  protected readonly split = computed(() => splitDrafts(this.drafts(), this.activeId()));
  protected readonly title = draftTitle;
  protected readonly meta = draftMeta;

  private common(): MenuItem[] {
    return [
      {
        label: 'Tải lại danh sách đơn tạm',
        icon: 'pi pi-refresh',
        command: () => this.reload.emit(),
      },
      {
        label: 'Xoá toàn bộ đơn tạm của tôi',
        icon: 'pi pi-trash',
        command: () => this.removeMine.emit(),
      },
    ];
  }

  protected readonly moreItems = computed<MenuItem[]>(() => {
    const overflow = this.split().overflow.map<MenuItem>((draft) => ({
      label: `${draftTitle(draft)} · ${draftMeta(draft)}`,
      command: () => this.open.emit(draft.orderId ?? null),
    }));
    return overflow.length > 0
      ? [...overflow, { separator: true }, ...this.common()]
      : this.common();
  });

  protected readonly allItems = computed<MenuItem[]>(() => [
    { label: 'Đơn mới', icon: 'pi pi-shopping-cart', command: () => this.open.emit(null) },
    ...this.drafts().map<MenuItem>((draft) => ({
      label: `${draft.orderId} · ${draftTitle(draft)} · ${draftMeta(draft)}`,
      command: () => this.open.emit(draft.orderId ?? null),
    })),
    { separator: true },
    ...this.common(),
  ]);

  protected tooltip(draft: DraftSummaryDto): string {
    let text = `${draft.orderId} · ${draftTitle(draft)}`;
    if (draft.employeeName) {
      text += `\nNgười lưu: ${draft.employeeName}`;
    }
    return text;
  }

  /** F3: danh sách mọi đơn tạm, mở cạnh dải tab. */
  showMenu(anchor: HTMLElement): void {
    this.allMenu()?.show({ currentTarget: anchor, target: anchor } as unknown as Event);
  }
}
