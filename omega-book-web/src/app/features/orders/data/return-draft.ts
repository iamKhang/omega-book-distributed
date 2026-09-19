import type {
  BankAccount,
  CartItem,
  ReturnLineRequest,
  ReturnQuoteRequest,
  ReturnRequest,
  ReturnType,
  ReturnableBillDto,
  ReturnableLineDto,
} from '../../../core/api/model';

export const REASON_MAX = 500;

/**
 * Đơn đổi trả đang lập trên máy (ReturnDraft của máy quầy, cùng quy tắc với bản Swing):
 * - mỗi dòng có "SL trả" trong khoảng 0..còn lại và "Nguyên vẹn" (nhập lại kho) trong khoảng 0..SL
 *   trả; phần còn lại là hàng lỗi. Tăng SL trả khi nguyên vẹn đang bằng SL trả cũ thì nguyên vẹn
 *   tăng theo (mặc định hàng còn tốt);
 * - dòng hàng khuyến mãi không đổi trả (`defectExchangeOnly`): chỉ đổi hàng lỗi lấy đúng sản phẩm
 *   đó, cùng số lượng; nguyên vẹn luôn 0, đơn tự chuyển sang "Đổi hàng" và tự thêm hàng đổi 1-1;
 * - đổi hàng: hàng khách nhận (mã sản phẩm → số lượng), cộng dồn khi thêm lại cùng mã; chuyển sang
 *   "Trả hàng" thì bỏ hết hàng đã chọn;
 * - tiền do máy chủ tính; tài khoản ngân hàng chỉ cần khi có tiền hoàn.
 */
export class ReturnDraft {
  readonly bill: ReturnableBillDto;
  private readonly quantities: number[];
  private readonly restocks: number[];
  private readonly chosen = new Map<string, number>();
  private requestedType: ReturnType = 'REFUND';

  constructor(bill: ReturnableBillDto) {
    this.bill = bill;
    const count = this.lines.length;
    this.quantities = new Array<number>(count).fill(0);
    this.restocks = new Array<number>(count).fill(0);
  }

  get lines(): ReturnableLineDto[] {
    return this.bill.lines ?? [];
  }

  /** Hoá đơn còn đổi trả được (trong hạn, còn hàng chưa đổi trả). */
  get editable(): boolean {
    return this.bill.returnable;
  }

  lineEditable(index: number): boolean {
    return this.editable && this.lines[index].remainingQuantity > 0;
  }

  quantity(index: number): number {
    return this.quantities[index];
  }

  restock(index: number): number {
    return this.restocks[index];
  }

  /** Số hàng lỗi của dòng (không nhập lại kho bán được). */
  damaged(index: number): number {
    return this.quantities[index] - this.restocks[index];
  }

  /**
   * Đặt "SL trả" (giữ trong 0..còn lại).
   *
   * @returns `true` nếu lần này làm đơn tự chuyển sang "Đổi hàng" (dòng hàng khuyến mãi chỉ đổi hàng lỗi)
   */
  setQuantity(index: number, value: number): boolean {
    if (!this.lineEditable(index)) {
      return false;
    }
    const hadSwaps = this.hasDefectSwaps();
    const line = this.lines[index];
    const previous = this.quantities[index];
    const quantity = clamp(value, 0, line.remainingQuantity);
    let restock = clamp(this.restocks[index], 0, quantity);
    if (quantity > previous && restock === Math.min(previous, quantity)) {
      restock = quantity;
    }
    if (line.defectExchangeOnly) {
      restock = 0; // chỉ đổi khi lỗi: hàng trả vào kho hàng lỗi
    }
    this.quantities[index] = quantity;
    this.restocks[index] = restock;
    if (!hadSwaps && this.hasDefectSwaps() && this.requestedType !== 'EXCHANGE') {
      this.requestedType = 'EXCHANGE';
      return true;
    }
    return false;
  }

  /** Đặt số còn nguyên vẹn (giữ trong 0..SL trả; dòng chỉ đổi hàng lỗi luôn 0). */
  setRestock(index: number, value: number): void {
    if (!this.lineEditable(index)) {
      return;
    }
    this.restocks[index] = this.lines[index].defectExchangeOnly
      ? 0
      : clamp(value, 0, this.quantities[index]);
  }

  /** Trả hết số còn lại của dòng (mặc định còn nguyên vẹn). */
  returnAll(index: number): boolean {
    return this.setQuantity(index, this.lines[index].remainingQuantity);
  }

  /** Hàng đổi 1-1 cho dòng hàng khuyến mãi bị lỗi: mã sản phẩm → số lượng (theo SL trả). */
  defectSwaps(): Map<string, number> {
    const swaps = new Map<string, number>();
    this.lines.forEach((line, i) => {
      if (line.defectExchangeOnly && this.quantities[i] > 0) {
        const id = line.productId ?? '';
        swaps.set(id, (swaps.get(id) ?? 0) + this.quantities[i]);
      }
    });
    return swaps;
  }

  hasDefectSwaps(): boolean {
    return this.lines.some((line, i) => line.defectExchangeOnly && this.quantities[i] > 0);
  }

  /** Loại đơn: có hàng đổi 1-1 thì luôn là "Đổi hàng". */
  get type(): ReturnType {
    return this.hasDefectSwaps() ? 'EXCHANGE' : this.requestedType;
  }

  /**
   * Chọn loại đơn. Chuyển sang "Trả hàng" thì bỏ hàng đổi đã chọn.
   *
   * @returns `false` nếu không chuyển được (đang có hàng đổi 1-1 cho hàng khuyến mãi lỗi)
   */
  setType(type: ReturnType): boolean {
    if (type === 'REFUND' && this.hasDefectSwaps()) {
      return false;
    }
    this.requestedType = type;
    if (type === 'REFUND') {
      this.chosen.clear();
    }
    return true;
  }

  /** Hàng khách chọn nhận thêm (không gồm hàng đổi 1-1). */
  exchange(): ReadonlyMap<string, number> {
    return this.chosen;
  }

  /** Lời nhắn nếu không thêm được sản phẩm đổi này, `null` nếu được. */
  exchangeProblem(productId: string): string | null {
    if (this.selectedLines().length === 0) {
      return 'Hãy chọn sản phẩm khách trả trước';
    }
    if (this.defectSwaps().has(productId)) {
      return `Sản phẩm ${productId} đang được đổi 1-1 cho hàng lỗi, số lượng theo "SL trả"`;
    }
    return null;
  }

  /** Hàng khách chọn nhận nếu thêm `quantity` sản phẩm `productId` (chưa đổi đơn). */
  withExchange(productId: string, quantity: number): Map<string, number> {
    const candidate = new Map(this.chosen);
    candidate.set(productId, (candidate.get(productId) ?? 0) + Math.max(1, quantity));
    return candidate;
  }

  /** Nhận hàng đổi đã được máy chủ tính giá được. */
  setExchange(items: ReadonlyMap<string, number>): void {
    this.chosen.clear();
    items.forEach((quantity, id) => this.chosen.set(id, quantity));
    if (items.size > 0) {
      this.requestedType = 'EXCHANGE';
    }
  }

  /** @returns `false` nếu là hàng đổi 1-1 (bỏ bằng cách đặt SL trả về 0) hoặc không có */
  removeExchange(productId: string): boolean {
    return this.chosen.delete(productId);
  }

  /** Hàng khách nhận: hàng đổi 1-1 cho hàng khuyến mãi lỗi, rồi hàng chọn thêm. */
  received(chosen: ReadonlyMap<string, number> = this.chosen): Map<string, number> {
    const all = this.defectSwaps();
    chosen.forEach((quantity, id) => all.set(id, (all.get(id) ?? 0) + quantity));
    return all;
  }

  selectedLines(): ReturnLineRequest[] {
    const selected: ReturnLineRequest[] = [];
    this.lines.forEach((line, i) => {
      if (this.quantities[i] > 0) {
        selected.push({
          productId: line.productId ?? '',
          quantity: this.quantities[i],
          restockQuantity: clamp(this.restocks[i], 0, this.quantities[i]),
        });
      }
    });
    return selected;
  }

  returnedCount(): number {
    return this.quantities.reduce((sum, q) => sum + q, 0);
  }

  /** Đã đủ thông tin để máy chủ tính tiền (có hàng trả; đổi hàng thì có hàng nhận). */
  quotable(): boolean {
    return this.quoteRequest() !== null;
  }

  /** Yêu cầu tính tiền theo đơn hiện tại (hoặc nếu hàng khách chọn nhận là `chosen`). */
  quoteRequest(chosen: ReadonlyMap<string, number> = this.chosen): ReturnQuoteRequest | null {
    const lines = this.selectedLines();
    if (!this.editable || lines.length === 0) {
      return null;
    }
    const type = this.type;
    const received = this.received(chosen);
    if (type === 'EXCHANGE' && received.size === 0) {
      return null;
    }
    return {
      orderId: this.bill.orderId ?? '',
      type,
      lines,
      exchangeItems: type === 'EXCHANGE' ? cartItems(received) : [],
    };
  }

  /** Yêu cầu tính tiền khi thêm hàng đổi (luôn là đơn đổi hàng). */
  exchangeQuoteRequest(chosen: ReadonlyMap<string, number>): ReturnQuoteRequest | null {
    const lines = this.selectedLines();
    if (!this.editable || lines.length === 0) {
      return null;
    }
    return {
      orderId: this.bill.orderId ?? '',
      type: 'EXCHANGE',
      lines,
      exchangeItems: cartItems(this.received(chosen)),
    };
  }

  /**
   * Đơn này trả hết những gì còn lại của hoá đơn (đơn trả hàng): khi được xác nhận, mã voucher của
   * hoá đơn được khôi phục nếu còn hạn và đợt chưa dừng (máy chủ quyết định).
   */
  returnsWholeBill(): boolean {
    if (this.type !== 'REFUND' || this.lines.length === 0) {
      return false;
    }
    return this.lines.every(
      (line, i) => line.returnedQuantity + this.quantities[i] >= line.purchasedQuantity,
    );
  }

  /** Lời nhắn nếu đơn chưa gửi được (thiếu hàng trả, thiếu hàng đổi), `null` nếu được. */
  problem(): string | null {
    if (this.selectedLines().length === 0) {
      return 'Chưa nhập số lượng sản phẩm khách trả';
    }
    if (this.type === 'EXCHANGE' && this.received().size === 0) {
      return 'Vui lòng chọn sản phẩm khách nhận khi đổi hàng';
    }
    return null;
  }

  /** Yêu cầu lập đơn; `bank` chỉ gửi khi có tiền hoàn. */
  request(reason: string, bank: BankAccount | null): ReturnRequest {
    const type = this.type;
    const request: ReturnRequest = {
      orderId: this.bill.orderId ?? '',
      type,
      reason: reason.trim(),
      lines: this.selectedLines(),
      exchangeItems: type === 'EXCHANGE' ? cartItems(this.received()) : [],
    };
    if (bank) {
      request.bankAccount = bank;
    }
    return request;
  }
}

/** Lí do: lời nhắn lỗi hoặc `null`. */
export function reasonProblem(reason: string | null | undefined): string | null {
  if (!reason || reason.trim() === '') {
    return 'Vui lòng nhập lí do đổi trả';
  }
  return reason.trim().length > REASON_MAX ? 'Lí do tối đa 500 kí tự' : null;
}

/** Tài khoản ngân hàng đã chuẩn hoá (số tài khoản bỏ khoảng trắng). */
export function bankAccount(
  bankName: string | null | undefined,
  accountNumber: string | null | undefined,
  accountHolder: string | null | undefined,
): BankAccount {
  return {
    bankName: (bankName ?? '').trim(),
    accountNumber: (accountNumber ?? '').replace(/\s/g, ''),
    accountHolder: (accountHolder ?? '').trim(),
  };
}

export type BankField = 'bankName' | 'accountNumber' | 'accountHolder';

/** Lỗi theo từng ô, rỗng nếu hợp lệ. */
export function bankProblems(bank: BankAccount): Partial<Record<BankField, string>> {
  const problems: Partial<Record<BankField, string>> = {};
  if (bank.bankName === '') {
    problems.bankName = 'Vui lòng nhập tên ngân hàng';
  } else if (bank.bankName.length > 100) {
    problems.bankName = 'Tên ngân hàng tối đa 100 kí tự';
  }
  if (bank.accountNumber === '') {
    problems.accountNumber = 'Vui lòng nhập số tài khoản';
  } else if (!/^\d{6,20}$/.test(bank.accountNumber)) {
    problems.accountNumber = 'Số tài khoản chỉ gồm 6-20 chữ số';
  }
  if (bank.accountHolder === '') {
    problems.accountHolder = 'Vui lòng nhập tên chủ tài khoản';
  } else if (bank.accountHolder.length > 100) {
    problems.accountHolder = 'Tên chủ tài khoản tối đa 100 kí tự';
  }
  return problems;
}

/** Hai yêu cầu tính tiền giống nhau (để biết số tiền đang hiện còn khớp lựa chọn không). */
export function sameQuote(a: ReturnQuoteRequest | null, b: ReturnQuoteRequest | null): boolean {
  return JSON.stringify(a) === JSON.stringify(b);
}

function cartItems(items: ReadonlyMap<string, number>): CartItem[] {
  return [...items].map(([productId, quantity]) => ({ productId, quantity }));
}

function clamp(value: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, Number.isFinite(value) ? Math.trunc(value) : min));
}
