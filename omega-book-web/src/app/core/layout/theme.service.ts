import { DOCUMENT } from '@angular/common';
import { Injectable, computed, effect, inject, signal } from '@angular/core';

import {
  NO_OVERRIDES,
  ThemeMode,
  ThemeOverrides,
  cssVariables,
  parseOverrides,
  sameOverrides,
} from './theme-colors';

const KEY = 'omega.theme';
const COLORS_KEY = 'omega.theme.colors';
const MOTION_KEY = 'omega.motion';

/**
 * Giao diện: sáng/tối bằng class `.dark` trên <html> (PrimeNG darkModeSelector, Tailwind dark:),
 * màu tự chọn đè lên biến --ob-* (và biến PrimeNG theo cùng màu) bằng style của <html>, tắt hiệu
 * ứng chuyển động bằng class `ob-reduce-motion`. Như Theme của máy quầy: `colors` là bản đang xem
 * (áp ngay), `save()` mới ghi lại cho lần sau (localStorage của trình duyệt này).
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  readonly dark = signal(this.initial());
  readonly mode = computed<ThemeMode>(() => (this.dark() ? 'dark' : 'light'));
  /** Màu tự chọn đang áp (chưa chắc đã lưu). */
  readonly colors = signal<ThemeOverrides>(parseOverrides(read(COLORS_KEY)));
  private readonly savedColors = signal<ThemeOverrides>(this.colors());
  readonly dirty = computed(() => !sameOverrides(this.colors(), this.savedColors()));
  readonly motion = signal(this.initialMotion());
  private applied: string[] = [];

  constructor() {
    effect(() => {
      const dark = this.dark();
      this.document.documentElement.classList.toggle('dark', dark);
      write(KEY, dark ? 'dark' : 'light');
    });
    effect(() => this.apply(cssVariables(this.colors(), this.mode())));
    effect(() => {
      const motion = this.motion();
      this.document.documentElement.classList.toggle('ob-reduce-motion', !motion);
      write(MOTION_KEY, motion ? 'on' : 'off');
    });
  }

  toggle(): void {
    this.dark.update((dark) => !dark);
  }

  setMode(mode: ThemeMode): void {
    this.dark.set(mode === 'dark');
  }

  /** Xem trước một bảng màu (áp ngay, chưa lưu). */
  preview(colors: ThemeOverrides): void {
    this.colors.set(colors);
  }

  /** Ghi bảng màu đang xem cho lần sau. */
  save(): boolean {
    const colors = this.colors();
    const empty = sameOverrides(colors, NO_OVERRIDES);
    if (!write(COLORS_KEY, empty ? null : JSON.stringify(colors))) {
      return false;
    }
    this.savedColors.set(colors);
    return true;
  }

  /** Bỏ thay đổi chưa lưu. */
  revert(): void {
    this.colors.set(this.savedColors());
  }

  private apply(vars: Record<string, string>): void {
    const style = this.document.documentElement.style;
    for (const name of this.applied) {
      if (!(name in vars)) {
        style.removeProperty(name);
      }
    }
    for (const [name, value] of Object.entries(vars)) {
      style.setProperty(name, value);
    }
    this.applied = Object.keys(vars);
  }

  private initial(): boolean {
    const saved = read(KEY);
    if (saved === 'dark' || saved === 'light') {
      return saved === 'dark';
    }
    return typeof matchMedia === 'function' && matchMedia('(prefers-color-scheme: dark)').matches;
  }

  private initialMotion(): boolean {
    const saved = read(MOTION_KEY);
    if (saved === 'on' || saved === 'off') {
      return saved === 'on';
    }
    return !(
      typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches
    );
  }
}

function read(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

/** `null` thì xoá khoá. `false` nếu trình duyệt không cho lưu. */
function write(key: string, value: string | null): boolean {
  try {
    if (value === null) {
      localStorage.removeItem(key);
    } else {
      localStorage.setItem(key, value);
    }
    return true;
  } catch {
    return false;
  }
}
