import type { ExportFormat, Sheet, Table } from '../../../core/api/model';
import { change } from './report-format';

/**
 * Bảng chỉ tiêu cho trang "Tổng quan" của file Excel (SummarySheet của máy quầy): mỗi dòng một chỉ
 * tiêu, cột kỳ này và (khi so sánh) kỳ so sánh, % thay đổi. Mỗi ô gửi kèm cách ghi riêng
 * (`{value, format}`: tiền, số đếm, phần trăm) vì các dòng khác kiểu nhau.
 */
export class SummarySheet {
  private readonly rows: unknown[][] = [];

  constructor(private readonly comparing: boolean) {}

  /**
   * Thêm một chỉ tiêu. Chỉ tiêu là tỉ lệ thì cột thay đổi để trống: chênh lệch tỉ lệ đọc theo điểm
   * phần trăm, không theo %.
   */
  add(
    name: string,
    current: number | null,
    previous: number | null,
    format: ExportFormat,
  ): SummarySheet {
    const row: unknown[] = [name, { value: current, format }];
    if (this.comparing) {
      row.push({ value: previous, format });
      row.push(
        format === 'PERCENT' || current === null || previous === null
          ? null
          : change(current, previous),
      );
    }
    this.rows.push(row);
    return this;
  }

  table(caption: string): Table {
    const columns: Table['columns'] = [
      { name: 'Chỉ tiêu', format: 'TEXT' },
      { name: 'Kỳ này', format: 'MONEY' },
    ];
    if (this.comparing) {
      columns.push({ name: 'Kỳ so sánh', format: 'MONEY' });
      columns.push({ name: 'Thay đổi (%)', format: 'PERCENT' });
    }
    return { caption, columns, rows: this.rows, lastRowIsTotal: false };
  }

  /** Trang tính "Tổng quan" chỉ có bảng chỉ tiêu. */
  sheet(): Sheet {
    return { name: 'Tổng quan', tables: [this.table('Chỉ tiêu')] };
  }
}
