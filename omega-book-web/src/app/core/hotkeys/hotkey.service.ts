import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { DOCUMENT } from '@angular/common';

import { isTextInput } from '../../shared/utils/dom';
import { HOTKEYS, HotkeyDef, matchesHotkey } from './hotkeys';

type Handler = (event: KeyboardEvent) => void;

/**
 * Phím tắt toàn cục: một bộ nghe keydown trên document, tra bảng HOTKEYS theo `event.code`. Màn
 * hình gắn việc cho phím bằng {@link bind}; gắn sau che gắn trước (màn hình con đè màn hình cha),
 * tự gỡ khi màn hình đóng. Phím có việc thì chặn hành vi mặc định của trình duyệt (F1 trợ giúp, F3,
 * Ctrl+F tìm trong trang...).
 */
@Injectable({ providedIn: 'root' })
export class HotkeyService {
  private readonly document = inject(DOCUMENT);
  private readonly handlers = new Map<string, Handler[]>();
  private readonly sheetOpen = signal(false);
  readonly sheetVisible = this.sheetOpen.asReadonly();

  constructor() {
    const listener = (event: KeyboardEvent) => this.dispatch(event);
    this.document.addEventListener('keydown', listener, { capture: true });
    inject(DestroyRef).onDestroy(() =>
      this.document.removeEventListener('keydown', listener, { capture: true }),
    );
  }

  /**
   * Gắn việc cho phím tắt có mã `id` trong bảng. Trả hàm gỡ; truyền `destroyRef` để tự gỡ khi
   * thành phần bị huỷ.
   */
  bind(id: string, handler: Handler, destroyRef?: DestroyRef): () => void {
    if (!HOTKEYS.some((def) => def.id === id)) {
      throw new Error(`Không có phím tắt ${id} trong bảng HOTKEYS`);
    }
    const stack = this.handlers.get(id) ?? [];
    stack.push(handler);
    this.handlers.set(id, stack);
    const unbind = () => {
      const current = this.handlers.get(id);
      const index = current?.lastIndexOf(handler) ?? -1;
      if (current && index >= 0) {
        current.splice(index, 1);
      }
    };
    destroyRef?.onDestroy(unbind);
    return unbind;
  }

  openSheet(): void {
    this.sheetOpen.set(true);
  }

  closeSheet(): void {
    this.sheetOpen.set(false);
  }

  /** Xử lý một phím; trả true nếu đã có việc chạy (để test). */
  dispatch(event: KeyboardEvent): boolean {
    if (event.defaultPrevented || event.isComposing) {
      return false;
    }
    const inInput = isTextInput(event.target);
    for (const def of HOTKEYS) {
      if (!matchesHotkey(def, event) || (inInput && !def.inInput)) {
        continue;
      }
      const handler = this.top(def);
      if (handler) {
        event.preventDefault();
        event.stopPropagation();
        handler(event);
        return true;
      }
    }
    return false;
  }

  private top(def: HotkeyDef): Handler | undefined {
    const stack = this.handlers.get(def.id);
    return stack && stack.length > 0 ? stack[stack.length - 1] : undefined;
  }
}
