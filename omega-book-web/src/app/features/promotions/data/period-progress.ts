import { daysBetween } from './promotion-text';

/**
 * Phần trăm thời gian đã trôi qua của một khoảng ngày (`yyyy-MM-dd`, tính cả hai ngày) để vẽ thanh
 * tiến độ trên danh sách và chi tiết: 0 trước ngày bắt đầu, 100 sau ngày kết thúc; `null` khi thiếu
 * ngày.
 */
export function periodProgress(
  start: string | null | undefined,
  end: string | null | undefined,
  today: string,
): number | null {
  if (!start || !end) {
    return null;
  }
  const total = daysBetween(start, end) + 1;
  if (total <= 0) {
    return null;
  }
  const done = daysBetween(start, today) + 1;
  return Math.max(0, Math.min(100, Math.round((done / total) * 100)));
}
