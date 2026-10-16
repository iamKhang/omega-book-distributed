import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { StatCard } from './stat-card';

describe('StatCard (ô chỉ số)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] }),
  );

  async function render(inputs: Record<string, unknown>) {
    const fixture = TestBed.createComponent(StatCard);
    for (const [name, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(name, value);
    }
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('số, viên thay đổi tăng là tốt', async () => {
    const root = await render({ label: 'Doanh số', value: '300.000 ₫', delta: 12.5 });
    expect(root.querySelector('.ob-tile-value')?.textContent?.trim()).toBe('300.000 ₫');
    const delta = root.querySelector('.ob-delta')!;
    expect(delta.textContent?.trim()).toBe('+12,5%');
    expect(delta.classList).toContain('ob-delta-better');
  });

  it('giảm là tốt khi lowerIsBetter; đang tải thì "…" và không có viên', async () => {
    const root = await render({ label: 'Đổi trả', value: '3', delta: -3, lowerIsBetter: true });
    expect(root.querySelector('.ob-delta')!.classList).toContain('ob-delta-better');
    const loading = await render({ label: 'Đổi trả', value: '3', delta: 5, loading: true });
    expect(loading.querySelector('.ob-tile-value')?.textContent?.trim()).toBe('…');
    expect(loading.querySelector('.ob-delta')).toBeNull();
    expect(loading.querySelector('article')?.getAttribute('aria-busy')).toBe('true');
  });
});
