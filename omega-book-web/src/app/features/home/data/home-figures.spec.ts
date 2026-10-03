import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';

import type { Permission } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { accessOf, loginResponse } from '../../../core/testing';
import { HomeFigures, change, deltaText, today } from './home-figures';

const flush = async () => {
  for (let i = 0; i < 5; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};
const page = (total: number) => ({
  content: [],
  page: 0,
  size: 1,
  totalElements: total,
  totalPages: 1,
});

describe('Chỉ số hôm nay (trang chủ)', () => {
  let http: HttpTestingController;

  function setup(stores: Record<string, Permission[]>, chain: Permission[] = []) {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        HomeFigures,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    TestBed.inject(AuthService).login({ employeeId: 'NV1', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores, chain)));
  }

  afterEach(() => http?.verify());

  it('so với hôm qua', () => {
    expect(today(new Date(2026, 0, 5))).toBe('2026-01-05');
    expect(change(150, 100)).toBe(50);
    expect(change(1, 3)).toBe(-66.7);
    expect(change(5, 0)).toBeNull();
    expect(deltaText(12.5)).toBe('+12,5%');
    expect(deltaText(-3)).toBe('−3%');
    expect(deltaText(0)).toBe('0%');
  });

  it('chỉ hiện ô có quyền xem; ô tải hỏng ghi "Không tải được"', async () => {
    setup({ ST001: ['STOCK_VIEW'] }, ['RETURN_VIEW']);
    const home = TestBed.inject(HomeFigures);
    home.load();
    expect(home.figures().map((f) => f.id)).toEqual(['kpi-low-stock', 'kpi-returns']);
    const stock = http.expectOne((r) => r.url === '/api/stock/levels');
    expect(stock.request.params.get('storeId')).toBe('ST001');
    expect(stock.request.params.get('lowOnly')).toBe('true');
    stock.flush(page(7));
    http
      .expectOne((r) => r.url === '/api/returns')
      .flush({ status: 500, title: 'Lỗi' }, { status: 500, statusText: 'Lỗi' });
    await flush();
    expect(home.figures()).toMatchObject([
      { id: 'kpi-low-stock', value: '7', caption: 'sản phẩm dưới tồn tối thiểu', loading: false },
      { id: 'kpi-returns', value: '—', caption: 'Không tải được', loading: false },
    ]);
  });

  it('doanh số hôm nay so với hôm qua', async () => {
    setup({ ST001: ['REPORT_VIEW'] });
    const home = TestBed.inject(HomeFigures);
    home.load();
    const request = http.expectOne((r) => r.url === '/api/reports/sales');
    expect(request.request.params.get('from')).toBe(today());
    expect(request.request.params.get('compare')).toBe('PREVIOUS_PERIOD');
    request.flush({
      totals: { salesAmount: 300_000, billCount: 3 },
      compareTotals: { salesAmount: 200_000, billCount: 3 },
    });
    await flush();
    const [sales, bills] = home.figures();
    expect(sales).toMatchObject({ delta: 50, caption: 'so với hôm qua' });
    expect(sales.value.replace(/\u00a0/g, ' ')).toBe('300.000 ₫');
    expect(bills).toMatchObject({ value: '3', delta: 0 });
  });
});
