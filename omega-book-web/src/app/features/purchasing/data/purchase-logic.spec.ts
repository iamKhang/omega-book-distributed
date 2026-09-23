import type { PurchaseOrderDto, SupplierBalanceDto, SupplierDto } from '../../../core/api/model';
import { LineDraft } from '../../../shared/utils/line-draft';
import {
  amountError,
  balanceState,
  missingReference,
  parseAmount,
  pastDue,
  suggested,
} from './payment-rules';
import {
  applyDefault,
  countText,
  orderRequest,
  rowOf,
  rowsOf,
  supplierChanged,
  terms,
} from './purchase-costs';
import {
  acceptedQuantity,
  acceptedValue,
  fill,
  leftAfter,
  receiptLines,
  receiptRequest,
  rejectedQuantity,
  validateReceipt,
} from './receipt-lines';

const kimDong: SupplierDto = {
  supplierId: 'NCC0001',
  name: 'Kim Đồng',
  defaultDiscount: 30,
  paymentTermDays: 30,
};
const nhaNam: SupplierDto = {
  supplierId: 'NCC0002',
  name: 'Nhã Nam',
  defaultDiscount: 25,
  paymentTermDays: 45,
};
const noDiscount: SupplierDto = {
  supplierId: 'NCC0003',
  name: 'X',
  defaultDiscount: 0,
  paymentTermDays: 15,
};

describe('PurchaseCosts', () => {
  it('sách theo chiết khấu mặc định của NCC, văn phòng phẩm theo giá vốn', () => {
    const draft = new LineDraft({ onAdded: (row) => applyDefault(row, kimDong) });
    draft.add({
      productId: 'B',
      name: 'Sách',
      kind: 'BOOK',
      price: 100000,
      quantity: 2,
      costPrice: 65000,
    });
    draft.add({
      productId: 'S',
      name: 'Bút',
      kind: 'STATIONERY',
      price: 20000,
      quantity: 10,
      costPrice: 12000,
    });
    expect(draft.rows()[0]).toMatchObject({ discount: 30, unitCost: null });
    expect(draft.rows()[1]).toMatchObject({ discount: null, unitCost: 12000 });
    expect(draft.total()).toBe(2 * 70000 + 10 * 12000);
    expect(countText(draft.rows())).toBe('2 SP · 12 cái');
    expect(orderRequest('NCC0001', '  ', draft.rows())).toEqual({
      supplierId: 'NCC0001',
      lines: [
        { productId: 'B', quantity: 2, discountPercent: 30 },
        { productId: 'S', quantity: 10, unitCost: 12000 },
      ],
    });
    expect(orderRequest('NCC0001', ' Giao sáng ', []).note).toBe('Giao sáng');
  });

  it('NCC không có chiết khấu: sách cũng theo giá vốn', () => {
    const draft = new LineDraft({ onAdded: (row) => applyDefault(row, noDiscount) });
    draft.add({
      productId: 'B',
      name: 'Sách',
      kind: 'BOOK',
      price: 100000,
      quantity: 1,
      costPrice: 65000,
    });
    expect(draft.rows()[0]).toMatchObject({ discount: null, unitCost: 65000 });
  });

  it('đổi NCC: chỉ dòng sách đang theo chiết khấu mặc định cũ chuyển sang chiết khấu mới', () => {
    const draft = new LineDraft();
    draft.add({ productId: 'B1', name: '1', kind: 'BOOK', price: 100, quantity: 1, discount: 30 });
    draft.add({ productId: 'B2', name: '2', kind: 'BOOK', price: 100, quantity: 1, discount: 10 });
    draft.add({
      productId: 'S',
      name: 'S',
      kind: 'STATIONERY',
      price: 100,
      quantity: 1,
      discount: 30,
    });
    draft.updateAll((row) => supplierChanged(row, kimDong, nhaNam));
    expect(draft.rows().map((r) => r.discount)).toEqual([25, 10, 30]);
    draft.updateAll((row) => supplierChanged(row, nhaNam, noDiscount));
    expect(draft.rows()[0].discount).toBe(25);
  });

  it('điều khoản, dòng của đơn nháp và gợi ý hàng sắp hết', () => {
    expect(terms(kimDong)).toBe('Chiết khấu sách 30% · nợ 30 ngày');
    expect(terms(noDiscount)).toBe('Không có chiết khấu mặc định · nợ 15 ngày');
    expect(terms(null)).toBe('');
    const order = {
      lines: [
        {
          productId: 'B',
          productName: 'Sách',
          kind: 'BOOK',
          price: 100,
          quantity: 2,
          discountPercent: 30,
          unitCost: 70,
          lineTotal: 140,
          receivedQuantity: 0,
          remainingQuantity: 2,
        },
        {
          productId: 'S',
          productName: 'Bút',
          kind: 'STATIONERY',
          price: 20,
          quantity: 1,
          unitCost: 12,
          lineTotal: 12,
          receivedQuantity: 0,
          remainingQuantity: 1,
        },
      ],
    } as PurchaseOrderDto;
    expect(rowsOf(order).map((r) => [r.discount, r.unitCost])).toEqual([
      [30, null],
      [null, 12],
    ]);
    expect(
      rowOf({
        productId: 'S',
        productName: 'Bút',
        kind: 'STATIONERY',
        price: 20,
        costPrice: 12,
        suggestedQuantity: 7,
        minQuantity: 5,
        onHand: 0,
        onOrder: 0,
      }),
    ).toMatchObject({ quantity: 7, costPrice: 12 });
  });
});

describe('ReceiptLines', () => {
  const order = {
    purchaseOrderId: 'PO1',
    lines: [
      {
        productId: 'A',
        quantity: 5,
        receivedQuantity: 2,
        remainingQuantity: 3,
        unitCost: 1000,
        price: 0,
        lineTotal: 0,
      },
      {
        productId: 'B',
        quantity: 2,
        receivedQuantity: 2,
        remainingQuantity: 0,
        unitCost: 500,
        price: 0,
        lineTotal: 0,
      },
      {
        productId: 'C',
        quantity: 4,
        receivedQuantity: 0,
        remainingQuantity: 4,
        unitCost: 200,
        price: 0,
        lineTotal: 0,
      },
    ],
  } as PurchaseOrderDto;

  it('chỉ dòng còn hàng chưa giao, mặc định nhận đủ số còn lại', () => {
    const lines = receiptLines(order);
    expect(lines.map((l) => [l.order.productId, l.accepted])).toEqual([
      ['A', 3],
      ['C', 4],
    ]);
    expect(acceptedValue(lines)).toBe(3 * 1000 + 4 * 200);
    expect(acceptedQuantity(fill(lines, false))).toBe(0);
    expect(leftAfter({ ...lines[0], accepted: 1 })).toBe(2);
  });

  it('kiểm tra như bản Swing', () => {
    const lines = receiptLines(order);
    expect(validateReceipt([{ ...lines[0], accepted: -1 }])?.message).toBe(
      'Số lượng của A không được âm',
    );
    expect(validateReceipt([{ ...lines[0], accepted: 4 }])?.message).toContain(
      'A chỉ còn 3 cái chưa giao',
    );
    expect(validateReceipt([{ ...lines[0], rejected: 1 }])).toEqual({
      index: 0,
      message: 'Ghi chú lí do hỏng/thiếu của A',
    });
    expect(validateReceipt(fill(lines, false))?.index).toBe(-1);
    expect(validateReceipt(lines)).toBeNull();
  });

  it('yêu cầu chỉ gồm dòng có số nhận hoặc hỏng, bỏ chữ trống', () => {
    const lines = receiptLines(order);
    const request = receiptRequest(
      'PO1',
      [
        { ...lines[0], accepted: 2, rejected: 1, note: ' Rách ' },
        { ...lines[1], accepted: 0 },
      ],
      ' HD-77 ',
      '',
    );
    expect(request).toEqual({
      purchaseOrderId: 'PO1',
      supplierDocument: 'HD-77',
      lines: [{ productId: 'A', acceptedQuantity: 2, rejectedQuantity: 1, note: 'Rách' }],
    });
    expect(rejectedQuantity([{ ...lines[0], rejected: 2 }])).toBe(2);
  });
});

describe('PaymentRules', () => {
  const balance = (balance: number, overdue: number): SupplierBalanceDto => ({
    supplierId: 'NCC0001',
    supplierName: 'Kim Đồng',
    balance,
    overdueAmount: overdue,
    paymentTermDays: 30,
  });

  it('gợi ý trả phần quá hạn, không thì trả hết', () => {
    expect(suggested(balance(500, 200))).toBe(200);
    expect(suggested(balance(500, 0))).toBe(500);
  });

  it('số tiền phải dương và không vượt số còn nợ', () => {
    expect(amountError(null, 100)).toBe('Số tiền phải lớn hơn 0');
    expect(amountError(0, 100)).toBe('Số tiền phải lớn hơn 0');
    expect(amountError(101, 100)).toContain('Số tiền vượt quá công nợ còn lại 100');
    expect(amountError(100, 100)).toBeNull();
  });

  it('đọc số tiền, tình trạng, hạn, mã giao dịch', () => {
    expect(parseAmount('1.250.000 ₫')).toBe(1250000);
    expect(parseAmount('abc')).toBeNull();
    expect(parseAmount('')).toBeNull();
    expect(balanceState(balance(500, 200))).toBe('Quá hạn');
    expect(balanceState(balance(500, 0))).toBe('Còn nợ');
    expect(balanceState(balance(0, 0))).toBe('Đã trả hết');
    expect(pastDue('2026-12-21', new Date(2026, 11, 22))).toBe(true);
    expect(pastDue('2026-12-22', new Date(2026, 11, 22))).toBe(false);
    expect(pastDue(undefined)).toBe(false);
    expect(missingReference('BANK_TRANSFER', ' ')).toBe(true);
    expect(missingReference('CASH', '')).toBe(false);
  });
});
