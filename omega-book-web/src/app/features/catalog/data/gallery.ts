import { WritableSignal, computed, signal } from '@angular/core';

/** Một ảnh trên thư viện: đã lưu (có mã ảnh) hoặc mới chọn (có file, chưa gửi). */
export interface GalleryItem {
  /** Khoá ổn định để vẽ danh sách. */
  readonly key: string;
  readonly imageId: string | null;
  readonly fileName: string | null;
  readonly file: Blob | null;
  /** URL hiển thị (blob:), `null` khi đang tải. */
  readonly url: string | null;
  readonly problem: string | null;
}

/** Ảnh cần lưu theo thứ tự mới: ảnh đã lưu có mã ảnh, ảnh mới có file. */
export interface ImageSlot {
  readonly imageId: string | null;
  readonly fileName: string | null;
  readonly file: Blob | null;
}

let sequence = 0;

function savedItem(imageId: string): GalleryItem {
  return { key: `saved-${imageId}`, imageId, fileName: null, file: null, url: null, problem: null };
}

/**
 * Thư viện ảnh của biểu mẫu sản phẩm (phần dữ liệu của ProductGallery máy quầy): ảnh đầu là ảnh
 * chính, thêm vào cuối, đổi thứ tự, đặt ảnh chính, xoá. Mọi thay đổi chỉ nằm ở trình duyệt cho tới
 * khi lưu (ProductSaver).
 */
export class GalleryModel {
  readonly items: WritableSignal<GalleryItem[]>;
  readonly selected: WritableSignal<number>;
  readonly notice = signal<string | null>(null);
  private savedIds: readonly string[];

  /** @param imageIds ảnh đã lưu (tạo được trong computed: không ghi signal nào) */
  constructor(imageIds: readonly string[] = []) {
    this.savedIds = [...imageIds];
    this.items = signal(imageIds.map(savedItem));
    this.selected = signal(imageIds.length > 0 ? 0 : -1);
  }

  readonly current = computed(() => this.items()[this.selected()] ?? null);
  readonly hasChanges = computed(() => {
    const items = this.items();
    return (
      items.length !== this.savedIds.length ||
      items.some((item, i) => item.imageId !== this.savedIds[i])
    );
  });

  /** "Ảnh 2/3 · ảnh mới (chưa lưu, lưu khi bấm nút lưu)" như chú thích của máy quầy. */
  readonly caption = computed(() => {
    const items = this.items();
    const index = this.selected();
    const current = items[index];
    const text = !current
      ? 'Chưa có ảnh'
      : `Ảnh ${index + 1}/${items.length}${index === 0 ? ' · ảnh chính' : ''}${current.imageId === null ? ' · ảnh mới' : ''}`;
    return this.hasChanges() ? `${text} (chưa lưu, lưu khi bấm nút lưu)` : text;
  });

  /** Hiện đúng ảnh đã lưu trên máy chủ, bỏ thay đổi chưa lưu. */
  setImages(imageIds: readonly string[]): void {
    this.savedIds = [...imageIds];
    this.items.set(imageIds.map(savedItem));
    this.selected.set(imageIds.length > 0 ? 0 : -1);
    this.notice.set(null);
  }

  saved(): readonly string[] {
    return this.savedIds;
  }

  /** Ảnh đã lưu vừa tải xong (hoặc lỗi). */
  loaded(imageId: string, url: string | null, problem: string | null): void {
    this.items.update((items) =>
      items.map((item) => (item.imageId === imageId ? { ...item, url, problem } : item)),
    );
  }

  /** Số ảnh còn thêm được. */
  room(max: number): number {
    return Math.max(0, max - this.items().length);
  }

  /**
   * Thêm ảnh đã kiểm tra vào cuối; báo ảnh bị từ chối và ảnh bỏ qua vì quá số ảnh (cùng lời nhắn
   * với máy quầy).
   */
  add(
    accepted: readonly { fileName: string; file: Blob; url: string }[],
    rejected: readonly string[],
    max: number,
  ): { added: number; skipped: number } {
    const room = this.room(max);
    const kept = accepted.slice(0, room);
    const skipped = accepted.length - kept.length;
    const messages: string[] = [];
    if (rejected.length > 0) {
      messages.push(`Không thêm được ${rejected.length} ảnh. ${rejected.join('; ')}`);
    }
    if (skipped > 0) {
      messages.push(`Mỗi sản phẩm có tối đa ${max} ảnh, đã bỏ qua ${skipped} ảnh`);
    }
    if (kept.length > 0) {
      const start = this.items().length;
      this.items.update((items) => [
        ...items,
        ...kept.map((item) => ({
          key: `new-${++sequence}`,
          imageId: null,
          fileName: item.fileName,
          file: item.file,
          url: item.url,
          problem: null,
        })),
      ]);
      this.selected.set(start);
    }
    this.notice.set(messages.length > 0 ? messages.join('\n') : null);
    return { added: kept.length, skipped };
  }

  full(max: number): string {
    return `Mỗi sản phẩm có tối đa ${max} ảnh, hãy xoá bớt ảnh trước khi thêm`;
  }

  select(index: number): void {
    if (index >= 0 && index < this.items().length) {
      this.selected.set(index);
    }
  }

  /** Chuyển ảnh ở `from` tới `to`; vị trí 0 là ảnh chính. */
  move(from: number, to: number): void {
    const items = [...this.items()];
    if (from < 0 || from >= items.length || to < 0 || to >= items.length || from === to) {
      return;
    }
    items.splice(to, 0, items.splice(from, 1)[0]);
    this.items.set(items);
    this.selected.set(to);
  }

  /** Bỏ ảnh khỏi thư viện (ảnh đã lưu chỉ bị xoá trên máy chủ khi lưu); trả ảnh đã bỏ. */
  remove(index: number): GalleryItem | null {
    const items = [...this.items()];
    if (index < 0 || index >= items.length) {
      return null;
    }
    const [removed] = items.splice(index, 1);
    this.items.set(items);
    this.selected.set(Math.min(index, items.length - 1));
    return removed;
  }

  slots(): ImageSlot[] {
    return this.items().map((item) => ({
      imageId: item.imageId,
      fileName: item.fileName,
      file: item.file,
    }));
  }
}
