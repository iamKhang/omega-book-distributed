import type { ReceiveTransferRequest, TransferDto, TransferLineDto } from '../../../core/api/model';

/** Một dòng đang nhận của phiếu chuyển: số thực nhận (`null`: ô trống) và ghi chú. */
export interface TransferReceiptLine {
  readonly line: TransferLineDto;
  readonly received: number | null;
  readonly note: string;
}

/**
 * Nhận hàng chuyển kho (TransfersView.receive của máy quầy): số thực nhận mặc định bằng số chuyển;
 * nhận thiếu thì cần ghi chú lí do; số thiếu không nhập kho nơi nhận. Hàm thuần.
 */
export function receiptLinesOf(transfer: TransferDto): TransferReceiptLine[] {
  return (transfer.lines ?? []).map((line) => ({ line, received: line.quantity, note: '' }));
}

export function shortageOf(line: TransferReceiptLine): number {
  return Math.max(0, line.line.quantity - (line.received ?? 0));
}

export function receivedTotal(lines: readonly TransferReceiptLine[]): number {
  return lines.reduce((sum, l) => sum + (l.received ?? 0), 0);
}

export function sentTotal(lines: readonly TransferReceiptLine[]): number {
  return lines.reduce((sum, l) => sum + l.line.quantity, 0);
}

export function shortageTotal(lines: readonly TransferReceiptLine[]): number {
  return lines.reduce((sum, l) => sum + shortageOf(l), 0);
}

/** Lỗi đầu tiên (`index` của dòng), `null` nếu gửi được. */
export function validateTransferReceipt(
  lines: readonly TransferReceiptLine[],
): { index: number; message: string } | null {
  for (let i = 0; i < lines.length; i++) {
    const l = lines[i];
    const id = l.line.productId ?? '';
    const received = l.received ?? 0;
    if (received < 0 || received > l.line.quantity) {
      return { index: i, message: `Số thực nhận của ${id} phải từ 0 đến ${l.line.quantity}` };
    }
    const short = l.line.quantity - received;
    if (short > 0 && l.note.trim() === '') {
      return { index: i, message: `${id} nhận thiếu ${short}, cần ghi chú lí do` };
    }
  }
  return null;
}

export function transferReceiptRequest(
  lines: readonly TransferReceiptLine[],
  note: string | null | undefined,
): ReceiveTransferRequest {
  const request: ReceiveTransferRequest = {
    lines: lines.map((l) => {
      const text = l.note.trim();
      return text === ''
        ? { productId: l.line.productId ?? '', receivedQuantity: l.received ?? 0 }
        : { productId: l.line.productId ?? '', receivedQuantity: l.received ?? 0, note: text };
    }),
  };
  const text = (note ?? '').trim();
  if (text) request.note = text;
  return request;
}
