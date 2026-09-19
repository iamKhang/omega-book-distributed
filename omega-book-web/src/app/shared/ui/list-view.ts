import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  Directive,
  ElementRef,
  computed,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { IconFieldModule } from 'primeng/iconfield';
import { InputIconModule } from 'primeng/inputicon';
import { InputTextModule } from 'primeng/inputtext';
import { TooltipModule } from 'primeng/tooltip';

import { HotkeyService } from '../../core/hotkeys/hotkey.service';
import { pageInfo } from '../utils/local-page';
import { PagedList } from '../utils/paged-list';
import { EmptyState, ErrorState, LoadingState } from './states';

/**
 * Khung danh sách của các màn hình danh mục (phần danh sách của ListDetailView máy quầy): ô tìm
 * (Ctrl+F), chỗ đặt bộ lọc, "Xoá bộ lọc", nút tải lại (Alt+Shift+R thay F5 của máy quầy), trạng
 * thái đang tải / lỗi / trống / không có kết quả, bảng (nội dung chiếu vào) và thanh phân trang.
 */
@Component({
  selector: 'ob-list-view',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    IconFieldModule,
    InputIconModule,
    InputTextModule,
    TooltipModule,
    EmptyState,
    ErrorState,
    LoadingState,
  ],
  template: `
    <div class="ob-card p-3">
      <div class="mb-3 flex flex-wrap items-center gap-2" role="search">
        @if (searchable()) {
          <p-iconfield class="min-w-64 grow md:max-w-md">
            <p-inputicon styleClass="pi pi-search" />
            <input
              #search
              pInputText
              type="search"
              class="w-full"
              id="list-search"
              [attr.aria-label]="searchHint()"
              [placeholder]="searchHint() + ' (Ctrl+F)'"
              autocomplete="off"
              [value]="list().text()"
              (input)="list().setText($any($event.target).value)"
              (keydown.enter)="list().searchNow()"
            />
          </p-iconfield>
        }
        <ng-content select="[filters]" />
        @if (list().filtered()) {
          <p-button
            label="Xoá bộ lọc"
            [link]="true"
            size="small"
            data-testid="list-clear-filters"
            (onClick)="list().reset()"
          />
        }
        <span class="grow"></span>
        <p-button
          icon="pi pi-refresh"
          severity="secondary"
          [text]="true"
          ariaLabel="Tải lại (Alt+Shift+R)"
          pTooltip="Tải lại (Alt+Shift+R)"
          [loading]="list().loading()"
          (onClick)="list().reload()"
        />
      </div>

      @if (list().loading() && !list().result()) {
        <ob-loading-state text="Đang tải danh sách..." />
      } @else if (list().error() && !list().result()) {
        <ob-error-state
          title="Không tải được danh sách"
          [message]="list().error()"
          (retry)="list().reload()"
        />
      } @else if (list().items().length === 0) {
        @if (list().filtered()) {
          <ob-empty-state
            title="Không có kết quả"
            detail="Thử đổi từ khoá hoặc bỏ bớt bộ lọc."
            icon="pi-search"
          >
            <p-button
              label="Xoá bộ lọc"
              icon="pi pi-times"
              severity="secondary"
              (onClick)="list().reset()"
            />
          </ob-empty-state>
        } @else {
          <ob-empty-state [title]="emptyTitle()" [detail]="emptyDetail()" [icon]="emptyIcon()">
            <ng-content select="[empty]" />
          </ob-empty-state>
        }
      } @else {
        @if (list().error(); as error) {
          <p class="ob-danger mb-2 text-sm" role="alert">Không thể tải danh sách: {{ error }}</p>
        }
        <ng-content />
      }

      <div class="mt-2 flex items-center gap-2">
        <span class="ob-muted grow text-sm" data-testid="list-page">{{ info() }}</span>
        <p-button
          icon="pi pi-chevron-left"
          severity="secondary"
          [text]="true"
          ariaLabel="Trang trước"
          [disabled]="!list().hasPrevious() || list().loading()"
          (onClick)="list().previous()"
        />
        <p-button
          icon="pi pi-chevron-right"
          severity="secondary"
          [text]="true"
          ariaLabel="Trang sau"
          [disabled]="!list().hasNext() || list().loading()"
          (onClick)="list().next()"
        />
      </div>
    </div>
  `,
})
export class ListView {
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  readonly list = input.required<PagedList<any, any>>();
  readonly searchHint = input('Tìm theo mã');
  /** Có ô tìm chữ (Hoàn tiền thì không, như textSearch() của máy quầy). */
  readonly searchable = input(true);
  readonly emptyTitle = input('Chưa có dữ liệu');
  readonly emptyDetail = input<string | null>(null);
  readonly emptyIcon = input('pi-inbox');

  private readonly search = viewChild<ElementRef<HTMLInputElement>>('search');
  protected readonly info = computed(() => {
    const result = this.list().result();
    return result ? pageInfo(result) : '';
  });

  constructor() {
    const hotkeys = inject(HotkeyService);
    const destroyRef = inject(DestroyRef);
    hotkeys.bind('search', () => this.focusSearch(), destroyRef);
    hotkeys.bind('list.refresh', () => void this.list().reload(), destroyRef);
    destroyRef.onDestroy(() => this.list().dispose());
  }

  focusSearch(): void {
    const element = this.search()?.nativeElement;
    element?.focus();
    element?.select();
  }
}

/**
 * Dòng bảng mở được bằng bàn phím như bảng của máy quầy: Tab tới dòng, ↑/↓ chuyển dòng, Enter (hoặc
 * bấm chuột) mở chi tiết.
 */
@Directive({
  selector: 'tr[obListRow]',
  host: {
    tabindex: '0',
    class: 'ob-list-row',
    '(click)': 'rowOpen.emit()',
    '(keydown.enter)': 'onEnter($event)',
    '(keydown.arrowdown)': 'move($event, 1)',
    '(keydown.arrowup)': 'move($event, -1)',
  },
})
export class ListRow {
  private readonly element = inject<ElementRef<HTMLTableRowElement>>(ElementRef);
  readonly rowOpen = output<void>();

  protected onEnter(event: Event): void {
    if (event.target === this.element.nativeElement) {
      event.preventDefault();
      this.rowOpen.emit();
    }
  }

  protected move(event: Event, step: number): void {
    const row = this.element.nativeElement;
    const target = (
      step > 0 ? row.nextElementSibling : row.previousElementSibling
    ) as HTMLElement | null;
    if (target?.classList.contains('ob-list-row')) {
      event.preventDefault();
      target.focus();
    }
  }
}
