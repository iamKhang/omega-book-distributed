import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { Popover, PopoverModule } from 'primeng/popover';

import {
  DATE_PRESETS,
  DatePreset,
  DateRange,
  ALL_DATES,
  dateInput,
  presetRange,
  rangeActive,
  rangeProblem,
  rangeText,
} from '../utils/date-range';

/**
 * Chip lọc khoảng ngày "Ngày mua: Tất cả ▾" (DateRangeFilter của máy quầy): chọn nhanh (hôm nay, 7
 * ngày qua, tháng này, tháng trước) hoặc hai ô ngày rồi "Áp dụng"; "Bỏ lọc" về Tất cả. Ngày gửi máy
 * chủ dạng `yyyy-MM-dd`, tính cả hai đầu.
 */
@Component({
  selector: 'ob-date-range-filter',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, InputTextModule, PopoverModule],
  template: `
    <button
      type="button"
      class="ob-chip"
      [class.ob-chip-active]="active()"
      [id]="'filter-' + slug()"
      aria-haspopup="dialog"
      [attr.aria-expanded]="open()"
      [attr.data-testid]="'date-filter-' + slug()"
      (click)="toggle($event)"
    >
      <i class="pi pi-calendar" aria-hidden="true"></i>
      <span>{{ name() }}: {{ text() }}</span>
      <i class="pi pi-chevron-down text-xs" aria-hidden="true"></i>
    </button>
    <p-popover #panel (onShow)="shown()" (onHide)="open.set(false)">
      <div
        #body
        class="flex w-80 flex-col gap-3"
        role="group"
        [attr.aria-label]="name()"
        (keydown.enter)="onEnter($event)"
      >
        <div class="flex flex-wrap gap-1">
          @for (item of presets; track item.preset) {
            <p-button
              [label]="item.label"
              size="small"
              severity="secondary"
              [text]="true"
              (onClick)="pick(item.preset)"
            />
          }
        </div>
        <div class="grid grid-cols-2 gap-2">
          <label class="flex flex-col gap-1 text-sm">
            <span class="ob-label">Từ ngày</span>
            <input
              #fromInput
              pInputText
              type="date"
              [attr.aria-label]="name() + ' từ ngày'"
              [value]="draftFrom() ?? ''"
              (input)="draftFrom.set(read($event))"
            />
          </label>
          <label class="flex flex-col gap-1 text-sm">
            <span class="ob-label">Đến ngày</span>
            <input
              pInputText
              type="date"
              [attr.aria-label]="name() + ' đến ngày'"
              [value]="draftTo() ?? ''"
              (input)="draftTo.set(read($event))"
            />
          </label>
        </div>
        @if (problem(); as message) {
          <p class="ob-field-error" role="alert">{{ message }}</p>
        }
        <div class="flex items-center gap-2">
          <p-button
            label="Bỏ lọc"
            size="small"
            severity="secondary"
            [text]="true"
            (onClick)="apply(all)"
          />
          <span class="grow"></span>
          <p-button label="Áp dụng" size="small" (onClick)="applyInputs()" />
        </div>
      </div>
    </p-popover>
  `,
  styles: `
    .ob-chip-active {
      border-color: var(--ob-accent);
      color: var(--ob-accent);
      background: color-mix(in srgb, var(--ob-accent) 8%, transparent);
    }
  `,
})
export class DateRangeFilter {
  /** Tên bộ lọc ("Ngày mua", "Ngày lập"). */
  readonly name = input.required<string>();
  readonly from = input<string | null>(null);
  readonly to = input<string | null>(null);
  readonly rangeChange = output<DateRange>();

  protected readonly presets = DATE_PRESETS;
  protected readonly all = ALL_DATES;
  protected readonly open = signal(false);
  protected readonly draftFrom = signal<string | null>(null);
  protected readonly draftTo = signal<string | null>(null);
  protected readonly problem = signal<string | null>(null);

  private readonly panel = viewChild.required<Popover>('panel');
  private readonly fromInput = viewChild<ElementRef<HTMLInputElement>>('fromInput');
  private readonly body = viewChild<ElementRef<HTMLElement>>('body');

  protected readonly range = computed<DateRange>(() => ({ from: this.from(), to: this.to() }));
  protected readonly active = computed(() => rangeActive(this.range()));
  protected readonly text = computed(() => rangeText(this.range()));
  protected readonly slug = computed(() =>
    this.name()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/đ/gi, 'd')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/(^-|-$)/g, ''),
  );

  protected toggle(event: Event): void {
    this.draftFrom.set(this.from());
    this.draftTo.set(this.to());
    this.problem.set(null);
    this.panel().toggle(event);
  }

  protected shown(): void {
    this.open.set(true);
    // Đang lọc: con trỏ vào ô "Từ ngày" để sửa ngay; chưa lọc: nút chọn nhanh đầu tiên
    setTimeout(() => {
      const target = this.active()
        ? this.fromInput()?.nativeElement
        : this.body()?.nativeElement.querySelector<HTMLElement>('button');
      target?.focus();
    });
  }

  protected read(event: Event): string | null {
    this.problem.set(null);
    return dateInput((event.target as HTMLInputElement).value);
  }

  protected pick(preset: DatePreset): void {
    this.apply(presetRange(preset));
  }

  protected applyInputs(): void {
    const range: DateRange = { from: this.draftFrom(), to: this.draftTo() };
    const problem = rangeProblem(range);
    if (problem) {
      this.problem.set(problem);
      return;
    }
    this.apply(range);
  }

  protected onEnter(event: Event): void {
    if ((event.target as HTMLElement).tagName === 'INPUT') {
      event.preventDefault();
      this.applyInputs();
    }
  }

  protected apply(range: DateRange): void {
    this.panel().hide();
    this.problem.set(null);
    if (range.from !== this.from() || range.to !== this.to()) {
      this.rangeChange.emit(range);
    }
  }
}
