import {
  excelTable,
  integer,
  moneyColumn,
  profitOnly,
  sortRows,
  text,
  visibleColumns,
  whenEmpty,
  compareOnly,
  display,
} from './report-columns';
import {
  changeText,
  compactMoney,
  countDelta,
  days,
  describeLines,
  money,
  moneyDelta,
  percent,
  periodProblem,
  periodRange,
  rateDelta,
  salesVatRate,
  suggestedGrouping,
  tableLabel,
  chartLabel,
  voucherVatRate,
  rankName,
} from './report-format';
import { ReportFilters } from './report-query';

const NBSP = /\u00a0/g;
const plain = (text: string) => text.replace(NBSP, ' ');

describe('Kỳ thống kê', () => {
  // 22/12/2026, giữa tháng (thứ Ba)
  const today = new Date(2026, 11, 22);

  it('các kỳ chọn nhanh tính từ hôm nay; kỳ đang chạy gửi trọn kỳ', () => {
    expect(periodRange('TODAY', today)).toEqual({ from: '2026-12-22', to: '2026-12-22' });
    expect(periodRange('YESTERDAY', today)).toEqual({ from: '2026-12-21', to: '2026-12-21' });
    expect(periodRange('LAST_7_DAYS', today)).toEqual({ from: '2026-12-16', to: '2026-12-22' });
    expect(periodRange('THIS_MONTH', today)).toEqual({ from: '2026-12-01', to: '2026-12-31' });
    expect(periodRange('LAST_MONTH', today)).toEqual({ from: '2026-11-01', to: '2026-11-30' });
    expect(periodRange('THIS_YEAR', today)).toEqual({ from: '2026-01-01', to: '2026-12-31' });
    expect(periodRange('CUSTOM', today)).toBeNull();
  });

  it('qua đầu năm, tháng hai năm nhuận', () => {
    expect(periodRange('LAST_MONTH', new Date(2027, 0, 5))).toEqual({
      from: '2026-12-01',
      to: '2026-12-31',
    });
    expect(periodRange('THIS_MONTH', new Date(2028, 1, 10))).toEqual({
      from: '2028-02-01',
      to: '2028-02-29',
    });
    expect(periodRange('YESTERDAY', new Date(2027, 0, 1))).toEqual({
      from: '2026-12-31',
      to: '2026-12-31',
    });
  });

  it('số ngày, cách nhóm gợi ý, lỗi của kỳ', () => {
    expect(days('2026-12-01', '2026-12-31')).toBe(31);
    // qua ngày đổi giờ mùa hè (không có ở Việt Nam nhưng không được lệch ngày)
    expect(days('2026-03-01', '2026-03-31')).toBe(31);
    expect(suggestedGrouping('2026-12-01', '2026-12-31')).toBe('DAY');
    expect(suggestedGrouping('2026-10-01', '2026-12-31')).toBe('WEEK');
    expect(suggestedGrouping('2026-01-01', '2026-12-31')).toBe('MONTH');
    expect(periodProblem(null, '2026-12-01')).toBe('Chọn ngày bắt đầu và ngày kết thúc của kỳ');
    expect(periodProblem('2026-12-02', '2026-12-01')).toBe(
      'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc',
    );
    expect(periodProblem('2025-01-01', '2026-12-31')).toBe('Kỳ thống kê dài tối đa 366 ngày');
    expect(periodProblem('2028-01-01', '2028-12-31')).toBeNull();
  });

  it('bộ lọc: mặc định tháng này, sửa ngày là "Tùy chọn", Làm mới tính lại kỳ theo hôm nay', () => {
    let now = new Date(2026, 11, 22);
    const filters = new ReportFilters(true, () => now);
    expect(filters.period()).toBe('THIS_MONTH');
    expect(filters.filter()).toEqual({
      storeId: null,
      from: '2026-12-01',
      to: '2026-12-31',
      compare: 'PREVIOUS_PERIOD',
    });
    filters.setFrom('2026-12-10');
    expect(filters.period()).toBe('CUSTOM');
    filters.setTo('2026-12-05');
    expect(filters.filter()).toBeNull();
    expect(filters.problem()).toContain('Ngày bắt đầu');

    filters.setPeriod('TODAY');
    now = new Date(2026, 11, 23);
    filters.applyPeriod();
    expect(filters.filter()?.from).toBe('2026-12-23');

    const noCompare = new ReportFilters(false, () => now);
    noCompare.compare.set('PREVIOUS_YEAR');
    expect(noCompare.filter()?.compare).toBe('NONE');
  });

  it('cửa hàng chọn được: chỉ nơi có quyền xem thống kê; không tải được thì dùng mã', () => {
    const filters = new ReportFilters(false);
    filters.setStores(
      [
        { storeId: 'ST001', name: 'Cửa hàng 1' },
        { storeId: 'ST002', name: 'Cửa hàng 2' },
      ] as never,
      (id) => id === 'ST002',
      ['ST002'],
    );
    expect(filters.stores()).toEqual([
      { label: 'Tất cả cửa hàng được xem', value: null },
      { label: 'Cửa hàng 2', value: 'ST002' },
    ]);
    filters.setStores(null, () => true, ['ST003', 'ST001']);
    expect(filters.stores().map((s) => s.value)).toEqual([null, 'ST001', 'ST003']);
  });
});

describe('Định dạng số liệu', () => {
  it('tiền, phần trăm, tiền rút gọn trên trục', () => {
    expect(plain(money(1_250_000))).toBe('1.250.000 ₫');
    expect(money(null)).toBe('');
    expect(percent(12.345)).toBe('12,3%');
    expect(compactMoney(1_234_000_000)).toBe('1,23 tỷ');
    expect(compactMoney(350_000_000)).toBe('350 tr');
    expect(compactMoney(12_500)).toBe('12,5 N');
    expect(compactMoney(-2_000_000)).toBe('−2 tr');
    expect(compactMoney(500)).toBe('500');
    expect(changeText(12.46)).toBe('▲ 12,5%');
    expect(changeText(-0.04)).toBe('0%');
    expect(changeText(null)).toBe('');
  });

  it('so sánh: % thay đổi, tốt lên / xấu đi, kỳ trước bằng 0', () => {
    const up = moneyDelta(120, 100, true)!;
    expect(up.changeText).toBe('+20%');
    expect(up.direction).toBe('UP');
    expect(up.better).toBe(true);
    // hàng trả tăng là xấu đi
    expect(moneyDelta(120, 100, false)!.better).toBe(false);
    const zero = countDelta(5, 0, true)!;
    expect(zero.changeText).toBe('');
    expect(zero.previousText).toBe('0');
    expect(countDelta(5, null, true)).toBeNull();
    expect(countDelta(5, 5, true)).toMatchObject({
      changeText: '0%',
      direction: 'FLAT',
      better: null,
    });
  });

  it('tỉ lệ so bằng điểm phần trăm, không theo %', () => {
    const delta = rateDelta(48, 45, true)!;
    expect(delta.changeText).toBe('+3 điểm %');
    expect(delta.previousText).toBe('45%');
    expect(rateDelta(40, 42.5, true)!.changeText).toBe('−2,5 điểm %');
    expect(rateDelta(40, 40, true)!.changeText).toBe('0 điểm %');
  });

  it('dòng phạm vi số liệu: cửa hàng, kỳ (số liệu tới hôm nay), kỳ so sánh', () => {
    const header = {
      allStores: true,
      profitVisible: false,
      storeName: 'Toàn chuỗi',
      from: '2026-12-01',
      to: '2026-12-31',
      effectiveTo: '2026-12-22',
      compareFrom: '2026-11-01',
      compareTo: '2026-11-30',
    };
    expect(describeLines(header, 'PREVIOUS_PERIOD')).toEqual([
      'Cửa hàng: Toàn chuỗi',
      'Kỳ: 01/12/2026 – 31/12/2026 (số liệu tới 22/12/2026)',
      'So sánh: Kỳ trước (01/11/2026 – 30/11/2026)',
    ]);
    expect(describeLines(header, 'NONE')[2]).toBe('So sánh: Không so sánh');
    expect(describeLines(header, null)).toHaveLength(2);
    expect(describeLines({ ...header, from: '2026-12-22', to: '2026-12-22' }, null)[1]).toBe(
      'Kỳ: 22/12/2026',
    );
  });

  it('nhãn nhóm theo ngày, tuần, tháng (tháng không trọn ghi thêm ngày)', () => {
    const day = { from: '2026-12-05', to: '2026-12-05' } as never;
    expect(tableLabel('DAY', day)).toBe('05/12/2026');
    expect(chartLabel('DAY', day, true)).toBe('05/12');
    expect(chartLabel('DAY', day, false)).toBe('05/12/26');
    expect(tableLabel('WEEK', { from: '2026-11-30', to: '2026-12-06' } as never)).toBe(
      '30/11/2026 – 06/12/2026',
    );
    expect(tableLabel('MONTH', { from: '2026-11-01', to: '2026-11-30' } as never)).toBe(
      'Tháng 11/2026',
    );
    expect(tableLabel('MONTH', { from: '2026-12-01', to: '2026-12-22' } as never)).toBe(
      'Tháng 12/2026 (01/12/2026 – 22/12/2026)',
    );
    expect(chartLabel('MONTH', { from: '2026-12-01', to: '2026-12-22' } as never, true)).toBe(
      '12/2026',
    );
  });

  it('thuế suất, hạng thành viên', () => {
    expect(salesVatRate(8)).toBe('8%');
    expect(salesVatRate(0)).toBe('Không chịu thuế');
    expect(salesVatRate(null)).toBe('Không rõ thuế suất');
    expect(voucherVatRate(0)).toBe('0% / không chịu thuế');
    expect(rankName('NOTHING')).toBe('Chưa có hạng');
    expect(rankName('GOLD')).toBe('Vàng');
    expect(rankName(undefined)).toBe('Không rõ');
  });
});

describe('Cột bảng thống kê', () => {
  interface Row {
    name: string | null;
    amount: number | null;
  }
  const columns = [
    text<Row>('Tên', (r) => r.name),
    whenEmpty(
      moneyColumn<Row>('Lợi nhuận', (r) => r.amount),
      'Chưa có',
    ),
    profitOnly(integer<Row>('Giá vốn', () => 1)),
    compareOnly(integer<Row>('Kỳ trước', () => 2)),
  ];
  const rows: Row[] = [
    { name: 'Bút', amount: 20 },
    { name: null, amount: null },
    { name: 'Ấn phẩm', amount: 5 },
    { name: 'bút chì', amount: 20 },
  ];

  it('cột giá vốn, kỳ so sánh ẩn hẳn khi không có quyền / không so sánh', () => {
    expect(visibleColumns(columns, false, false).map((c) => c.name)).toEqual(['Tên', 'Lợi nhuận']);
    expect(visibleColumns(columns, true, true)).toHaveLength(4);
  });

  it('sắp xếp: ô trống trước, chữ theo tiếng Việt, ổn định; giảm dần đảo chiều', () => {
    expect(sortRows(rows, columns, { column: 'Tên', order: 'asc' }).map((r) => r.name)).toEqual([
      null,
      'Ấn phẩm',
      'Bút',
      'bút chì',
    ]);
    expect(
      sortRows(rows, columns, { column: 'Lợi nhuận', order: 'desc' }).map((r) => r.name),
    ).toEqual(['Bút', 'bút chì', 'Ấn phẩm', null]);
    expect(sortRows(rows, columns, null)).toEqual(rows);
  });

  it('hiển thị ô trống bằng chữ thay thế; Excel ghi đúng cột đang hiện và dòng tổng cuối', () => {
    expect(display(columns[1], rows[1])).toBe('Chưa có');
    expect(plain(display(columns[1], rows[0]))).toBe('20 ₫');
    const table = excelTable('Bảng', visibleColumns(columns, false, false), rows.slice(0, 2), {
      name: 'Tổng',
      amount: 20,
    });
    expect(table).toEqual({
      caption: 'Bảng',
      columns: [
        { name: 'Tên', format: 'TEXT' },
        { name: 'Lợi nhuận', format: 'MONEY' },
      ],
      rows: [
        ['Bút', 20],
        [null, 'Chưa có'],
        ['Tổng', 20],
      ],
      lastRowIsTotal: true,
    });
  });
});
