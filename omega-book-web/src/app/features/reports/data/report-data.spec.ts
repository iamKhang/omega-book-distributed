import type { ProductSalesRow, SalesFigures, SalesReportDto } from '../../../core/api/model';
import { billGroups, limitNote, promotionChart, useRate } from './campaign-data';
import { chartSummary, uniqueCategories, point } from './chart-data';
import { customerTiles, groupLines, rankLines, sellerSeries } from './people-data';
import { group, groupTotal, makers, matches, NO_PRODUCT_FILTER, totalsText } from './product-data';
import {
  chartSeries,
  emptyMessage,
  paymentLines,
  periodLines,
  profitTile,
  returnsTile,
  revenueChange,
  summarySheet,
  uncostedWarning,
} from './sales-data';

const plain = (text: string) => text.replace(/\u00a0/g, ' ');

function figures(patch: Partial<SalesFigures> = {}): SalesFigures {
  return {
    billCount: 0,
    exchangeAmount: 0,
    grossAmount: 0,
    netRevenue: 0,
    netSalesAmount: 0,
    orderDiscount: 0,
    productDiscount: 0,
    quantityExchanged: 0,
    quantityReturned: 0,
    quantitySold: 0,
    returnAmount: 0,
    returnCount: 0,
    salesAmount: 0,
    vat: 0,
    voucherDiscount: 0,
    ...patch,
  };
}

const header = {
  allStores: true,
  profitVisible: true,
  storeName: 'Toàn chuỗi',
  from: '2026-03-01',
  to: '2026-03-31',
  compareFrom: '2026-02-01',
  compareTo: '2026-02-28',
};

describe('Số liệu doanh thu', () => {
  const report: SalesReportDto = {
    grouping: 'DAY',
    header,
    totals: figures({
      billCount: 3,
      netRevenue: 300,
      salesAmount: 330,
      returnAmount: 33,
      grossProfit: 90,
      costedRevenue: 200,
      cost: 110,
      uncostedRevenue: 100,
    }),
    compareTotals: figures({ billCount: 2, netRevenue: 200, salesAmount: 220 }),
    series: [
      { from: '2026-03-30', to: '2026-03-30', figures: figures({ billCount: 1, netRevenue: 100 }) },
      { from: '2026-03-31', to: '2026-03-31', figures: figures({ billCount: 2, netRevenue: 200 }) },
    ],
    // tháng hai ngắn hơn: ngày 31/3 không có ngày tương ứng
    compareSeries: [{ from: '2026-02-28', to: '2026-02-28', figures: figures({ netRevenue: 50 }) }],
  };

  it('bảng theo thời gian ghép kỳ so sánh cùng vị trí; thiếu ngày thì để trống', () => {
    const lines = periodLines(report);
    expect(lines.map((l) => [l.label, l.compareLabel])).toEqual([
      ['30/03/2026', '28/02/2026'],
      ['31/03/2026', null],
    ]);
    expect(revenueChange(lines[0])).toBe(100);
    expect(revenueChange(lines[1])).toBeNull();
  });

  it('biểu đồ: cột kỳ so sánh cùng nhóm, chú thích "Không có ngày tương ứng", chỉ số dòng gốc', () => {
    const series = chartSeries(report, 'PREVIOUS_PERIOD');
    expect(series.map((s) => s.name)).toEqual(['Kỳ này', 'Kỳ trước']);
    expect(series[0].points.map((p) => [p.category, p.value, p.index])).toEqual([
      ['30/03', 100, 0],
      ['31/03', 200, 1],
    ]);
    expect(plain(series[0].points[1].tooltip)).toBe(
      '31/03/2026\nDoanh thu thuần: 200 ₫\n2 hoá đơn · bấm để xem chứng từ',
    );
    expect(series[1].points[1]).toMatchObject({
      category: '31/03',
      value: 0,
      tooltip: 'Không có ngày tương ứng',
    });
    expect(chartSeries({ ...report, compareTotals: undefined }, 'NONE')).toHaveLength(1);
  });

  it('ô số: hàng trả tăng là xấu đi, lợi nhuận chỉ khi có quyền, cảnh báo doanh thu chưa giá vốn', () => {
    const now = report.totals!;
    const returns = returnsTile(now, figures({ returnAmount: 10 }));
    expect(returns.detail).toBe('10% doanh số bán');
    expect(returns.delta?.better).toBe(false);
    expect(profitTile(now, null)?.detail).toBe('Tỉ suất 45%');
    expect(profitTile(figures(), null)).toBeNull();
    expect(plain(uncostedWarning(now, true)!)).toContain('Doanh thu chưa có giá vốn: 100 ₫');
    expect(uncostedWarning(now, false)).toBeNull();
    expect(emptyMessage(report)).toBeNull();
    expect(emptyMessage({ ...report, totals: figures() })).toBe(
      'Không có hoá đơn hay đơn đổi trả nào trong kỳ này',
    );
  });

  it('phần thanh toán đủ 9 khoản, đơn chờ duyệt chỉ có số chứng từ', () => {
    const lines = paymentLines({
      ...report,
      payments: {
        cashBills: 2,
        cashSales: 200,
        atmBills: 1,
        atmSales: 130,
        payosBills: 0,
        payosSales: 0,
        momoBills: 0,
        momoSales: 0,
        exchangeCash: 0,
        exchangeAtm: 0,
        refundsTransferred: 0,
        refundsGateway: 0,
        pendingReturns: 4,
      },
    });
    expect(lines).toHaveLength(9);
    expect(lines[0]).toEqual({ label: 'Hoá đơn thanh toán tiền mặt', count: 2, amount: 200 });
    expect(lines[8]).toMatchObject({ count: 4, amount: null });
  });

  it('trang Tổng quan: mỗi ô kèm cách ghi, tỉ lệ không tính % thay đổi', () => {
    const sheet = summarySheet(report);
    const table = sheet.tables![0];
    expect(sheet.name).toBe('Tổng quan');
    expect(table.columns!.map((c) => c.name)).toEqual([
      'Chỉ tiêu',
      'Kỳ này',
      'Kỳ so sánh',
      'Thay đổi (%)',
    ]);
    const rows = table.rows as unknown[][];
    expect(rows[0]).toEqual([
      'Doanh thu thuần (chưa VAT)',
      { value: 300, format: 'MONEY' },
      { value: 200, format: 'MONEY' },
      50,
    ]);
    expect(rows[3][1]).toEqual({ value: 3, format: 'INTEGER' });
    const returnRate = rows.find((r) => r[0] === 'Hàng trả trên doanh số bán (%)')!;
    expect(returnRate[1]).toEqual({ value: 10, format: 'PERCENT' });
    expect(returnRate[3]).toBeNull();
    expect(rows.some((r) => r[0] === 'Lợi nhuận gộp')).toBe(true);
    const noProfit = summarySheet({ ...report, header: { ...header, profitVisible: false } });
    expect((noProfit.tables![0].rows as unknown[][]).some((r) => r[0] === 'Lợi nhuận gộp')).toBe(
      false,
    );
  });
});

describe('Số liệu hàng hoá', () => {
  const row = (patch: Partial<ProductSalesRow>): ProductSalesRow => ({
    soldQuantity: 0,
    returnedQuantity: 0,
    netSalesAmount: 0,
    netRevenue: 0,
    onHand: 0,
    ...patch,
  });
  const rows = [
    row({
      productId: 'SP1',
      name: 'Dế mèn',
      kind: 'BOOK',
      bookCategory: 'LITERATURE' as never,
      publisher: ' NXB  Kim Đồng ',
      soldQuantity: 5,
      returnedQuantity: 1,
      netRevenue: 400,
      costedRevenue: 400,
      grossProfit: 100,
    }),
    row({
      productId: 'SP2',
      name: 'Kính vạn hoa',
      kind: 'BOOK',
      bookCategory: 'LITERATURE' as never,
      publisher: 'nxb kim đồng',
      soldQuantity: 2,
      netRevenue: 100,
    }),
    row({
      productId: 'SP3',
      name: 'Bút bi',
      kind: 'STATIONERY',
      brandName: 'Thiên Long',
      soldQuantity: 10,
      netRevenue: 50,
    }),
  ];

  it('gộp nhà xuất bản không phân biệt hoa thường, khoảng trắng; chỉ sản phẩm cùng loại', () => {
    const groups = group(rows, 'PUBLISHER', 'NET_REVENUE', true);
    expect(groups).toHaveLength(1);
    expect(groups[0]).toMatchObject({
      label: 'NXB Kim Đồng',
      products: 2,
      soldQuantity: 7,
      returnedQuantity: 1,
      netRevenue: 500,
      grossProfit: 100,
      share: 100,
    });
    expect(group(rows, 'PUBLISHER', 'NET_REVENUE', false)[0].grossProfit).toBeNull();
    expect(groupTotal(rows, 'BRAND', false)).toMatchObject({ label: 'Tổng', netRevenue: 50 });
    expect(makers(rows, 'BOOK')).toEqual([{ label: 'NXB Kim Đồng', value: 'nxb kim đồng' }]);
  });

  it('lọc trên máy và câu tổng', () => {
    expect(rows.filter((r) => matches(r, { ...NO_PRODUCT_FILTER, search: 'sp3' }))).toHaveLength(1);
    expect(
      rows.filter((r) => matches(r, { ...NO_PRODUCT_FILTER, publisher: 'nxb kim đồng' })),
    ).toHaveLength(2);
    expect(plain(totalsText(rows.slice(0, 1), 3, true))).toBe(
      '1 sản phẩm (lọc từ 3)  ·  SL thực bán: 4  ·  Doanh thu thuần: 400 ₫  ·  Lợi nhuận gộp: 100 ₫ (25%)',
    );
  });
});

describe('Số liệu khuyến mãi, voucher', () => {
  it('hoá đơn có / không có và dòng tổng', () => {
    const [withGroup, without, total] = billGroups('Có', 1, 100, 'Không', 3, 300);
    expect(withGroup.billShare).toBe(25);
    expect(without.billShare).toBe(75);
    expect(total).toEqual({ label: 'Tổng', bills: 4, billShare: 100, sales: 400 });
    expect(billGroups('Có', 0, 0, 'Không', 0, 0)[2].billShare).toBeNull();
  });

  it('biểu đồ chỉ 10 chương trình giảm nhiều nhất, bỏ chương trình không giảm', () => {
    const rows = Array.from({ length: 12 }, (_, i) => ({
      promotionId: 'KM' + i,
      name: 'Chương trình ' + i,
      billCount: 1,
      discountAmount: i,
      quantity: 1,
      salesAmount: 10,
    }));
    const points = promotionChart({
      rows,
      billsWithPromotion: 0,
      billsWithoutPromotion: 0,
      salesWithPromotion: 0,
      salesWithoutPromotion: 0,
    })[0].points;
    expect(points).toHaveLength(10);
    expect(points[0].category).toBe('Chương trình 11');
    expect(points.some((p) => p.value === 0)).toBe(false);
    expect(limitNote(11, 'chương trình')).toBe(
      'Biểu đồ hiện 10 chương trình giảm nhiều nhất trên tổng số 11; đủ danh sách ở bảng bên dưới',
    );
    expect(limitNote(10, 'đợt')).toBe('');
    expect(useRate({ issued: 0, used: 0 } as never)).toBeNull();
    expect(useRate({ issued: 4, used: 1 } as never)).toBe(25);
  });
});

describe('Số liệu khách hàng, nhân viên', () => {
  it('theo hạng: theo thứ tự hạng, không rõ ở cuối', () => {
    const lines = rankLines([
      { rank: 'GOLD', customers: 1, billCount: 2, netRevenue: 300 },
      { customers: 1, billCount: 1, netRevenue: 100 },
      { rank: 'NOTHING', customers: 2, billCount: 2, netRevenue: 0 },
    ]);
    expect(lines.rows.map((l) => l.label)).toEqual(['Chưa có hạng', 'Vàng', 'Không rõ']);
    expect(lines.total).toMatchObject({ customers: 4, bills: 5, revenue: 400, share: 100 });
    expect(rankLines([]).total).toBeNull();
  });

  it('giới tính × tuổi: đủ mọi nhóm, thêm "Không rõ" khi có khách chưa ghi giới tính', () => {
    const lines = groupLines([
      { gender: 'MALE', ageGroup: 'FROM_18_TO_40', customers: 3, netRevenue: 300 },
      { customers: 1, netRevenue: 100 },
    ]);
    // 3 giới tính (Nam, Nữ, Không rõ) × 4 nhóm tuổi (3 nhóm + Không rõ)
    expect(lines.rows).toHaveLength(12);
    expect(lines.rows[1]).toMatchObject({
      gender: 'Nam',
      ageGroup: 'Từ 18 đến 40 tuổi',
      customers: 3,
      customerShare: 75,
    });
    expect(lines.rows[11]).toMatchObject({
      gender: 'Không rõ',
      ageGroup: 'Không rõ',
      customers: 1,
    });
    expect(
      groupLines([{ gender: 'FEMALE', ageGroup: 'OVER_40', customers: 1, netRevenue: 1 }]).rows,
    ).toHaveLength(8);
  });

  it('ô số khách hàng: tỉ lệ hoá đơn có khách so bằng điểm %', () => {
    const now = {
      billCount: 10,
      memberBillCount: 5,
      memberNetRevenue: 500,
      netRevenue: 1000,
      customers: 4,
      newCustomers: 1,
      returningCustomers: 3,
      repeatCustomers: 2,
    };
    const tiles = customerTiles(now, { ...now, memberBillCount: 4 });
    expect(tiles['memberShare'].value).toBe('50%');
    expect(tiles['memberShare'].detail).toBe('5 / 10 hoá đơn  ·  50% doanh thu');
    expect(tiles['memberShare'].delta?.changeText).toBe('+10 điểm %');
    expect(tiles['newCustomers'].detail).toBe('25% khách mua  ·  Mua lần đầu');
    expect(tiles['repeat'].value).toBe('50%');
  });

  it('người bán theo tên, ghi kèm cửa hàng khi xem nhiều cửa hàng; tên trùng thêm số', () => {
    const seller = (name: string, storeName: string) => ({
      name,
      storeName,
      employeeId: name,
      activeDays: 1,
      billCount: 1,
      discountAmount: 0,
      netRevenue: 10,
      quantitySold: 1,
      returnAmount: 0,
      salesAmount: 11,
    });
    const series = sellerSeries([seller('Bình', 'CH2'), seller('An', 'CH1')], true);
    expect(series[0].points.map((p) => p.category)).toEqual(['An · CH1', 'Bình · CH2']);
    expect(
      uniqueCategories([point('A', 1), point('A', 2), point('', 3)]).map((p) => p.category),
    ).toEqual(['A', 'A (2)', 'Không rõ']);
    expect(chartSummary('Doanh thu', series, String)).toContain('2 nhóm');
  });
});
