import { periodProgress } from './period-progress';

describe('periodProgress', () => {
  it('tính cả hai ngày, chặn trong 0..100', () => {
    expect(periodProgress('2026-12-01', '2026-12-10', '2026-11-30')).toBe(0);
    expect(periodProgress('2026-12-01', '2026-12-10', '2026-12-01')).toBe(10);
    expect(periodProgress('2026-12-01', '2026-12-10', '2026-12-05')).toBe(50);
    expect(periodProgress('2026-12-01', '2026-12-10', '2026-12-10')).toBe(100);
    expect(periodProgress('2026-12-01', '2026-12-10', '2027-01-01')).toBe(100);
  });

  it('thiếu ngày hoặc khoảng sai thì không có thanh', () => {
    expect(periodProgress(null, '2026-12-10', '2026-12-05')).toBeNull();
    expect(periodProgress('2026-12-10', '2026-12-01', '2026-12-05')).toBeNull();
  });
});
