import { describe, expect, it } from 'vitest';

import {
  DENOMINATIONS,
  addNotes,
  cashProblem,
  changeBreakdown,
  changeOf,
  countLines,
  emptyCounts,
  indexOfDigit,
  noteShortcut,
  notesTotal,
} from './cash-notes';

const nbsp = (text: string) => text.replace(/\u00a0/g, ' ');

describe('cash-notes (như CashNotesTest của JavaFX)', () => {
  it('mệnh giá từ lớn tới nhỏ như Denominations', () => {
    expect(DENOMINATIONS).toEqual([
      500_000, 200_000, 100_000, 50_000, 20_000, 10_000, 5_000, 2_000, 1_000, 500,
    ]);
  });

  it('tổng theo thứ tự mệnh giá', () => {
    const counts = emptyCounts();
    counts[0] = 1;
    counts[3] = 2;
    counts[9] = 3;
    expect(notesTotal(counts)).toBe(601_500);
    expect(notesTotal(emptyCounts())).toBe(0);
  });

  it('thối bằng ít tờ nhất', () => {
    expect(changeBreakdown(50_000)).toBe('1 × 50.000');
    expect(changeBreakdown(27_500)).toBe('1 × 20.000, 1 × 5.000, 1 × 2.000, 1 × 500');
    expect(changeBreakdown(450_000)).toBe('2 × 200.000, 1 × 50.000');
    expect(changeBreakdown(0)).toBe('');
    expect(changeBreakdown(-1_000)).toBe('');
  });

  it('phần lẻ dưới tờ nhỏ nhất ghi riêng', () => {
    expect(nbsp(changeBreakdown(1_300))).toBe('1 × 1.000, còn lẻ 300 ₫');
    expect(nbsp(changeBreakdown(300))).toBe('lẻ 300 ₫');
  });

  it('phím tắt Alt+số theo mệnh giá', () => {
    expect(noteShortcut(0)).toBe('Alt+1');
    expect(noteShortcut(8)).toBe('Alt+9');
    expect(noteShortcut(9)).toBe('Alt+0');
    expect(indexOfDigit(1)).toBe(0);
    expect(indexOfDigit(3)).toBe(2);
    expect(indexOfDigit(0)).toBe(9);
  });

  it('thêm, bớt tờ trong khoảng 0..9999', () => {
    let counts = addNotes(emptyCounts(), 4, 1);
    counts = addNotes(counts, 4, 1);
    expect(counts[4]).toBe(2);
    expect(addNotes(counts, 4, -5)[4]).toBe(0);
    expect(addNotes(counts, 4, 20_000)[4]).toBe(9999);
    expect(countLines(counts)).toEqual([{ denomination: 20_000, quantity: 2 }]);
  });

  it('tiền thối và lỗi tiền khách đưa như bản Swing', () => {
    expect(changeOf(100_000, 72_400)).toBe(27_600);
    expect(changeOf(50_000, 72_400)).toBe(-22_400);
    expect(cashProblem(null, 10_000)).toBe('Vui lòng nhập số tiền khách đã đưa!');
    expect(cashProblem(5_000, 10_000)).toBe('Tiền khách đưa ít hơn số tiền cần thanh toán!');
    expect(cashProblem(10_000, 10_000)).toBeNull();
  });
});
