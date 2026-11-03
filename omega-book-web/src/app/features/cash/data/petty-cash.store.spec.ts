import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';

import type { Permission, PettyCashDto } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { accessOf, loginResponse } from '../../../core/testing';
import { NO_PETTY_FILTERS, PettyCashStore, pettyParams, pettyTable } from './petty-cash.store';

const flush = async () => {
  for (let i = 0; i < 5; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length > 0 ? 1 : 0,
});
const SLIP: PettyCashDto = {
  pettyCashId: 'PC251220260001',
  kind: 'CASH_OUT',
  category: 'OFFICE_SUPPLIES',
  categoryLabel: 'Mua văn phòng phẩm',
  amount: 250000,
  reason: 'Mua giấy in',
  status: 'DONE',
  storeId: 'ST001',
  sessionOpen: true,
  createdAt: '2026-12-25T09:00:00',
};

describe('Phiếu thu chi (store)', () => {
  let http: HttpTestingController;
  let messages: MessageService;
  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary}${m.detail ? ' | ' + m.detail : ''}`);

  function setup(stores: Record<string, Permission[]>) {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        PettyCashStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores)));
  }

  afterEach(() => http?.verify());

  it('tham số lọc', () => {
    expect(
      pettyParams(
        {
          text: ' giấy ',
          filters: {
            ...NO_PETTY_FILTERS,
            kind: 'CASH_OUT',
            category: 'SHIPPING',
            status: 'DONE',
            storeId: 'ST001',
            from: '2026-12-01',
          },
        },
        1,
        20,
      ),
    ).toEqual({
      q: 'giấy',
      kind: 'CASH_OUT',
      category: 'SHIPPING',
      status: 'DONE',
      storeId: 'ST001',
      from: '2026-12-01',
      page: 1,
      size: 20,
    });
  });

  it('danh sách tải cùng tổng chi / tổng thu theo cùng bộ lọc', async () => {
    setup({ ST001: ['PETTY_CASH_VIEW'] });
    const store = TestBed.inject(PettyCashStore);
    const loading = store.list.setFilters({ kind: 'CASH_OUT' });
    await flush();
    const summary = http.expectOne((r) => r.url === '/api/petty-cash/summary');
    expect(summary.request.params.get('kind')).toBe('CASH_OUT');
    expect(summary.request.params.has('page')).toBe(false);
    summary.flush({ outCount: 1, outTotal: 250000, inCount: 0, inTotal: 0, voidedCount: 0 });
    const list = http.expectOne((r) => r.url === '/api/petty-cash');
    expect(list.request.params.get('kind')).toBe('CASH_OUT');
    list.flush(page([SLIP]));
    await loading;
    expect(store.list.items()).toHaveLength(1);
    expect(store.summary()?.outTotal).toBe(250000);
  });

  it('huỷ phiếu gửi lí do', async () => {
    setup({ ST001: ['PETTY_CASH_VIEW', 'PETTY_CASH_APPROVE'] });
    const store = TestBed.inject(PettyCashStore);
    const done = store.voidSlip('PC251220260001', 'Lập nhầm');
    const request = http.expectOne({ method: 'POST', url: '/api/petty-cash/PC251220260001/void' });
    expect(request.request.body).toEqual({ reason: 'Lập nhầm' });
    request.flush({ ...SLIP, status: 'VOIDED', voidReason: 'Lập nhầm' });
    await flush();
    http.match((r) => r.url.startsWith('/api/petty-cash')).forEach((r) => r.flush(page([])));
    expect((await done)?.status).toBe('VOIDED');
    expect(added()).toContain('success: Đã huỷ phiếu PC251220260001');
  });

  it('bảng Excel', () => {
    const table = pettyTable([SLIP, { ...SLIP, pettyCashId: 'PT1', kind: 'CASH_IN' }]);
    expect(table.fileName).toBe('PhieuThuChi.xlsx');
    expect(table.columns?.[3]).toEqual({ name: 'Số tiền', format: 'MONEY' });
    expect(table.rows?.map((r) => r[1])).toEqual(['Phiếu chi', 'Phiếu thu']);
    expect(table.rows?.[0][13]).toBe('Đã ghi quỹ');
  });
});
