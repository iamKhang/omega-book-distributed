import type {
  CountLine,
  CountRequest,
  StocktakeDto,
  StocktakeLineDto,
} from '../../../core/api/model';
import { formatMoney } from '../../../shared/pipes/format';

/** Một dòng đếm: số đếm (`null`: chưa đếm), nguyên nhân, đã sửa mà chưa lưu. */
export interface CountRow {
  readonly line: StocktakeLineDto;
  readonly counted: number | null;
  readonly reason: string;
  readonly dirty: boolean;
}

export type CountFilter = 'ALL' | 'UNCOUNTED' | 'VARIANCE' | 'DIRTY';

export const COUNT_FILTERS: { label: string; value: CountFilter }[] = [
  { label: 'Tất cả dòng', value: 'ALL' },
  { label: 'Chưa đếm', value: 'UNCOUNTED' },
  { label: 'Bị lệch', value: 'VARIANCE' },
  { label: 'Chưa lưu', value: 'DIRTY' },
];

/**
 * Bảng đếm của một phiếu kiểm kê (CountSheet của máy quầy, như Stocktake_GUI của Swing): số đếm và
 * nguyên nhân từng dòng, dòng đã sửa mà chưa lưu, đếm nhanh +1 theo mã quét; yêu cầu gửi máy chủ chỉ
 * gồm dòng đã sửa. Hàm thuần trên mảng bất biến.
 */
export function rowsOf(stocktake: StocktakeDto): CountRow[] {
  return (stocktake.lines ?? []).map((line) => ({
    line,
    counted: line.countedQuantity ?? null,
    reason: line.reason ?? '',
    dirty: false,
  }));
}

/** Vị trí dòng của sản phẩm (mã không phân biệt hoa thường), −1 nếu không thuộc phiếu. */
export function find(rows: readonly CountRow[], productId: string | null | undefined): number {
  if (!productId) {
    return -1;
  }
  const id = productId.trim().toLowerCase();
  return rows.findIndex((r) => (r.line.productId ?? '').toLowerCase() === id);
}

export function setCounted(
  rows: readonly CountRow[],
  index: number,
  counted: number | null,
): CountRow[] {
  return rows.map((r, i) => (i === index ? { ...r, counted, dirty: true } : r));
}

export function setReason(rows: readonly CountRow[], index: number, reason: string): CountRow[] {
  return rows.map((r, i) => (i === index ? { ...r, reason, dirty: true } : r));
}

/** Đếm nhanh: cộng 1 vào số đếm của dòng. */
export function increment(rows: readonly CountRow[], index: number): CountRow[] {
  return rows.map((r, i) =>
    i === index ? { ...r, counted: (r.counted ?? 0) + 1, dirty: true } : r,
  );
}

export function dirtyCount(rows: readonly CountRow[]): number {
  return rows.filter((r) => r.dirty).length;
}

/** Dòng hiện theo bộ lọc "Hiện". */
export function visible(row: CountRow, filter: CountFilter): boolean {
  switch (filter) {
    case 'UNCOUNTED':
      return row.counted === null;
    case 'VARIANCE':
      return !row.dirty && !!row.line.difference;
    case 'DIRTY':
      return row.dirty;
    default:
      return true;
  }
}

/** Lỗi đầu tiên của các dòng chưa lưu, `null` nếu gửi được. */
export function validateCounts(rows: readonly CountRow[]): string | null {
  const bad = rows.find((r) => r.dirty && r.counted !== null && r.counted < 0);
  return bad ? `Số đếm của ${bad.line.productId} không được âm` : null;
}

/** Các dòng đã sửa (`countedQuantity` bỏ trống: xoá số đếm). */
export function countRequest(rows: readonly CountRow[]): CountRequest {
  const lines: CountLine[] = rows
    .filter((r) => r.dirty)
    .map((r) => {
      const line: CountLine = { productId: r.line.productId ?? '' };
      if (r.counted !== null) line.countedQuantity = r.counted;
      const reason = r.reason.trim();
      if (reason) line.reason = reason;
      return line;
    });
  return { lines };
}

/** "Đã đếm 3/10 sản phẩm · 2 dòng chưa lưu". */
export function summary(stocktake: StocktakeDto, rows: readonly CountRow[]): string {
  const dirty = dirtyCount(rows);
  return (
    `Đã đếm ${stocktake.countedCount}/${stocktake.lineCount} sản phẩm` +
    (dirty === 0 ? '' : ` · ${dirty} dòng chưa lưu`)
  );
}

// ---------------------------------------------------------------- cân bằng

/** Sản phẩm bị lệch mà chưa ghi nguyên nhân (phải ghi trước khi cân bằng). */
export function missingReasons(stocktake: StocktakeDto): string[] {
  return (stocktake.lines ?? [])
    .filter((l) => !!l.difference && (l.reason ?? '').trim() === '')
    .map((l) => l.productId ?? '');
}

/** Lí do chưa cân bằng được (câu như bản Swing), `null` nếu được. */
export function balanceProblem(stocktake: StocktakeDto): string | null {
  const missing = missingReasons(stocktake);
  if (missing.length > 0) {
    return (
      'Các sản phẩm bị lệch cần ghi nguyên nhân trước khi cân bằng: ' +
      missing.slice(0, 10).join(', ') +
      (missing.length > 10 ? '...' : '')
    );
  }
  if (stocktake.countedCount === 0) {
    return 'Chưa nhập số đếm cho sản phẩm nào';
  }
  return null;
}

/** Câu hỏi xác nhận cân bằng. */
export function balanceMessage(stocktake: StocktakeDto): string {
  return (
    `Đã đếm ${stocktake.countedCount}/${stocktake.lineCount} sản phẩm (sản phẩm chưa đếm giữ nguyên tồn).\n` +
    `Thừa ${stocktake.surplusQuantity} (${formatMoney(stocktake.surplusValue)}), thiếu ${stocktake.shortageQuantity} (${formatMoney(stocktake.shortageValue)}).\n\n` +
    'Điều chỉnh tồn kho theo số đếm? Không thể hoàn tác.'
  );
}

// ---------------------------------------------------------------- mở phiếu

/** Mã sản phẩm cách nhau bởi dấu phẩy, chấm phẩy, khoảng trắng hoặc xuống dòng; bỏ trùng, giữ thứ tự. */
export function parseIds(text: string | null | undefined): string[] {
  if (!text) {
    return [];
  }
  return [
    ...new Set(
      text
        .split(/[,;\s]+/)
        .map((s) => s.trim())
        .filter((s) => s !== ''),
    ),
  ];
}
