import { Injectable, signal } from '@angular/core';

/**
 * Máy chủ trả 426 (CLIENT_UPDATE_REQUIRED): trang đang mở là bản web cũ hơn bản máy chủ yêu cầu.
 * Bản web không cần cài, chỉ cần tải lại trang để lấy bản nginx đang phục vụ.
 */
@Injectable({ providedIn: 'root' })
export class UpdateRequired {
  /** Câu hiện cho người dùng (chi tiết của máy chủ chỉ dành cho máy quầy). */
  static readonly TEXT = 'Đã có bản cập nhật. Tải lại trang để tiếp tục.';

  private readonly state = signal<string | null>(null);
  readonly message = this.state.asReadonly();

  raise(message: string): void {
    this.state.set(message);
  }

  reload(): void {
    location.reload();
  }
}
