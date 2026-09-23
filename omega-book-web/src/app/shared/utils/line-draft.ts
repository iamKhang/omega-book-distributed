import { computed, signal } from '@angular/core';

import type { ProductDto, ProductKind, StockBucket, StockLineRequest } from '../../core/api/model';
import { formatMoney, formatNumber } from '../pipes/format';

/**
 * Một dòng sản phẩm của chứng từ đang lập (LineEditor.Row của máy quầy). Giá nhập: theo chiết khấu
 * nếu có, nếu không là đơn giá nhập tay.
 */
export interface LineRow {
  /** Khoá của dòng trong bảng (không gửi máy chủ). */
  readonly key: number;
  readonly productId: string;
  readonly name: string;
  readonly kind: ProductKind | null;
  /** Giá bìa / giá bán. */
  readonly price: number;
  readonly quantity: number;
  readonly bucket: StockBucket;
  /** Chiết khấu % trên giá bìa (0–100), `null` khi dùng đơn giá nhập tay. */
  readonly discount: number | null;
  /** Đơn giá nhập tay, `null` khi dùng chiết khấu. */
  readonly unitCost: number | null;
  /** Giá vốn hiện tại của sản phẩm (gợi ý giá nhập văn phòng phẩm). */
  readonly costPrice: number;
}

export type NewLine = Omit<LineRow, 'key' | 'bucket' | 'discount' | 'unitCost' | 'costPrice'> &
  Partial<Pick<LineRow, 'bucket' | 'discount' | 'unitCost' | 'costPrice'>>;

/** Giá nhập dự kiến (máy chủ tính lại khi lưu): giá bìa × (100 − CK)%, làm tròn tới đồng. */
export function effectiveCost(
  row: Pick<LineRow, 'price' | 'discount' | 'unitCost'>,
): number | null {
  if (row.discount !== null) {
    // như BigDecimal.setScale(0, HALF_UP) của máy quầy; toFixed bỏ sai số dấu phẩy động
    return Math.round(Number(((row.price * (100 - row.discount)) / 100).toFixed(6)));
  }
  return row.unitCost;
}

/** Thành tiền dự kiến của dòng, `null` khi chưa có giá nhập. */
export function lineAmount(row: LineRow): number | null {
  const cost = effectiveCost(row);
  return cost === null ? null : cost * row.quantity;
}

/** Dòng hàng gửi máy chủ của phiếu trả hàng NCC, chuyển kho, xuất huỷ (StockRequests.lines). */
export function stockLines(rows: readonly LineRow[], withBucket: boolean): StockLineRequest[] {
  return rows.map((row) =>
    withBucket
      ? { productId: row.productId, quantity: row.quantity, bucket: row.bucket }
      : { productId: row.productId, quantity: row.quantity },
  );
}

/**
 * Các dòng của chứng từ đang lập (phần dữ liệu của LineEditor máy quầy): thêm sản phẩm theo mã
 * (trùng sản phẩm và loại hàng thì cộng dồn), sửa số lượng, loại hàng, chiết khấu, giá nhập; bỏ dòng.
 */
export class LineDraft {
  readonly rows = signal<readonly LineRow[]>([]);
  /** Dòng đang chọn (khoá), `null` nếu chưa chọn. */
  readonly selected = signal<number | null>(null);
  readonly quantity = computed(() => this.rows().reduce((sum, row) => sum + row.quantity, 0));
  readonly total = computed(() =>
    this.rows().reduce((sum, row) => sum + (lineAmount(row) ?? 0), 0),
  );

  private next = 1;
  private readonly defaultBucket: StockBucket;
  private readonly onAdded: ((row: LineRow) => Partial<LineRow>) | null;

  /**
   * @param defaultBucket loại hàng của dòng thêm bằng mã (xuất huỷ: hàng lỗi)
   * @param onAdded       sửa dòng vừa thêm mới (ví dụ chiết khấu mặc định của nhà cung cấp)
   */
  constructor(
    options: {
      defaultBucket?: StockBucket;
      onAdded?: (row: LineRow) => Partial<LineRow>;
    } = {},
  ) {
    this.defaultBucket = options.defaultBucket ?? 'SELLABLE';
    this.onAdded = options.onAdded ?? null;
  }

  /** Thêm dòng (hoặc cộng dồn số lượng nếu sản phẩm và loại hàng đã có). Trả về dòng được chọn. */
  add(line: NewLine): LineRow {
    const bucket = line.bucket ?? 'SELLABLE';
    const existing = this.rows().find((r) => r.productId === line.productId && r.bucket === bucket);
    if (existing) {
      const merged = { ...existing, quantity: existing.quantity + line.quantity };
      this.replace(merged);
      this.selected.set(existing.key);
      return merged;
    }
    let row: LineRow = {
      key: this.next++,
      productId: line.productId,
      name: line.name,
      kind: line.kind,
      price: line.price,
      quantity: line.quantity,
      bucket,
      discount: line.discount ?? null,
      unitCost: line.discount != null ? null : (line.unitCost ?? null),
      costPrice: line.costPrice ?? 0,
    };
    if (this.onAdded) {
      row = { ...row, ...this.onAdded(row) };
    }
    this.rows.update((rows) => [...rows, row]);
    this.selected.set(row.key);
    return row;
  }

  /** Thêm sản phẩm máy chủ vừa tra theo mã (loại hàng mặc định của bảng). */
  addProduct(product: ProductDto, quantity = 1): LineRow {
    return this.add({
      productId: product.productId ?? '',
      name: product.name ?? '',
      kind: product.kind ?? null,
      price: product.price ?? 0,
      quantity,
      bucket: this.defaultBucket,
      costPrice: product.costPrice ?? 0,
    });
  }

  /** Thay toàn bộ dòng (sửa đơn nháp). */
  setAll(lines: readonly NewLine[]): void {
    this.rows.set([]);
    this.selected.set(null);
    for (const line of lines) {
      this.rows.update((rows) => [
        ...rows,
        {
          key: this.next++,
          productId: line.productId,
          name: line.name,
          kind: line.kind,
          price: line.price,
          quantity: line.quantity,
          bucket: line.bucket ?? 'SELLABLE',
          discount: line.discount ?? null,
          unitCost: line.discount != null ? null : (line.unitCost ?? null),
          costPrice: line.costPrice ?? 0,
        },
      ]);
    }
  }

  clear(): void {
    this.rows.set([]);
    this.selected.set(null);
  }

  remove(key: number | null = this.selected()): void {
    if (key === null) {
      return;
    }
    const rows = this.rows();
    const index = rows.findIndex((r) => r.key === key);
    if (index < 0) {
      return;
    }
    const rest = rows.filter((r) => r.key !== key);
    this.rows.set(rest);
    // chọn dòng kế tiếp để bấm Delete liên tiếp
    const next = rest[Math.min(index, rest.length - 1)];
    this.selected.set(next ? next.key : null);
  }

  setQuantity(key: number, quantity: number): void {
    this.patch(key, { quantity });
  }

  setBucket(key: number, bucket: StockBucket): void {
    this.patch(key, { bucket });
  }

  /** Chiết khấu % (0–100; trống: bỏ chiết khấu); đặt chiết khấu thì bỏ đơn giá nhập tay. */
  setDiscount(key: number, discount: number | null): boolean {
    if (discount !== null && (discount < 0 || discount > 100)) {
      return false;
    }
    this.patch(key, discount === null ? { discount: null } : { discount, unitCost: null });
    return true;
  }

  /** Đơn giá nhập tay (≥ 0; trống: bỏ giá tay, chiết khấu giữ nguyên); đặt giá nhập thì bỏ chiết khấu. */
  setUnitCost(key: number, unitCost: number | null): boolean {
    if (unitCost !== null && unitCost < 0) {
      return false;
    }
    this.patch(key, unitCost === null ? { unitCost: null } : { unitCost, discount: null });
    return true;
  }

  /** Sửa mọi dòng (đổi nhà cung cấp thì áp lại chiết khấu mặc định). */
  updateAll(change: (row: LineRow) => LineRow): void {
    this.rows.update((rows) => rows.map(change));
  }

  contains(productId: string): boolean {
    return this.rows().some((r) => r.productId === productId);
  }

  /** Lỗi đầu tiên để báo; `null` nếu mọi dòng hợp lệ (LineEditor.validateRows). */
  validate(): string | null {
    const rows = this.rows();
    if (rows.length === 0) {
      return 'Chưa có sản phẩm nào';
    }
    const bad = rows.find((r) => r.quantity <= 0);
    return bad ? `Số lượng của ${bad.productId} phải lớn hơn 0` : null;
  }

  /** "2 sản phẩm, 5 cái" hoặc "Tổng tiền dự kiến: 120.000 ₫" (bảng đơn đặt hàng). */
  totalText(purchaseCost: boolean): string {
    const rows = this.rows();
    if (purchaseCost) {
      return 'Tổng tiền dự kiến: ' + formatMoney(this.total());
    }
    return rows.length === 0 ? '' : `${rows.length} sản phẩm, ${formatNumber(this.quantity())} cái`;
  }

  private patch(key: number, change: Partial<LineRow>): void {
    this.rows.update((rows) => rows.map((r) => (r.key === key ? { ...r, ...change } : r)));
  }

  private replace(row: LineRow): void {
    this.rows.update((rows) => rows.map((r) => (r.key === row.key ? row : r)));
  }
}
