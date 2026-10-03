/**
 * Số liệu một biểu đồ, không dính thư viện vẽ (ChartPoint, ReportChart.Series của máy quầy): tên
 * nhóm, giá trị, chú thích khi di chuột, chỉ số dòng gốc (bấm vào cột mở đúng chứng từ).
 */
export interface ChartPoint {
  readonly category: string;
  readonly value: number;
  /** Chú thích, nhiều dòng ngăn bằng "\n". */
  readonly tooltip: string;
  /** Chỉ số dòng số liệu gốc, `-1` nếu không bấm được. */
  readonly index: number;
}

export interface ChartSeries {
  readonly name: string;
  readonly points: readonly ChartPoint[];
}

/** Kiểu biểu đồ: cột đứng (theo thời gian), thanh ngang (theo nhóm), thanh xếp chồng, tròn. */
export type ChartType = 'columns' | 'bars' | 'stacked' | 'pie';

export function point(category: string, value: number, tooltip = '', index = -1): ChartPoint {
  return { category, value, tooltip, index };
}

/**
 * Tên nhóm không trùng nhau (trục gộp các nhóm trùng tên thành một): tên lặp lại thêm " (2)",
 * " (3)"... theo thứ tự xuất hiện; tên trống là "Không rõ".
 */
export function uniqueCategories(points: readonly ChartPoint[]): ChartPoint[] {
  const used = new Set<string>();
  const seen = new Map<string, number>();
  return points.map((p) => {
    const name = p.category?.trim() ? p.category : 'Không rõ';
    let candidate = name;
    let n = seen.get(name) ?? 1;
    while (used.has(candidate)) {
      n++;
      candidate = `${name} (${n})`;
    }
    seen.set(name, n);
    used.add(candidate);
    return { ...p, category: candidate };
  });
}

/** `limit` điểm đầu (danh sách đã sắp). */
export function top(points: readonly ChartPoint[], limit: number): ChartPoint[] {
  return points.slice(0, limit);
}

/** Có điểm nào để vẽ (biểu đồ tròn: có phần khác 0). */
export function drawable(series: readonly ChartSeries[], type: ChartType): boolean {
  const any = series.some((s) => s.points.length > 0);
  const value = series.some((s) => s.points.some((p) => p.value !== 0));
  return any && (type !== 'pie' || value);
}

/** Các nhóm theo thứ tự số liệu. */
export function categories(series: readonly ChartSeries[]): string[] {
  const result: string[] = [];
  for (const s of series) {
    for (const p of s.points) {
      if (!result.includes(p.category)) {
        result.push(p.category);
      }
    }
  }
  return result;
}

/** Câu mô tả biểu đồ cho trình đọc màn hình: số nhóm, nhóm lớn nhất của chuỗi đầu. */
export function chartSummary(
  title: string,
  series: readonly ChartSeries[],
  format: (value: number) => string,
): string {
  const first = series[0];
  if (!first || first.points.length === 0) {
    return title;
  }
  const max = first.points.reduce((best, p) => (p.value > best.value ? p : best), first.points[0]);
  const names = series.map((s) => s.name).join(', ');
  return (
    `${title}: ${first.points.length} nhóm (${names}); ` +
    `lớn nhất ${max.category} ${format(max.value)}. Xem bảng số liệu bên dưới biểu đồ.`
  );
}
