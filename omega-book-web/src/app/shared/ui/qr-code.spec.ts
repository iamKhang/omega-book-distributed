import { TestBed } from '@angular/core/testing';

import { QrCode, qrMatrix, qrPath } from './qr-code';

describe('QrCode', () => {
  it('mã hoá chuỗi VietQR thành ma trận có ô định vị ở góc', () => {
    const m = qrMatrix('00020101021238570010A000000727012700069704220113VQRQ0001234567')!;
    expect(m.size).toBeGreaterThanOrEqual(21);
    // Ô định vị góc trên trái: viền đen 7×7
    expect(m.dark(0, 0)).toBe(true);
    expect(m.dark(6, 6)).toBe(true);
    expect(m.dark(1, 1)).toBe(false);
    expect(qrPath(m)).toMatch(/^M4 4h1v1h-1z/);
  });

  it('vẽ SVG có nhãn, báo lỗi khi không mã hoá được', async () => {
    const fixture = TestBed.createComponent(QrCode);
    fixture.componentRef.setInput('text', 'https://pay.example/abc');
    await fixture.whenStable();
    const svg = (fixture.nativeElement as HTMLElement).querySelector('svg')!;
    expect(svg.getAttribute('role')).toBe('img');
    expect(svg.querySelector('path')!.getAttribute('d')!.length).toBeGreaterThan(100);
    fixture.componentRef.setInput('text', 'x'.repeat(5000));
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Không hiện được mã QR');
  });
});
