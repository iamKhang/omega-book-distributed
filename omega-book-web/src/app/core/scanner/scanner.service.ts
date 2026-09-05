import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, InjectionToken, inject } from '@angular/core';

import { isTextInput } from '../../shared/utils/dom';
import { ScanBuffer } from './scan-buffer';

/** Đồng hồ (mili giây) cho bộ đệm quét; test thay bằng đồng hồ giả. */
export const SCANNER_CLOCK = new InjectionToken<() => number>('SCANNER_CLOCK', {
  providedIn: 'root',
  factory: () => () => performance.now(),
});

/** Khoảng cách tối đa giữa hai phím của một lần quét (mili giây). */
export const SCANNER_MAX_GAP = new InjectionToken<number>('SCANNER_MAX_GAP', {
  providedIn: 'root',
  factory: () => ScanBuffer.DEFAULT_MAX_GAP_MILLIS,
});

type ScanHandler = (code: string) => void;

/**
 * Bắt súng quét mã vạch kiểu bàn phím ở bất kì đâu trên trang (kế hoạch mục 6.2). Chỉ gom phím khi
 * có màn hình đang nghe ({@link listen}, ví dụ Bán hàng ở W1) và con trỏ không ở ô nhập chữ; Enter
 * kết thúc lần quét bị chặn để không bấm nhầm nút đang có con trỏ.
 */
@Injectable({ providedIn: 'root' })
export class ScannerService {
  private readonly document = inject(DOCUMENT);
  private readonly clock = inject(SCANNER_CLOCK);
  private readonly buffer = new ScanBuffer(inject(SCANNER_MAX_GAP));
  private readonly handlers: ScanHandler[] = [];

  constructor() {
    const listener = (event: KeyboardEvent) => this.handle(event);
    this.document.addEventListener('keydown', listener);
    inject(DestroyRef).onDestroy(() => this.document.removeEventListener('keydown', listener));
  }

  /** Nghe mã quét; người nghe sau cùng nhận mã. Trả hàm gỡ, hoặc tự gỡ theo destroyRef. */
  listen(handler: ScanHandler, destroyRef?: DestroyRef): () => void {
    this.handlers.push(handler);
    const stop = () => {
      const index = this.handlers.lastIndexOf(handler);
      if (index >= 0) {
        this.handlers.splice(index, 1);
      }
      if (this.handlers.length === 0) {
        this.buffer.reset();
      }
    };
    destroyRef?.onDestroy(stop);
    return stop;
  }

  /** Xử lý một phím (công khai để test); trả mã nếu phím Enter kết thúc một lần quét. */
  handle(event: KeyboardEvent): string | null {
    if (this.handlers.length === 0 || event.ctrlKey || event.metaKey || event.altKey) {
      return null;
    }
    const inInput = isTextInput(event.target);
    const now = this.clock();
    if (event.key === 'Enter') {
      const code = this.buffer.enter(now, inInput);
      if (code) {
        event.preventDefault();
        event.stopPropagation();
        this.handlers[this.handlers.length - 1](code);
      }
      return code;
    }
    if (event.key.length === 1) {
      this.buffer.typed(event.key, now, inInput);
    }
    return null;
  }
}
