import { DOCUMENT } from '@angular/common';
import { Injectable, effect, inject, signal } from '@angular/core';

const KEY = 'omega.theme';

/** Sáng/tối bằng class `.dark` trên <html> (PrimeNG darkModeSelector, Tailwind dark:). */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  readonly dark = signal(this.initial());

  constructor() {
    effect(() => {
      const dark = this.dark();
      this.document.documentElement.classList.toggle('dark', dark);
      try {
        localStorage.setItem(KEY, dark ? 'dark' : 'light');
      } catch {
        // không lưu được thì thôi
      }
    });
  }

  toggle(): void {
    this.dark.update((dark) => !dark);
  }

  private initial(): boolean {
    try {
      const saved = localStorage.getItem(KEY);
      if (saved === 'dark' || saved === 'light') {
        return saved === 'dark';
      }
    } catch {
      // bỏ qua
    }
    return typeof matchMedia === 'function' && matchMedia('(prefers-color-scheme: dark)').matches;
  }
}
