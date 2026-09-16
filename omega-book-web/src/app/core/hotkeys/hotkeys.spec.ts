import { DestroyRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { HOTKEYS, RESERVED, hotkeyLabel, matchesHotkey, sameCombination } from './hotkeys';
import { HotkeyService } from './hotkey.service';

describe('Bảng phím tắt', () => {
  it('không dùng phím trình duyệt giữ', () => {
    const clashes = HOTKEYS.filter((def) => RESERVED.some((r) => sameCombination(def, r)));
    expect(clashes.map((def) => `${def.id}: ${hotkeyLabel(def)}`)).toEqual([]);
  });

  it('mỗi tổ hợp chỉ một việc, mỗi mã một dòng', () => {
    const ids = HOTKEYS.map((d) => d.id);
    expect(new Set(ids).size).toBe(ids.length);
    const combos = HOTKEYS.map((d) => hotkeyLabel(d) + (d.shift ? '+shift' : ''));
    expect(new Set(combos).size).toBe(combos.length);
  });

  it('so theo event.code (vị trí phím), Ctrl hoặc ⌘ như nhau', () => {
    const alt1 = HOTKEYS.find((d) => d.id === 'payment.note.0')!;
    expect(alt1.code).toBe('Digit1');
    // Option+1 trên macOS ra kí tự "¡" nhưng code vẫn là Digit1
    expect(
      matchesHotkey(alt1, new KeyboardEvent('keydown', { code: 'Digit1', key: '¡', altKey: true })),
    ).toBe(true);
    const palette = HOTKEYS.find((d) => d.id === 'palette')!;
    expect(
      matchesHotkey(palette, new KeyboardEvent('keydown', { code: 'KeyK', metaKey: true })),
    ).toBe(true);
    expect(
      matchesHotkey(
        palette,
        new KeyboardEvent('keydown', { code: 'KeyK', ctrlKey: true, shiftKey: true }),
      ),
    ).toBe(false);
    expect(hotkeyLabel(palette)).toBe('Ctrl+K');
    expect(hotkeyLabel(HOTKEYS.find((d) => d.id === 'sales.cash')!)).toBe('Alt+C');
  });

  it('phím W1: bớt tờ Alt+Shift+số, chọn dòng Ctrl+↑/↓, +/−, Delete', () => {
    const remove = HOTKEYS.find((d) => d.id === 'payment.removeNote.9')!;
    expect(hotkeyLabel(remove)).toBe('Alt+Shift+0');
    expect(
      matchesHotkey(
        remove,
        new KeyboardEvent('keydown', { code: 'Digit0', key: ')', altKey: true, shiftKey: true }),
      ),
    ).toBe(true);
    expect(hotkeyLabel(HOTKEYS.find((d) => d.id === 'sales.cartUp')!)).toBe('Ctrl+↑');
    expect(hotkeyLabel(HOTKEYS.find((d) => d.id === 'sales.increase')!)).toBe('+');
    expect(hotkeyLabel(HOTKEYS.find((d) => d.id === 'sales.decrease')!)).toBe('−');
    expect(hotkeyLabel(HOTKEYS.find((d) => d.id === 'sales.removeLine')!)).toBe('Delete');
    expect(HOTKEYS.some((d) => d.phase)).toBe(false);
  });

  it('các phím F5 (cả tải lại danh sách), F6, F7, F10 của máy quầy được đổi', () => {
    const fx = HOTKEYS.filter((d) => d.fx).map((d) => d.fx);
    expect(fx.sort()).toEqual(['F10', 'F5', 'F5', 'F6', 'F7']);
    expect(hotkeyLabel(HOTKEYS.find((d) => d.id === 'list.refresh')!)).toBe('Alt+Shift+R');
  });
});

describe('HotkeyService', () => {
  let service: HotkeyService;

  beforeEach(() => {
    service = TestBed.inject(HotkeyService);
  });

  function press(init: KeyboardEventInit, target: EventTarget = document.body): KeyboardEvent {
    const event = new KeyboardEvent('keydown', { bubbles: true, cancelable: true, ...init });
    target.dispatchEvent(event);
    return event;
  }

  it('chạy việc đã gắn và chặn hành vi mặc định', () => {
    let opened = 0;
    service.bind('help', () => opened++);
    const event = press({ code: 'F1', key: 'F1' });
    expect(opened).toBe(1);
    expect(event.defaultPrevented).toBe(true);
  });

  it('phím chưa có việc thì để trình duyệt xử lý', () => {
    const event = press({ code: 'F3', key: 'F3' });
    expect(event.defaultPrevented).toBe(false);
  });

  it('gắn sau che gắn trước, gỡ thì trả lại', () => {
    const calls: string[] = [];
    service.bind('palette', () => calls.push('shell'));
    const unbind = service.bind('palette', () => calls.push('page'));
    press({ code: 'KeyK', ctrlKey: true });
    unbind();
    press({ code: 'KeyK', ctrlKey: true });
    expect(calls).toEqual(['page', 'shell']);
  });

  it('trong ô nhập chỉ chạy phím được phép (Ctrl+K có, ? không)', () => {
    const calls: string[] = [];
    service.bind('help.question', () => calls.push('?'));
    service.bind('palette', () => calls.push('palette'));
    const input = document.createElement('input');
    document.body.appendChild(input);
    press({ code: 'Slash', key: '?', shiftKey: true }, input);
    press({ code: 'KeyK', ctrlKey: true }, input);
    press({ code: 'Slash', key: '?', shiftKey: true });
    expect(calls).toEqual(['palette', '?']);
    input.remove();
  });

  it('tự gỡ khi thành phần bị huỷ, từ chối mã không có trong bảng', () => {
    const callbacks: (() => void)[] = [];
    const destroyRef = {
      onDestroy: (fn: () => void) => callbacks.push(fn),
    } as unknown as DestroyRef;
    let calls = 0;
    service.bind('sidebar', () => calls++, destroyRef);
    callbacks.forEach((fn) => fn());
    press({ code: 'KeyB', ctrlKey: true });
    expect(calls).toBe(0);
    expect(() => service.bind('khong-co', () => undefined)).toThrow();
  });

  it('bảng phím tắt mở, đóng', () => {
    service.openSheet();
    expect(service.sheetVisible()).toBe(true);
    service.closeSheet();
    expect(service.sheetVisible()).toBe(false);
  });
});
