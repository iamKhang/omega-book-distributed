import { UrlSegment } from '@angular/router';

import { PageLoader, areaPartMatch, featureRoutes } from './feature-routes';
import { FEATURES, ORDER_FEATURES, routeTrail } from './features';

const segments = (url: string) => url.split('/').map((path) => new UrlSegment(path, {}));

describe('feature-routes', () => {
  const page: PageLoader = () => Promise.resolve(class {});
  const pages = (keys: readonly string[]) => Object.fromEntries(keys.map((key) => [key, page]));

  it('chia nhóm Bán hàng cho hai thư mục tính năng', () => {
    const orders = featureRoutes('SALES', pages(ORDER_FEATURES), (key) =>
      ORDER_FEATURES.includes(key),
    );
    const sales = featureRoutes(
      'SALES',
      pages(['SALES', 'CUSTOMERS']),
      (key) => !ORDER_FEATURES.includes(key),
    );
    expect(orders.map((r) => r.path)).toEqual(['bills', 'returns/new', 'returns', 'refunds']);
    expect(sales.map((r) => r.path)).toEqual(['pos', 'customers']);
    expect(orders[0].data).toEqual({ anyOf: ['BILL_VIEW'], feature: 'BILLS' });
  });

  it('mọi màn hình phải có trang: thiếu hoặc thừa là lỗi (không còn trang "đang chuyển")', () => {
    expect(() => featureRoutes('SYSTEM', pages(['STORES', 'DEVICES']))).toThrowError(
      /thiếu trang SYSTEM_SETTINGS, COMPANY_INFO, CLIENT_RELEASES/,
    );
    expect(() => featureRoutes('CASH', pages(['CASH_SESSIONS', 'NOPE']))).toThrowError(/thừa NOPE/);
    const all = FEATURES.filter((f) => f.area === 'SYSTEM').map((f) => f.key);
    expect(featureRoutes('SYSTEM', pages(all)).map((r) => r.path)).toEqual([
      'stores',
      'devices',
      'settings',
      'company',
      'releases',
    ]);
  });

  it('route đơn hàng chỉ khớp đúng màn hình của nó', () => {
    const match = areaPartMatch('SALES', ORDER_FEATURES);
    const run = (url: string) => match({}, segments(url), {} as never);
    expect(run('sales/bills')).toBe(true);
    expect(run('sales/returns')).toBe(true);
    expect(run('sales/returns/new')).toBe(true);
    expect(run('sales/refunds')).toBe(true);
    expect(run('sales/pos')).toBe(false);
    expect(run('sales/customers')).toBe(false);
    expect(run('sales/returns/x')).toBe(false);
    expect(run('sales')).toBe(false);
  });
});

describe('routeTrail (vị trí trang trên thanh trên)', () => {
  it('nhóm và màn hình; màn hình con lấy đường dẫn khớp dài nhất', () => {
    expect(routeTrail('/')).toEqual(['Trang chủ']);
    expect(routeTrail('/inventory/stock?q=SP1')).toEqual(['Kho', 'Tồn kho']);
    expect(routeTrail('/sales/returns/new')).toEqual(['Bán hàng', 'Tạo đơn đổi trả']);
    expect(routeTrail('/sales/returns')).toEqual(['Bán hàng', 'Quản lí đơn đổi trả']);
    expect(routeTrail('/reports/sales/')).toEqual(['Thống kê', 'Doanh thu']);
    expect(routeTrail('/appearance')).toEqual(['Cài đặt', 'Giao diện']);
    expect(routeTrail('/khong-co')).toEqual([]);
  });
});
