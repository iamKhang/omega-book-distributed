import type { PurchaseOrderDto, StocktakeDto, TransferDto } from '../../core/api/model';
import {
  blankZero,
  movementLabel,
  movementTone,
  orDash,
  orderStatusLabel,
  orderTone,
  purchaseOrderSteps,
  signed,
  signedClass,
  stocktakeSteps,
  transferSteps,
} from './stock-text';
import { docParams, NO_DOC_FILTERS } from './doc-query';

const order = (status: PurchaseOrderDto['status'], extra: Partial<PurchaseOrderDto> = {}) =>
  ({
    status,
    total: 0,
    receivedValue: 0,
    createdAt: '2026-12-01T08:00:00',
    ...extra,
  }) as PurchaseOrderDto;

describe('stock-text', () => {
  it('tên và màu theo enum của máy quầy', () => {
    expect(orderStatusLabel('RECEIVING')).toBe('Đang nhận');
    expect(orderTone('RECEIVING')).toBe('warn');
    expect(orderTone('CLOSED')).toBeUndefined();
    expect(orderTone('DRAFT')).toBe('secondary');
    expect(movementLabel('TRANSFER_CANCEL')).toBe('Huỷ chuyển kho');
    expect(movementTone('WRITE_OFF')).toBe('danger');
    expect(movementTone('PURCHASE_RECEIPT')).toBe('success');
    expect(movementTone('STOCKTAKE')).toBe('info');
  });

  it('số có dấu, trống khi 0, gạch khi trống', () => {
    expect(signed(3)).toBe('+3');
    expect(signed(-1200)).toBe('−1.200');
    expect(signed(0)).toBe('0');
    expect(signed(null)).toBe('');
    expect(signedClass(2)).toBe('ob-qty-in');
    expect(signedClass(-2)).toBe('ob-qty-out');
    expect(signedClass(0)).toBe('');
    expect(blankZero(0)).toBe('');
    expect(blankZero(5)).toBe('5');
    expect(orDash('  ')).toBe('—');
    expect(orDash('x')).toBe('x');
  });

  it('dòng trạng thái đơn đặt hàng theo từng trạng thái', () => {
    expect(purchaseOrderSteps(order('DRAFT')).map((s) => s.state)).toEqual([
      'active',
      'pending',
      'pending',
      'pending',
    ]);
    const receiving = purchaseOrderSteps(
      order('RECEIVING', { lastReceivedAt: '2026-12-03T09:00:00' }),
    );
    expect(receiving[2]).toEqual({
      label: 'Nhận một phần',
      at: '2026-12-03T09:00:00',
      state: 'active',
    });
    const cancelled = purchaseOrderSteps(order('CANCELLED'));
    expect(cancelled.map((s) => s.label)).toEqual(['Nháp', 'Đã huỷ']);
    expect(cancelled[1].state).toBe('stopped');
    expect(purchaseOrderSteps(order('CLOSED')).at(-1)?.state).toBe('closed');
  });

  it('dòng trạng thái phiếu chuyển và phiếu kiểm kê', () => {
    expect(transferSteps({ status: 'IN_TRANSIT' } as TransferDto).map((s) => s.state)).toEqual([
      'done',
      'active',
      'pending',
    ]);
    expect(transferSteps({ status: 'CANCELLED' } as TransferDto).map((s) => s.label)).toEqual([
      'Xuất kho',
      'Đã huỷ',
    ]);
    expect(stocktakeSteps({ status: 'BALANCED' } as StocktakeDto).map((s) => s.label)).toEqual([
      'Mở phiếu',
      'Đếm xong',
      'Đã cân bằng',
    ]);
  });

  it('tham số tìm chứng từ: bỏ trường trống', () => {
    expect(docParams('  ', NO_DOC_FILTERS, 0, 50)).toEqual({ page: 0, size: 50 });
    expect(
      docParams(
        ' PO1 ',
        { ...NO_DOC_FILTERS, status: 'ORDERED', storeId: 'ST001', from: '2026-12-01' },
        1,
        20,
      ),
    ).toEqual({
      q: 'PO1',
      status: 'ORDERED',
      storeId: 'ST001',
      from: '2026-12-01',
      page: 1,
      size: 20,
    });
  });
});
