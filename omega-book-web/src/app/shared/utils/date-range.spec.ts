import {
  ALL_DATES,
  dateInput,
  isoDate,
  presetRange,
  rangeActive,
  rangeProblem,
  rangeText,
} from './date-range';

describe('date-range', () => {
  const today = new Date(2026, 11, 22); // 22/12/2026

  it('tính khoảng của các nút chọn nhanh như ReportPeriod', () => {
    expect(presetRange('TODAY', today)).toEqual({ from: '2026-12-22', to: '2026-12-22' });
    expect(presetRange('LAST_7_DAYS', today)).toEqual({ from: '2026-12-16', to: '2026-12-22' });
    expect(presetRange('THIS_MONTH', today)).toEqual({ from: '2026-12-01', to: '2026-12-31' });
    expect(presetRange('LAST_MONTH', today)).toEqual({ from: '2026-11-01', to: '2026-11-30' });
    // Qua năm
    expect(presetRange('LAST_MONTH', new Date(2027, 0, 5))).toEqual({
      from: '2026-12-01',
      to: '2026-12-31',
    });
    expect(presetRange('LAST_7_DAYS', new Date(2027, 0, 3)).from).toBe('2026-12-28');
  });

  it('ghi khoảng ngày cho chip lọc', () => {
    expect(rangeActive(ALL_DATES)).toBe(false);
    expect(rangeText(ALL_DATES)).toBe('Tất cả');
    expect(rangeText({ from: '2026-12-22', to: '2026-12-22' })).toBe('22/12/2026');
    expect(rangeText({ from: '2026-12-01', to: '2026-12-22' })).toBe('01/12/2026 – 22/12/2026');
    expect(rangeText({ from: '2026-12-01', to: null })).toBe('01/12/2026 – …');
    expect(rangeText({ from: null, to: '2026-12-22' })).toBe('… – 22/12/2026');
  });

  it('kiểm tra hai đầu và ô ngày', () => {
    expect(rangeProblem({ from: '2026-12-23', to: '2026-12-22' })).toBe(
      'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc',
    );
    expect(rangeProblem({ from: '2026-12-22', to: '2026-12-22' })).toBeNull();
    expect(rangeProblem({ from: '2026-12-22', to: null })).toBeNull();
    expect(dateInput('2026-12-22')).toBe('2026-12-22');
    expect(dateInput('')).toBeNull();
    expect(dateInput('22/12/2026')).toBeNull();
    expect(isoDate(new Date(2026, 0, 5))).toBe('2026-01-05');
  });
});
