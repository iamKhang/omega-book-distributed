import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { TableExporter } from '../../../shared/utils/table-export';
import { RefundsStore } from './refunds.store';
import { refund } from './test-bills';

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));
const page = (content: unknown[], total = content.length) => ({
  content,
  page: 0,
  size: 50,
  totalElements: total,
  totalPages: 1,
});

describe('RefundsStore', () => {
  let http: HttpTestingController;
  let store: InstanceType<typeof RefundsStore>;
  let messages: MessageService;
  const exporter = { save: vi.fn() };

  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary} | ${m.detail ?? ''}`);

  beforeEach(async () => {
    exporter.save.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        RefundsStore,
        { provide: TableExporter, useValue: exporter },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    store = TestBed.inject(RefundsStore);
    void store.list.searchNow();
    const first = http.expectOne((r) => r.url === '/api/refunds');
    expect(first.request.params.get('status')).toBe('PENDING');
    first.flush(
      page([refund(), refund({ returnOrderId: 'DT002', amount: 20000, overdue: true })], 2),
    );
    await flush();
  });

  afterEach(() => http.verify());

  it('chỉ số của trang: số khoản, quá hạn, tổng tiền', () => {
    expect(store.total()).toBe(2);
    expect(store.overdue()).toBe(1);
    expect(store.amount()).toBe(70000);
    expect(store.pendingShown()).toBe(true);
    expect(store.summary()).toBe('2 khoản chờ hoàn, 1 khoản quá hạn trong trang');
  });

  it('ghi nhận đã chuyển khoản với mã giao dịch', async () => {
    store.open(store.list.items()[0]);
    store.showComplete(store.selected()!);
    const done = store.complete(' FT26356 ');
    const request = http.expectOne('/api/refunds/DT001/complete');
    expect(request.request.body).toEqual({ reference: 'FT26356' });
    request.flush(refund({ status: 'REFUNDED', reference: 'FT26356' }));
    await flush();
    http
      .expectOne((r) => r.url === '/api/refunds')
      .flush(page([refund({ returnOrderId: 'DT002' })]));
    expect((await done)?.status).toBe('REFUNDED');
    expect(store.completing()).toBeNull();
    expect(store.selected()?.reference).toBe('FT26356');
    expect(added()).toContain('success: Đã ghi nhận hoàn tiền cho đơn DT001 | ');
  });

  it('khoản đã được người khác hoàn: đóng chi tiết, tải lại', async () => {
    store.open(store.list.items()[0]);
    store.showComplete(store.selected()!);
    const done = store.complete('FT1');
    http
      .expectOne('/api/refunds/DT001/complete')
      .flush(
        { status: 409, title: 'x', code: 'REFUND_NOT_PENDING', detail: 'Khoản đã được hoàn' },
        { status: 409, statusText: 'x' },
      );
    await flush();
    http.expectOne((r) => r.url === '/api/refunds').flush(page([]));
    expect(await done).toBeNull();
    expect(store.detailOpen()).toBe(false);
    expect(store.completing()).toBeNull();
    expect(added().at(-1)).toBe('error: Không thể ghi nhận hoàn tiền | Khoản đã được hoàn');
  });

  it('đổi trạng thái lọc, xuất Excel mọi trang', async () => {
    store.setStatus('REFUNDED');
    const request = http.expectOne((r) => r.url === '/api/refunds');
    expect(request.request.params.get('status')).toBe('REFUNDED');
    request.flush(page([refund({ status: 'REFUNDED' })]));
    await flush();
    expect(store.pendingShown()).toBe(false);
    const done = store.export();
    const all = http.expectOne((r) => r.url === '/api/refunds' && r.params.get('size') === '200');
    expect(all.request.params.get('status')).toBe('REFUNDED');
    all.flush({ ...page([refund({ status: 'REFUNDED' })]), size: 200 });
    await done;
    expect(exporter.save).toHaveBeenCalledWith(expect.anything(), 'DaHoanTien.xlsx');
    expect(added().at(-1)).toBe('success: Đã xuất 1 khoản ra DaHoanTien.xlsx | ');
  });
});
