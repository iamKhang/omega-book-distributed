import type { ExportFormat, Table } from '../../../core/api/model';
import { formatDate } from '../../../shared/pipes/format';
import { decimal, money, number, percent } from './report-format';

/**
 * Một cột của bảng thống kê (ReportColumn của máy quầy): cách lấy giá trị, kiểu số liệu (định
 * dạng, canh lề, sắp xếp, ô số khi xuất Excel), cột giá vốn/lợi nhuận (ẩn hẳn khi không có quyền),
 * cột kỳ so sánh (ẩn khi không so sánh), chữ thay cho ô trống.
 */
export interface ReportColumn<T> {
  readonly name: string;
  readonly kind: ExportFormat;
  readonly value: (row: T) => unknown;
  readonly profit?: boolean;
  readonly compare?: boolean;
  /** Chữ thay cho ô trống ("Chưa bán"), không có thì để trống. */
  readonly nullText?: string;
}

type Value<T> = (row: T) => unknown;

export const text = <T>(name: string, value: Value<T>): ReportColumn<T> => ({
  name,
  kind: 'TEXT',
  value,
});
export const integer = <T>(name: string, value: Value<T>): ReportColumn<T> => ({
  name,
  kind: 'INTEGER',
  value,
});
export const moneyColumn = <T>(name: string, value: Value<T>): ReportColumn<T> => ({
  name,
  kind: 'MONEY',
  value,
});
export const percentColumn = <T>(name: string, value: Value<T>): ReportColumn<T> => ({
  name,
  kind: 'PERCENT',
  value,
});
export const decimalColumn = <T>(name: string, value: Value<T>): ReportColumn<T> => ({
  name,
  kind: 'DECIMAL',
  value,
});
export const dateTime = <T>(name: string, value: Value<T>): ReportColumn<T> => ({
  name,
  kind: 'DATE_TIME',
  value,
});

/** Cột giá vốn, lợi nhuận. */
export const profitOnly = <T>(column: ReportColumn<T>): ReportColumn<T> => ({
  ...column,
  profit: true,
});
/** Cột của kỳ so sánh. */
export const compareOnly = <T>(column: ReportColumn<T>): ReportColumn<T> => ({
  ...column,
  compare: true,
});
export const whenEmpty = <T>(column: ReportColumn<T>, nullText: string): ReportColumn<T> => ({
  ...column,
  nullText,
});

export function numeric(kind: ExportFormat): boolean {
  return kind === 'INTEGER' || kind === 'MONEY' || kind === 'PERCENT' || kind === 'DECIMAL';
}

/** Các cột hiện với quyền và chế độ so sánh đang có. */
export function visibleColumns<T>(
  columns: readonly ReportColumn<T>[],
  profit: boolean,
  compare: boolean,
): ReportColumn<T>[] {
  return columns.filter((c) => (profit || !c.profit) && (compare || !c.compare));
}

/** Giá trị gốc của ô, `null` nếu trống. */
export function read<T>(column: ReportColumn<T>, row: T): unknown {
  const value = column.value(row);
  return value === undefined || value === '' ? null : value;
}

/** Chữ hiển thị của một giá trị theo kiểu cột. */
export function formatValue(kind: ExportFormat, value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (typeof value !== 'number') {
    return kind === 'DATE_TIME'
      ? formatDate(String(value), 'datetime')
      : kind === 'DATE'
        ? formatDate(String(value))
        : String(value);
  }
  switch (kind) {
    case 'INTEGER':
      return number(value);
    case 'MONEY':
      return money(value);
    case 'PERCENT':
      return percent(value);
    case 'DECIMAL':
      return decimal(value, 2);
    default:
      return String(value);
  }
}

/** Chữ của một ô (ô trống thì `nullText`). */
export function display<T>(column: ReportColumn<T>, row: T): string {
  const value = read(column, row);
  return value === null ? (column.nullText ?? '') : formatValue(column.kind, value);
}

/** Cách sắp một bảng: tên cột và chiều. */
export interface SortState {
  readonly column: string;
  readonly order: 'asc' | 'desc';
}

/** Sắp theo giá trị gốc (số theo số, ngày theo ngày, chữ không phân biệt hoa thường); ô trống đứng đầu. */
export function compareValues(a: unknown, b: unknown): number {
  if (a === null && b === null) {
    return 0;
  }
  if (a === null) {
    return -1;
  }
  if (b === null) {
    return 1;
  }
  if (typeof a === 'number' && typeof b === 'number') {
    return a - b;
  }
  return String(a).localeCompare(String(b), 'vi', { sensitivity: 'base' });
}

/** Các dòng theo cách sắp (không có thì giữ thứ tự máy chủ trả); sắp ổn định. */
export function sortRows<T>(
  rows: readonly T[],
  columns: readonly ReportColumn<T>[],
  sort: SortState | null,
): T[] {
  const column = sort ? columns.find((c) => c.name === sort.column) : undefined;
  if (!sort || !column) {
    return [...rows];
  }
  const sign = sort.order === 'asc' ? 1 : -1;
  return rows
    .map((row, index) => ({ row, index, value: read(column, row) }))
    .sort((x, y) => sign * compareValues(x.value, y.value) || x.index - y.index)
    .map((x) => x.row);
}

/**
 * Bảng Excel đúng như đang hiện: các cột đang hiện, các dòng theo thứ tự đang hiện, dòng tổng ở
 * cuối (in đậm). Ô trống ghi `nullText` nếu có.
 */
export function excelTable<T>(
  caption: string | null,
  columns: readonly ReportColumn<T>[],
  rows: readonly T[],
  total: T | null,
): Table {
  const values = (row: T) =>
    columns.map((column) => {
      const value = read(column, row);
      return value === null ? (column.nullText ?? null) : value;
    });
  const data = rows.map(values);
  if (total !== null) {
    data.push(values(total));
  }
  return {
    ...(caption ? { caption } : {}),
    columns: columns.map((c) => ({ name: c.name, format: c.kind })),
    rows: data,
    lastRowIsTotal: total !== null,
  };
}
