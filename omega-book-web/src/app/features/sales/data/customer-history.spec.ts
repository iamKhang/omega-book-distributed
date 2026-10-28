import type { CustomerPurchaseSummaryDto } from '../../../core/api/model';
import {
  billState,
  historyParams,
  historyTiles,
  itemsText,
  productDetail,
  productShare,
  rangeCaption,
  sinceText,
} from './customer-history';

const nb = (text: string) => text.replace(/\u00a0/g, ' ');

const summary = (patch: Partial<CustomerPurchaseSummaryDto> = {}): CustomerPurchaseSummaryDto => ({
  customerId: 'KH199200001',
  billCount: 3,
  totalSpent: 450_000,
  averageBill: 150_000,
  itemCount: 7,
  firstPurchaseAt: '2026-11-02T09:15:00',
  lastPurchaseAt: '2026-12-20T18:30:00',
  returnCount: 0,
  pendingReturnCount: 0,
  refunded: 0,
  netSpent: 450_000,
  topProducts: [],
  ...patch,
});

describe('Lịch sử mua hàng: câu chữ, số liệu', () => {
  it('tham số chỉ gửi đầu ngày có giá trị', () => {
    expect(historyParams({ from: null, to: null })).toEqual({});
    expect(historyParams({ from: '2026-12-01', to: null }, 0, 20)).toEqual({
      from: '2026-12-01',
      page: 0,
      size: 20,
    });
    expect(historyParams({ from: '2026-12-01', to: '2026-12-31' })).toEqual({
      from: '2026-12-01',
      to: '2026-12-31',
    });
  });

  it('trạng thái hoá đơn theo số đơn đổi trả', () => {
    expect(billState({ returnCount: 0 })).toEqual({ label: 'Hoàn tất', tone: 'success' });
    expect(billState({ returnCount: 2 })).toEqual({ label: 'Có 2 đơn đổi trả', tone: 'warn' });
    expect(itemsText({ itemCount: 1200, lineCount: 3 })).toEqual({
      main: '1.200 sản phẩm',
      sub: '3 mặt hàng',
    });
  });

  it('lần mua gần nhất so với hôm nay', () => {
    const now = new Date(2026, 11, 25, 10, 0);
    expect(sinceText(undefined, now)).toBe('Chưa mua lần nào');
    expect(sinceText('2026-12-25T08:00:00', now)).toBe('Hôm nay');
    expect(sinceText('2026-12-24T23:59:00', now)).toBe('Hôm qua');
    expect(sinceText('2026-12-20T18:30:00', now)).toBe('5 ngày trước');
    expect(sinceText('2026-10-01T08:00:00', now)).toBe('2 tháng trước');
    expect(sinceText('2024-12-01T08:00:00', now)).toBe('2 năm trước');
  });

  it('ô chỉ số: chi tiêu, hoá đơn, trung bình, lần cuối, đổi trả', () => {
    const now = new Date(2026, 11, 25);
    const tiles = historyTiles(summary(), now);
    expect(tiles.map((t) => t.key)).toEqual(['total', 'bills', 'average', 'last', 'returns']);
    expect(nb(tiles[0].value)).toBe('450.000 ₫');
    expect(tiles[0].detail).toBe('7 sản phẩm đã mua');
    expect(tiles[1].detail).toBe('Lần đầu 02/11/2026');
    expect(nb(tiles[2].value)).toBe('150.000 ₫');
    expect(tiles[3].value).toBe('5 ngày trước');
    expect(tiles[3].detail).toBe('20/12/2026 18:30');
    expect(tiles[4]).toMatchObject({
      value: '0 đơn',
      detail: 'Chưa có đơn đổi trả',
      tone: 'neutral',
    });

    const returned = historyTiles(
      summary({ returnCount: 2, pendingReturnCount: 1, refunded: 50_000, netSpent: 400_000 }),
      now,
    );
    expect(nb(returned[0].detail)).toBe('Thực chi 400.000 ₫ sau hoàn tiền');
    expect(returned[4]).toMatchObject({ value: '2 đơn', tone: 'warn' });
    expect(nb(returned[4].detail)).toBe('Đã hoàn 50.000 ₫ · 1 đơn đang chờ');

    const none = historyTiles(
      summary({
        billCount: 0,
        totalSpent: 0,
        averageBill: 0,
        itemCount: 0,
        firstPurchaseAt: undefined,
        lastPurchaseAt: undefined,
      }),
      now,
    );
    expect(none[1].detail).toBe('Chưa có hoá đơn');
    expect(none[3]).toMatchObject({ value: 'Chưa mua lần nào', detail: '—' });
  });

  it('thanh sản phẩm hay mua theo sản phẩm mua nhiều nhất', () => {
    const top = [{ quantity: 8 }, { quantity: 2 }];
    expect(productShare(top[0], top)).toBe(100);
    expect(productShare(top[1], top)).toBe(25);
    expect(productShare({ quantity: 0 }, [])).toBe(0);
    expect(
      productDetail({
        productId: 'SP1',
        name: 'Bút bi',
        quantity: 2,
        amount: 40_000,
        billCount: 2,
        lastBoughtAt: '2026-12-20T18:30:00',
      }),
    ).toBe('2 hoá đơn · gần nhất 20/12/2026');
  });

  it('câu khoảng ngày đang xem', () => {
    expect(rangeCaption({ from: null, to: null })).toBe('Từ trước tới nay');
    expect(rangeCaption({ from: '2026-12-25', to: '2026-12-25' })).toBe('Ngày 25/12/2026');
    expect(rangeCaption({ from: '2026-12-01', to: '2026-12-31' })).toBe(
      'Từ 01/12/2026 đến 31/12/2026',
    );
    expect(rangeCaption({ from: null, to: '2026-12-31' })).toBe('đến 31/12/2026');
  });
});
