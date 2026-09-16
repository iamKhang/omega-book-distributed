import { Signal, WritableSignal, computed, signal } from '@angular/core';

import { describe, toProblem } from '../../core/errors/problem';
import { Page } from './local-page';

/** Số dòng một trang, như ListDetailView.PAGE_SIZE của máy quầy. */
export const PAGE_SIZE = 50;
/** Chờ gõ xong rồi mới tìm (Enter thì tìm ngay). */
export const SEARCH_DELAY = 400;

/** Truy vấn đã chụp lúc tìm: chữ ô tìm (đã bỏ khoảng trắng hai đầu, `null` nếu trống) và bộ lọc. */
export interface ListQuery<F> {
  readonly text: string | null;
  readonly filters: F;
}

export type ListLoader<T, F> = (
  query: ListQuery<F>,
  page: number,
  size: number,
) => Promise<Page<T>>;

/**
 * Danh sách có ô tìm, bộ lọc và phân trang của các màn hình danh mục (phần danh sách của
 * `ListDetailView` máy quầy): gõ chữ thì chờ {@link SEARCH_DELAY} rồi tìm, Enter tìm ngay, đổi bộ
 * lọc tìm lại từ trang đầu; trang trước/sau dùng truy vấn đã chụp; kết quả về muộn của lần tìm cũ
 * bị bỏ. Lỗi giữ lại để màn hình hiện "Không tải được danh sách" và nút thử lại.
 */
export class PagedList<T, F extends object> {
  readonly text = signal('');
  readonly filters: WritableSignal<F>;
  readonly result = signal<Page<T> | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  /** Truy vấn của trang đang hiện. */
  readonly query: WritableSignal<ListQuery<F>>;
  /** Đang có chữ tìm hoặc bộ lọc khác mặc định (hiện "Xoá bộ lọc", trạng thái "Không có kết quả"). */
  readonly filtered: Signal<boolean>;
  readonly items = computed(() => this.result()?.content ?? []);
  readonly hasPrevious = computed(() => (this.result()?.page ?? 0) > 0);
  readonly hasNext = computed(() => {
    const r = this.result();
    return !!r && r.page + 1 < r.totalPages;
  });

  private request = 0;
  private timer: ReturnType<typeof setTimeout> | null = null;

  private readonly loader: ListLoader<T, F>;
  private readonly defaults: F;
  private readonly size: number;
  private readonly delay: number;

  constructor(loader: ListLoader<T, F>, defaults: F, size = PAGE_SIZE, delay = SEARCH_DELAY) {
    this.loader = loader;
    this.defaults = defaults;
    this.size = size;
    this.delay = delay;
    this.filters = signal<F>(defaults);
    this.query = signal<ListQuery<F>>({ text: null, filters: defaults });
    this.filtered = computed(() => {
      const q = this.query();
      return q.text !== null || !sameFilters(q.filters, this.defaults);
    });
  }

  /** Chữ trong ô tìm đổi: tìm sau khi ngừng gõ. */
  setText(value: string): void {
    this.text.set(value);
    this.cancelTimer();
    this.timer = setTimeout(() => {
      this.timer = null;
      void this.searchNow();
    }, this.delay);
  }

  /** Tìm ngay theo ô tìm và bộ lọc hiện tại, từ trang đầu (Enter, đổi bộ lọc). */
  searchNow(): Promise<void> {
    this.cancelTimer();
    return this.load({ text: clean(this.text()), filters: this.filters() }, 0);
  }

  /** Đặt chữ tìm và tìm ngay (ví dụ mã của bản ghi vừa thêm, như Lists.searchNow). */
  searchFor(value: string): Promise<void> {
    this.text.set(value);
    return this.searchNow();
  }

  setFilters(patch: Partial<F>): Promise<void> {
    this.filters.update((current) => ({ ...current, ...patch }));
    return this.searchNow();
  }

  /** Xoá chữ tìm và bộ lọc. */
  reset(): Promise<void> {
    this.text.set('');
    this.filters.set(this.defaults);
    return this.searchNow();
  }

  /** Tải lại trang đang xem (nút tải lại, sau khi sửa). */
  reload(): Promise<void> {
    return this.load(this.query(), this.result()?.page ?? 0);
  }

  previous(): Promise<void> {
    return this.load(this.query(), (this.result()?.page ?? 0) - 1);
  }

  next(): Promise<void> {
    return this.load(this.query(), (this.result()?.page ?? 0) + 1);
  }

  /** Dừng hẹn giờ (màn hình đóng). */
  dispose(): void {
    this.cancelTimer();
    this.request++;
  }

  private async load(query: ListQuery<F>, page: number): Promise<void> {
    const request = ++this.request;
    this.loading.set(true);
    try {
      const result = await this.loader(query, Math.max(0, page), this.size);
      if (request !== this.request) {
        return;
      }
      this.query.set(query);
      this.result.set(result);
      this.error.set(null);
    } catch (error) {
      if (request === this.request) {
        this.error.set(describe(toProblem(error)));
      }
    } finally {
      if (request === this.request) {
        this.loading.set(false);
      }
    }
  }

  private cancelTimer(): void {
    if (this.timer !== null) {
      clearTimeout(this.timer);
      this.timer = null;
    }
  }
}

function clean(value: string): string | null {
  const text = value.trim();
  return text === '' ? null : text;
}

function sameFilters(a: object, b: object): boolean {
  const keys = new Set([...Object.keys(a), ...Object.keys(b)]);
  for (const key of keys) {
    if ((a as Record<string, unknown>)[key] !== (b as Record<string, unknown>)[key]) {
      return false;
    }
  }
  return true;
}
