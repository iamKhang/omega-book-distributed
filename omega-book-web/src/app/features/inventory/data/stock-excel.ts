import type {
  StockBucket,
  StockLevelDto,
  StockMovementDto,
  StockSummaryDto,
  TableExportRequest,
} from '../../../core/api/model';
import { formatDate } from '../../../shared/pipes/format';
import { PRODUCT_KINDS, labelOf } from '../../../shared/utils/catalog-labels';
import { bucketLabel, movementLabel } from '../../../shared/utils/stock-text';

/**
 * Bảng Excel của màn hình Kho (StockLevelsView.excelTable, StockCardView của máy quầy): cùng tiêu đề,
 * cột và tên file; máy chủ dựng file theo mẫu chung (`/api/exports/table`).
 */
const MONEY = 'MONEY' as const;
const INTEGER = 'INTEGER' as const;

/** "Cần nhập" (tồn bán được + đang về không quá tồn tối thiểu), "Đủ hàng", "Không theo dõi". */
export function levelState(level: StockLevelDto): string {
  if (level.low) {
    return 'Cần nhập';
  }
  return level.minQuantity > 0 ? 'Đủ hàng' : 'Không theo dõi';
}

export function levelTone(state: string): 'danger' | 'success' | 'secondary' {
  return state === 'Cần nhập' ? 'danger' : state === 'Đủ hàng' ? 'success' : 'secondary';
}

export function stockLevelTable(
  storeName: string,
  levels: readonly StockLevelDto[],
): TableExportRequest {
  return {
    title: 'Tồn kho cửa hàng ' + storeName,
    fileName: 'TonKho.xlsx',
    columns: [
      { name: 'Mã sản phẩm' },
      { name: 'Tên sản phẩm' },
      { name: 'Loại' },
      { name: 'Giá bán', format: MONEY },
      { name: 'Giá vốn', format: MONEY },
      { name: 'Tồn bán được', format: INTEGER },
      { name: 'Hàng lỗi', format: INTEGER },
      { name: 'Tồn tối thiểu', format: INTEGER },
      { name: 'Đang về', format: INTEGER },
      { name: 'Giá trị tồn', format: MONEY },
      { name: 'Ghi chú' },
    ],
    rows: levels.map((l) => [
      l.productId,
      l.productName,
      labelOf(PRODUCT_KINDS, l.kind),
      l.price,
      l.costPrice,
      l.onHand,
      l.damaged,
      l.minQuantity,
      l.onOrder,
      l.costPrice * l.onHand,
      l.low ? 'Cần nhập' : '',
    ]),
  };
}

export function movementTable(
  movements: readonly StockMovementDto[],
  storeName: (storeId: string | undefined) => string,
): TableExportRequest {
  return {
    title: 'Thẻ kho',
    fileName: 'TheKho.xlsx',
    columns: [
      { name: 'Thời gian', format: 'DATE_TIME' },
      { name: 'Cửa hàng' },
      { name: 'Mã sản phẩm' },
      { name: 'Tên sản phẩm' },
      { name: 'Nghiệp vụ' },
      { name: 'Kho' },
      { name: 'Nhập/xuất', format: INTEGER },
      { name: 'Tồn sau', format: INTEGER },
      { name: 'Giá vốn', format: MONEY },
      { name: 'Chứng từ' },
      { name: 'Nhân viên' },
      { name: 'Ghi chú' },
    ],
    rows: movements.map((m) => [
      m.createdAt ?? null,
      storeName(m.storeId),
      m.productId,
      m.productName,
      movementLabel(m.type),
      bucketLabel(m.bucket),
      m.quantity,
      m.balanceAfter,
      m.unitCost,
      m.referenceId ?? null,
      m.employeeName ?? null,
      m.note ?? null,
    ]),
  };
}

export function summaryTable(
  storeName: string,
  bucket: StockBucket,
  from: string,
  to: string,
  rows: readonly StockSummaryDto[],
): TableExportRequest {
  return {
    title: `Nhập - xuất - tồn ${storeName} từ ${formatDate(from, 'date')} đến ${formatDate(to, 'date')} (${bucketLabel(bucket)})`,
    fileName: 'NhapXuatTon.xlsx',
    columns: [
      { name: 'Mã sản phẩm' },
      { name: 'Tên sản phẩm' },
      { name: 'Tồn đầu kỳ', format: INTEGER },
      { name: 'Nhập trong kỳ', format: INTEGER },
      { name: 'Xuất trong kỳ', format: INTEGER },
      { name: 'Tồn cuối kỳ', format: INTEGER },
      { name: 'Giá vốn', format: MONEY },
      { name: 'Giá trị tồn cuối', format: MONEY },
    ],
    rows: rows.map((r) => [
      r.productId,
      r.productName,
      r.opening,
      r.received,
      r.issued,
      r.closing,
      r.costPrice,
      r.closingValue,
    ]),
  };
}

/** Tổng của báo cáo nhập – xuất – tồn. */
export function summaryTotals(rows: readonly StockSummaryDto[]): {
  products: number;
  received: number;
  issued: number;
  closing: number;
  value: number;
} {
  return rows.reduce(
    (t, r) => ({
      products: t.products + 1,
      received: t.received + r.received,
      issued: t.issued + r.issued,
      closing: t.closing + r.closing,
      value: t.value + r.closingValue,
    }),
    { products: 0, received: 0, issued: 0, closing: 0, value: 0 },
  );
}
