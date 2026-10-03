import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';

import type { Permission, ReportExportRequest } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { accessOf, loginResponse } from '../../../core/testing';
import { ReportExporter } from '../../../shared/utils/table-export';
import { EmployeeReportStore } from './people-report.store';
import { ProductReportStore } from './product-report.store';
import { ReportDocumentsStore } from './report-documents.store';
import { SalesReportStore } from './sales-report.store';

const flush = async () => {
  for (let i = 0; i < 5; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};

const figures = (patch: Record<string, number> = {}) => ({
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
});

const header = (patch: Record<string, unknown> = {}) => ({
  allStores: true,
  profitVisible: false,
  storeName: 'Toàn chuỗi',
  from: '2026-12-01',
  to: '2026-12-31',
  ...patch,
});

function salesReport(bills: number) {
  return {
    grouping: 'DAY',
    header: header(),
    totals: figures({ billCount: bills, netRevenue: bills * 100, salesAmount: bills * 110 }),
    series: [
      {
        from: '2026-12-22',
        to: '2026-12-22',
        figures: figures({ billCount: bills, netRevenue: bills * 100 }),
      },
    ],
    byStore: [],
    byVatRate: [],
  };
}

describe('Thống kê (stores)', () => {
  let http: HttpTestingController;
  let messages: MessageService;
  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary}${m.detail ? ' | ' + m.detail : ''}`);

  function setup(stores: Record<string, Permission[]>, chain: Permission[] = []) {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        SalesReportStore,
        ReportDocumentsStore,
        ProductReportStore,
        EmployeeReportStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores, chain)));
  }

  afterEach(() => http?.verify());

  it('doanh thu: gửi kỳ, so sánh, cách nhóm; chỉ hiện kết quả của lần tải mới nhất', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const store = TestBed.inject(SalesReportStore);
    const first = store.reload();
    const old = http.expectOne((r) => r.url === '/api/reports/sales');
    expect(old.request.params.get('compare')).toBe('PREVIOUS_PERIOD');
    expect(old.request.params.get('grouping')).toBe('DAY');
    expect(old.request.params.has('storeId')).toBe(false);

    store.kit.filters.storeId.set('ST001');
    const second = store.reload();
    const latest = http.expectOne((r) => r.url === '/api/reports/sales');
    expect(latest.request.params.get('storeId')).toBe('ST001');
    latest.flush(salesReport(2));
    old.flush(salesReport(9));
    expect(await second).toBe(true);
    expect(await first).toBe(false);
    expect(store.tiles()?.bills.value).toBe('2');
    expect(store.kit.status().text).toBe(
      'Cửa hàng: Toàn chuỗi  ·  Kỳ: 01/12/2026 – 31/12/2026  ·  So sánh: Kỳ trước',
    );
    expect(store.periodRows()).toHaveLength(1);
    expect(store.storeRows()).toEqual([]);
  });

  it('kỳ dài hơn một tháng tự nhóm theo tuần; lỗi thì xoá số liệu cũ và báo', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const store = TestBed.inject(SalesReportStore);
    store.kit.filters.setFrom('2026-10-01');
    store.kit.filters.setTo('2026-12-31');
    void store.reload();
    const request = http.expectOne((r) => r.url === '/api/reports/sales');
    expect(request.request.params.get('grouping')).toBe('WEEK');
    request.flush(salesReport(1));
    await flush();
    expect(store.kit.hasData()).toBe(true);

    const failed = store.refresh();
    http
      .expectOne((r) => r.url === '/api/reports/sales')
      .flush({ status: 500, title: 'Lỗi', detail: 'Hỏng' }, { status: 500, statusText: 'Lỗi' });
    expect(await failed).toBe(false);
    expect(store.kit.hasData()).toBe(false);
    expect(store.kit.failure()).toBe('Không tải được số liệu: Hỏng');
    expect(added()).toContain('error: Không tải được số liệu thống kê | Hỏng');
  });

  it('kỳ không hợp lệ: không gọi máy chủ, dòng trạng thái báo lỗi của kỳ', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const store = TestBed.inject(SalesReportStore);
    store.kit.filters.setTo('2026-11-01');
    expect(await store.reload()).toBe(false);
    expect(store.kit.status()).toEqual({
      text: 'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc',
      error: true,
    });
  });

  it('xuất Excel: gửi đúng các trang tính, tên file theo kỳ', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const store = TestBed.inject(SalesReportStore);
    const save = vi.spyOn(TestBed.inject(ReportExporter), 'save').mockResolvedValue();
    store.kit.filters.setFrom('2026-12-01');
    store.kit.filters.setTo('2026-12-31');
    void store.reload();
    http.expectOne((r) => r.url === '/api/reports/sales').flush(salesReport(1));
    await flush();
    await store.export();
    const request = save.mock.calls[0][0] as ReportExportRequest;
    expect(request.fileName).toBe('ThongKeDoanhThu_2026-12-01_2026-12-31.xlsx');
    expect(request.title).toBe('Thống kê doanh thu');
    expect(request.sheets!.map((s) => s.name)).toEqual([
      'Tổng quan',
      'Theo thời gian',
      'Thuế GTGT',
      'Thanh toán',
    ]);
    expect(request.sheets![1].tables![0].caption).toBe('Theo ngày');
    expect(request.filterLines![0]).toBe('Cửa hàng: Toàn chuỗi');
    expect(added()).toContain(
      'success: Đã xuất số liệu ra ThongKeDoanhThu_2026-12-01_2026-12-31.xlsx',
    );
  });

  it('chứng từ của khoảng ngày: danh sách, chi tiết chứng từ chọn sau cùng', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const documents = TestBed.inject(ReportDocumentsStore);
    const shown = documents.show('ST001', '2026-12-22', '2026-12-22');
    expect(documents.title()).toBe('Chứng từ 22/12/2026');
    const list = http.expectOne((r) => r.url === '/api/reports/documents');
    expect(list.request.params.get('storeId')).toBe('ST001');
    list.flush({
      header: header({ storeName: 'Cửa hàng 1', from: '2026-12-22', to: '2026-12-22' }),
      truncated: true,
      documents: [
        { documentId: 'HD1', returnOrder: false, netRevenue: 100, netSalesAmount: 110 },
        { documentId: 'DT1', returnOrder: true, netRevenue: -50, netSalesAmount: -55 },
      ],
    });
    await shown;
    expect(documents.status()).toContain('Cửa hàng: Cửa hàng 1  ·  2 chứng từ');
    expect(documents.status()).toContain('Chỉ hiện các chứng từ mới nhất');
    expect(documents.statusError()).toBe(true);

    const first = documents.select(documents.rows()[0]);
    const second = documents.select(documents.rows()[1]);
    const bill = http.expectOne('/api/bills/HD1');
    http.expectOne('/api/returns/DT1').flush({ returnOrderId: 'DT1' });
    bill.flush({ orderId: 'HD1' });
    await Promise.all([first, second]);
    expect(documents.bill()).toBeNull();
    expect(documents.returnOrder()?.returnOrderId).toBe('DT1');

    documents.close();
    expect(documents.open()).toBe(false);
  });

  it('hàng hoá: hàng chậm bán chỉ tải khi mở thẻ; đổi bộ lọc thì tải lại', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const store = TestBed.inject(ProductReportStore);
    void store.reload();
    http.expectOne((r) => r.url === '/api/reports/products').flush({ header: header(), rows: [] });
    await flush();
    expect(store.empty()).toBe('Không có sản phẩm nào bán trong kỳ này');

    store.setTab('slow');
    const slow = http.expectOne((r) => r.url === '/api/reports/slow-movers');
    expect(slow.request.params.get('days')).toBe('90');
    slow.flush({
      days: 90,
      since: '2026-09-23',
      storeName: 'Toàn chuỗi',
      profitVisible: false,
      rows: [],
    });
    await flush();
    expect(store.slowStatus()).toBe('Cửa hàng: Toàn chuỗi  ·  không bán từ 23/09/2026');
    store.setTab('sales');
    store.setTab('slow');
    http.expectNone((r) => r.url === '/api/reports/slow-movers');

    void store.reload();
    http.expectOne((r) => r.url === '/api/reports/slow-movers').flush({ days: 90, rows: [] });
    http.expectOne((r) => r.url === '/api/reports/products').flush({ header: header(), rows: [] });
    await flush();
  });

  it('nhân viên: không có quyền xem quỹ thì không có thẻ ca thu ngân, Excel ghi rõ', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const store = TestBed.inject(EmployeeReportStore);
    const save = vi.spyOn(TestBed.inject(ReportExporter), 'save').mockResolvedValue();
    void store.reload();
    http
      .expectOne((r) => r.url === '/api/reports/employees')
      .flush({
        header: header(),
        sellers: [
          {
            employeeId: 'NV2',
            name: 'Bình',
            storeName: 'CH1',
            activeDays: 1,
            billCount: 2,
            discountAmount: 0,
            netRevenue: 200,
            quantitySold: 3,
            returnAmount: 0,
            salesAmount: 220,
          },
          {
            employeeId: 'NV1',
            name: 'An',
            storeName: 'CH1',
            activeDays: 1,
            billCount: 1,
            discountAmount: 0,
            netRevenue: 100,
            quantitySold: 1,
            returnAmount: 0,
            salesAmount: 110,
          },
        ],
      });
    await flush();
    expect(store.hasCashiers()).toBe(false);
    expect(store.sellers().map((s) => s.name)).toEqual(['An', 'Bình']);
    expect(store.tiles()?.['sellers'].value).toBe('2');
    await store.export();
    const request = save.mock.calls[0][0] as ReportExportRequest;
    expect(request.sheets!.map((s) => s.name)).toEqual(['Người bán']);
    expect(request.filterLines).toContain(
      'Không có số liệu ca thu ngân (cần quyền xem quỹ tiền mặt)',
    );
  });
});
