import type {
  GoodsReceiptRequest,
  PurchaseOrderDto,
  PurchaseOrderLineDto,
  ReceiptLineRequest,
} from '../../../core/api/model';

/** Một dòng đang nhận: số nhận đạt, hỏng/thiếu (`null`: ô trống), ghi chú. */
export interface ReceiptLine {
  readonly order: PurchaseOrderLineDto;
  readonly accepted: number | null;
  readonly rejected: number | null;
  readonly note: string;
}

/** Lỗi ở một dòng (`index` −1: lỗi chung). */
export interface LineProblem {
  readonly index: number;
  readonly message: string;
}

/**
 * Số nhận của một lần nhận hàng theo đơn (ReceiptLines của máy quầy, như ReceiveGoodsDialog của
 * Swing): mỗi dòng còn hàng chưa giao có số nhận đạt (mặc định = số còn lại, vào kho bán được), số
 * hỏng/thiếu (không nhập kho, bắt buộc ghi chú) và ghi chú. Hàm thuần.
 */
export function receiptLines(order: PurchaseOrderDto): ReceiptLine[] {
  return (order.lines ?? [])
    .filter((line) => line.remainingQuantity > 0)
    .map((line) => ({ order: line, accepted: line.remainingQuantity, rejected: 0, note: '' }));
}

/** "Nhận đủ tất cả" (`true`) hoặc "Xoá số nhận". */
export function fill(lines: readonly ReceiptLine[], all: boolean): ReceiptLine[] {
  return lines.map((line) => ({ ...line, accepted: all ? line.order.remainingQuantity : 0 }));
}

const value = (n: number | null) => n ?? 0;

/** Còn lại sau lần nhận này. */
export function leftAfter(line: ReceiptLine): number {
  return Math.max(0, line.order.remainingQuantity - value(line.accepted));
}

export function acceptedQuantity(lines: readonly ReceiptLine[]): number {
  return lines.reduce((sum, line) => sum + value(line.accepted), 0);
}

export function rejectedQuantity(lines: readonly ReceiptLine[]): number {
  return lines.reduce((sum, line) => sum + value(line.rejected), 0);
}

export function acceptedValue(lines: readonly ReceiptLine[]): number {
  return lines.reduce((sum, line) => sum + value(line.accepted) * line.order.unitCost, 0);
}

const noteOf = (line: ReceiptLine) => (line.note.trim() === '' ? null : line.note.trim());

/** Lỗi đầu tiên (câu chữ như bản Swing), `null` nếu gửi được. */
export function validateReceipt(lines: readonly ReceiptLine[]): LineProblem | null {
  let total = 0;
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const accepted = value(line.accepted);
    const rejected = value(line.rejected);
    const id = line.order.productId ?? '';
    if (accepted < 0 || rejected < 0) {
      return { index: i, message: `Số lượng của ${id} không được âm` };
    }
    if (accepted > line.order.remainingQuantity) {
      return {
        index: i,
        message: `${id} chỉ còn ${line.order.remainingQuantity} cái chưa giao, không nhận quá số đã đặt (hàng giao thừa cần lập đơn bổ sung)`,
      };
    }
    if (rejected > 0 && noteOf(line) === null) {
      return { index: i, message: `Ghi chú lí do hỏng/thiếu của ${id}` };
    }
    total += accepted;
  }
  if (total === 0) {
    return {
      index: -1,
      message: 'Chưa nhận được sản phẩm nào; nếu cả lô bị trả lại, không cần lập phiếu nhập',
    };
  }
  return null;
}

/** Yêu cầu gửi máy chủ (gọi sau {@link validateReceipt}); chỉ gồm dòng có số nhận hoặc hỏng. */
export function receiptRequest(
  purchaseOrderId: string,
  lines: readonly ReceiptLine[],
  supplierDocument: string | null | undefined,
  note: string | null | undefined,
): GoodsReceiptRequest {
  const requests: ReceiptLineRequest[] = [];
  for (const line of lines) {
    const accepted = value(line.accepted);
    const rejected = value(line.rejected);
    if (accepted > 0 || rejected > 0) {
      const request: ReceiptLineRequest = {
        productId: line.order.productId ?? '',
        acceptedQuantity: accepted,
        rejectedQuantity: rejected,
      };
      const text = noteOf(line);
      if (text !== null) request.note = text;
      requests.push(request);
    }
  }
  const result: GoodsReceiptRequest = { purchaseOrderId, lines: requests };
  const doc = (supplierDocument ?? '').trim();
  const text = (note ?? '').trim();
  if (doc) result.supplierDocument = doc;
  if (text) result.note = text;
  return result;
}
