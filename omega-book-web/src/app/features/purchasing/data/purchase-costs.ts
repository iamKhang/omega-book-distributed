import type {
  PurchaseOrderDto,
  PurchaseOrderLineRequest,
  PurchaseOrderRequest,
  ReorderSuggestionDto,
  SupplierDto,
} from '../../../core/api/model';
import { formatNumber } from '../../../shared/pipes/format';
import { LineRow, NewLine } from '../../../shared/utils/line-draft';

/**
 * Giá nhập của đơn đặt hàng (PurchaseCosts của máy quầy, như PurchaseOrderEditor của Swing): sách
 * theo chiết khấu mặc định của nhà cung cấp trên giá bìa, văn phòng phẩm (hoặc nhà cung cấp không có
 * chiết khấu) theo giá vốn hiện tại; người lập sửa được từng dòng. Máy chủ tính lại khi lưu.
 */

/** Giá mặc định cho dòng vừa thêm. */
export function applyDefault(row: LineRow, supplier: SupplierDto | null): Partial<LineRow> {
  if (row.kind === 'BOOK' && supplier && supplier.defaultDiscount > 0) {
    return { discount: supplier.defaultDiscount, unitCost: null };
  }
  if (row.costPrice > 0) {
    return { unitCost: row.costPrice, discount: null };
  }
  return {};
}

/** Đổi nhà cung cấp: dòng sách đang theo chiết khấu mặc định cũ chuyển sang chiết khấu của NCC mới. */
export function supplierChanged(
  row: LineRow,
  previous: SupplierDto | null,
  next: SupplierDto | null,
): LineRow {
  if (
    !previous ||
    !next ||
    previous.defaultDiscount <= 0 ||
    next.defaultDiscount <= 0 ||
    row.kind !== 'BOOK' ||
    row.discount === null ||
    row.discount !== previous.defaultDiscount
  ) {
    return row;
  }
  return { ...row, discount: next.defaultDiscount, unitCost: null };
}

/** "Chiết khấu sách 30% · nợ 45 ngày". */
export function terms(supplier: SupplierDto | null): string {
  if (!supplier) {
    return '';
  }
  const discount =
    supplier.defaultDiscount > 0
      ? `Chiết khấu sách ${formatNumber(supplier.defaultDiscount)}%`
      : 'Không có chiết khấu mặc định';
  return `${discount} · nợ ${supplier.paymentTermDays} ngày`;
}

/** Dòng của đơn nháp đang sửa. */
export function rowsOf(order: PurchaseOrderDto): NewLine[] {
  return (order.lines ?? []).map((line) => ({
    productId: line.productId ?? '',
    name: line.productName ?? '',
    kind: line.kind ?? null,
    price: line.price,
    quantity: line.quantity,
    discount: line.discountPercent ?? null,
    unitCost:
      line.discountPercent !== undefined && line.discountPercent !== null ? null : line.unitCost,
  }));
}

/** Dòng từ gợi ý hàng sắp hết (số lượng gợi ý, giá vốn để tính giá nhập văn phòng phẩm). */
export function rowOf(suggestion: ReorderSuggestionDto): NewLine {
  return {
    productId: suggestion.productId ?? '',
    name: suggestion.productName ?? '',
    kind: suggestion.kind ?? null,
    price: suggestion.price,
    quantity: suggestion.suggestedQuantity,
    costPrice: suggestion.costPrice,
  };
}

export function orderRequest(
  supplierId: string,
  note: string | null | undefined,
  rows: readonly LineRow[],
): PurchaseOrderRequest {
  const lines: PurchaseOrderLineRequest[] = rows.map((row) => {
    const line: PurchaseOrderLineRequest = { productId: row.productId, quantity: row.quantity };
    if (row.discount !== null) {
      line.discountPercent = row.discount;
    } else if (row.unitCost !== null) {
      line.unitCost = row.unitCost;
    }
    return line;
  });
  const text = (note ?? '').trim();
  return text === '' ? { supplierId, lines } : { supplierId, note: text, lines };
}

/** "3 SP · 12 cái". */
export function countText(rows: readonly LineRow[]): string {
  const quantity = rows.reduce((sum, row) => sum + row.quantity, 0);
  return `${rows.length} SP · ${formatNumber(quantity)} cái`;
}
