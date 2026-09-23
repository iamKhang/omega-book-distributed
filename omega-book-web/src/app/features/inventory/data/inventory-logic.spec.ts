import type { StocktakeDto, TransferDto } from '../../../core/api/model';
import {
  balanceMessage,
  balanceProblem,
  countRequest,
  dirtyCount,
  find,
  increment,
  parseIds,
  rowsOf,
  setCounted,
  setReason,
  summary,
  validateCounts,
  visible,
} from './count-sheet';
import { levelState, stockLevelTable, summaryTotals } from './stock-excel';
import { ALL_STORES, movementParams, rangeError } from './stock-card.store';
import { levelParams, minError } from './stock-levels.store';
import {
  receiptLinesOf,
  shortageTotal,
  transferReceiptRequest,
  validateTransferReceipt,
} from './transfer-receipt';

const stocktake = (extra: Partial<StocktakeDto> = {}): StocktakeDto =>
  ({
    stocktakeId: 'KK1',
    countedCount: 1,
    lineCount: 2,
    surplusQuantity: 0,
    surplusValue: 0,
    shortageQuantity: 1,
    shortageValue: 20000,
    lines: [
      {
        productId: 'SP11020003',
        productName: 'A',
        costPrice: 20000,
        systemQuantity: 3,
        countedQuantity: 2,
        difference: -1,
        differenceValue: -20000,
      },
      { productId: 'SP11020002', productName: 'B', costPrice: 32000, differenceValue: 0 },
    ],
    ...extra,
  }) as StocktakeDto;

describe('CountSheet', () => {
  it('đếm nhanh +1 theo mã (không phân biệt hoa thường), dòng sửa thành chưa lưu', () => {
    let rows = rowsOf(stocktake());
    const index = find(rows, ' sp11020002 ');
    expect(index).toBe(1);
    rows = increment(rows, index);
    rows = increment(rows, index);
    expect(rows[1]).toMatchObject({ counted: 2, dirty: true });
    expect(find(rows, 'SP99')).toBe(-1);
    expect(dirtyCount(rows)).toBe(1);
    expect(summary(stocktake(), rows)).toBe('Đã đếm 1/2 sản phẩm · 1 dòng chưa lưu');
  });

  it('lọc dòng, kiểm tra số âm, yêu cầu chỉ gồm dòng đã sửa', () => {
    let rows = rowsOf(stocktake());
    expect(visible(rows[0], 'VARIANCE')).toBe(true);
    expect(visible(rows[1], 'UNCOUNTED')).toBe(true);
    rows = setReason(rows, 0, ' Mất 1 cuốn ');
    rows = setCounted(rows, 1, -1);
    expect(visible(rows[0], 'VARIANCE')).toBe(false);
    expect(visible(rows[0], 'DIRTY')).toBe(true);
    expect(validateCounts(rows)).toBe('Số đếm của SP11020002 không được âm');
    rows = setCounted(rows, 1, null);
    expect(validateCounts(rows)).toBeNull();
    expect(countRequest(rows)).toEqual({
      lines: [
        { productId: 'SP11020003', countedQuantity: 2, reason: 'Mất 1 cuốn' },
        { productId: 'SP11020002' },
      ],
    });
  });

  it('cân bằng: cần nguyên nhân cho dòng lệch và ít nhất một số đếm', () => {
    expect(balanceProblem(stocktake())).toBe(
      'Các sản phẩm bị lệch cần ghi nguyên nhân trước khi cân bằng: SP11020003',
    );
    const ok = stocktake();
    ok.lines![0].reason = 'Mất';
    expect(balanceProblem(ok)).toBeNull();
    expect(balanceProblem(stocktake({ countedCount: 0, lines: [] }))).toBe(
      'Chưa nhập số đếm cho sản phẩm nào',
    );
    expect(balanceMessage(ok).replace(/\u00a0/g, ' ')).toContain(
      'Thừa 0 (0 ₫), thiếu 1 (20.000 ₫)',
    );
  });

  it('mã sản phẩm của phiếu mở theo danh sách', () => {
    expect(parseIds(' SP1, SP2;SP1\nSP3  ')).toEqual(['SP1', 'SP2', 'SP3']);
    expect(parseIds('')).toEqual([]);
  });
});

describe('Nhận chuyển kho', () => {
  const transfer = {
    lines: [
      { productId: 'A', quantity: 3 },
      { productId: 'B', quantity: 1 },
    ],
  } as TransferDto;

  it('mặc định nhận đủ; thiếu thì cần ghi chú; không quá số chuyển', () => {
    const lines = receiptLinesOf(transfer);
    expect(validateTransferReceipt(lines)).toBeNull();
    const short = [{ ...lines[0], received: 2 }, lines[1]];
    expect(shortageTotal(short)).toBe(1);
    expect(validateTransferReceipt(short)).toEqual({
      index: 0,
      message: 'A nhận thiếu 1, cần ghi chú lí do',
    });
    expect(validateTransferReceipt([{ ...lines[0], received: 4 }])?.message).toBe(
      'Số thực nhận của A phải từ 0 đến 3',
    );
    expect(transferReceiptRequest([{ ...short[0], note: ' Rách ' }, short[1]], ' ok ')).toEqual({
      note: 'ok',
      lines: [
        { productId: 'A', receivedQuantity: 2, note: 'Rách' },
        { productId: 'B', receivedQuantity: 1 },
      ],
    });
  });
});

describe('Tồn kho, thẻ kho', () => {
  it('tồn tối thiểu là số nguyên 0–100.000', () => {
    expect(minError('')).toBe('Vui lòng nhập Tồn tối thiểu');
    expect(minError('1,5')).toBe('Tồn tối thiểu phải là số nguyên');
    expect(minError('100001')).toBe('Tồn tối thiểu từ 0 đến 100.000');
    expect(minError(' 20 ')).toBeNull();
  });

  it('tham số tồn kho, thẻ kho ("Tất cả cửa hàng" bỏ storeId)', () => {
    expect(levelParams('bút', { storeId: 'ST001', kind: null, lowOnly: true }, 0, 50)).toEqual({
      storeId: 'ST001',
      q: 'bút',
      lowOnly: true,
      page: 0,
      size: 50,
    });
    const filters = {
      storeId: null,
      type: null,
      bucket: null,
      referenceId: 'PN1',
      from: null,
      to: null,
    };
    expect(movementParams('SP1', filters, 'ST002', 0, 50)).toEqual({
      storeId: 'ST002',
      productId: 'SP1',
      referenceId: 'PN1',
      page: 0,
      size: 50,
    });
    expect(
      movementParams(null, { ...filters, storeId: ALL_STORES }, 'ST002', 0, 50).storeId,
    ).toBeUndefined();
  });

  it('khoảng ngày báo cáo, tình trạng và Excel tồn kho', () => {
    expect(rangeError(null, '2026-12-01')).toBe('Chọn khoảng ngày báo cáo');
    expect(rangeError('2026-12-02', '2026-12-01')).toBe(
      'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc',
    );
    expect(rangeError('2026-12-01', '2026-12-01')).toBeNull();
    const level = {
      productId: 'P',
      productName: 'N',
      kind: 'BOOK',
      price: 10,
      costPrice: 6,
      onHand: 3,
      damaged: 0,
      minQuantity: 5,
      onOrder: 0,
      low: true,
    } as const;
    expect(levelState(level)).toBe('Cần nhập');
    expect(levelState({ ...level, low: false, minQuantity: 0 })).toBe('Không theo dõi');
    const table = stockLevelTable('OmegaBook Nguyễn Văn Bảo', [level]);
    expect(table.title).toBe('Tồn kho cửa hàng OmegaBook Nguyễn Văn Bảo');
    expect(table.fileName).toBe('TonKho.xlsx');
    expect(table.rows[0]).toEqual(['P', 'N', 'Sách', 10, 6, 3, 0, 5, 0, 18, 'Cần nhập']);
    expect(
      summaryTotals([
        { opening: 1, received: 2, issued: 1, closing: 2, costPrice: 5, closingValue: 10 },
      ]),
    ).toEqual({ products: 1, received: 2, issued: 1, closing: 2, value: 10 });
  });
});
