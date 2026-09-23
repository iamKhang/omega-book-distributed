import { signal } from '@angular/core';

import { Notifier } from '../../core/errors/notifier';
import { describe, toProblem } from '../../core/errors/problem';

/** Phần của danh sách mà chi tiết cần: tải lại trang đang xem, về trang đầu. */
export interface ReloadableList {
  reload(): Promise<void>;
  searchNow(): Promise<void>;
}

/**
 * Ngăn kéo chi tiết của một màn hình chứng từ (DocumentView của máy quầy): mở theo mã thì tải lại
 * chứng từ đầy đủ (kết quả cũ về muộn bị bỏ); thao tác (`act`) thành công thì báo, hiện chứng từ
 * máy chủ trả về và tải lại danh sách; lỗi thì báo kèm tiền tố ("Không đặt hàng được: ...") rồi
 * đọc lại chứng từ để hiện trạng thái mới nhất.
 */
export class DocumentDetail<T> {
  /** Mã chứng từ đang xem (tô dòng, tiêu đề ngăn kéo). */
  readonly selectedId = signal<string | null>(null);
  /** Chứng từ đã tải đầy đủ, `null` khi đang tải. */
  readonly selected = signal<T | null>(null);
  readonly loadError = signal<string | null>(null);
  readonly open = signal(false);
  /** Đang chạy một thao tác (nút khoá lại). */
  readonly acting = signal(false);

  private request = 0;

  constructor(
    private readonly fetch: (id: string) => Promise<T>,
    private readonly idOf: (doc: T) => string | null | undefined,
    private readonly list: ReloadableList,
    private readonly notifier: Notifier,
  ) {}

  /** Mở chi tiết rồi tải chứng từ đầy đủ. */
  async show(id: string): Promise<void> {
    const request = ++this.request;
    this.selectedId.set(id);
    this.selected.set(null);
    this.loadError.set(null);
    this.open.set(true);
    try {
      const doc = await this.fetch(id);
      if (request === this.request) {
        this.selected.set(doc);
      }
    } catch (error) {
      if (request === this.request) {
        this.loadError.set(describe(toProblem(error)));
      }
    }
  }

  close(): void {
    this.open.set(false);
  }

  /** Hiện bản mới của chứng từ đang xem (bỏ qua nếu người dùng đã mở chứng từ khác). */
  display(doc: T): void {
    if (this.selectedId() === this.idOf(doc)) {
      this.selected.set(doc);
      this.loadError.set(null);
    }
  }

  /** Đọc lại chứng từ (không báo lỗi); `null` nếu không đọc được. */
  async refresh(id: string): Promise<T | null> {
    try {
      const doc = await this.fetch(id);
      this.display(doc);
      return doc;
    } catch {
      return null;
    }
  }

  /** Thao tác trên chứng từ (đặt, đóng, huỷ, cân bằng...): như `ListDetailView.act` của máy quầy. */
  async act(
    id: string,
    work: () => Promise<T>,
    success: string,
    errorPrefix: string,
  ): Promise<T | null> {
    if (this.acting()) {
      return null;
    }
    this.acting.set(true);
    try {
      const doc = await work();
      this.notifier.success(success);
      this.display(doc);
      void this.list.reload();
      return doc;
    } catch (error) {
      const problem = toProblem(error);
      this.notifier.error(errorPrefix, problem.message);
      if (problem.status !== 401) {
        void this.refresh(id);
        void this.list.reload();
      }
      return null;
    } finally {
      this.acting.set(false);
    }
  }

  /** Vừa lập chứng từ mới: về trang đầu, mở chi tiết của nó (Lists.reloadFirstPage). */
  async created(doc: T): Promise<void> {
    await this.list.searchNow();
    const id = this.idOf(doc);
    if (id) {
      this.selectedId.set(id);
      this.selected.set(doc);
      this.loadError.set(null);
      this.open.set(true);
      this.request++;
    }
  }
}
