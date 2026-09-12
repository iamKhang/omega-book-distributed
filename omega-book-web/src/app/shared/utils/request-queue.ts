import { signal } from '@angular/core';

/**
 * Hàng đợi yêu cầu chạy lần lượt (như `RequestQueue` của máy quầy JavaFX): mỗi bước chỉ dựng yêu
 * cầu khi tới lượt nên đọc được trạng thái mới nhất; quét liên tục hay bấm phím nhanh vẫn đúng thứ
 * tự. `clearPending` bỏ các bước chưa chạy (huỷ đơn, đổi đơn).
 */
export class RequestQueue {
  private readonly pending: (() => Promise<void>)[] = [];
  private running = false;
  private readonly busyState = signal(false);
  readonly busy = this.busyState.asReadonly();

  /** Thêm một bước; bước tự bắt lỗi của nó (lỗi lọt ra chỉ dừng bước đó). */
  submit(step: () => Promise<void>): void {
    this.pending.push(step);
    this.busyState.set(true);
    if (!this.running) {
      void this.drain();
    }
  }

  clearPending(): void {
    this.pending.length = 0;
    if (!this.running) {
      this.busyState.set(false);
    }
  }

  /** Chờ tới khi hàng đợi rỗng (cho test). */
  async idle(): Promise<void> {
    while (this.running || this.pending.length > 0) {
      await new Promise((resolve) => setTimeout(resolve, 0));
    }
  }

  private async drain(): Promise<void> {
    this.running = true;
    try {
      while (this.pending.length > 0) {
        const step = this.pending.shift()!;
        try {
          await step();
        } catch (error) {
          console.warn('Bước trong hàng đợi lỗi', error);
        }
      }
    } finally {
      this.running = false;
      this.busyState.set(this.pending.length > 0);
    }
  }
}
