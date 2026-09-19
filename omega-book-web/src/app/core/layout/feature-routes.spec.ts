import { UrlSegment } from '@angular/router';

import { areaPartMatch, featureRoutes } from './feature-routes';
import { ORDER_FEATURES } from './features';

const segments = (url: string) => url.split('/').map((path) => new UrlSegment(path, {}));

describe('feature-routes', () => {
  it('chia nhóm Bán hàng cho hai thư mục tính năng', () => {
    const orders = featureRoutes('SALES', {}, (key) => ORDER_FEATURES.includes(key));
    const sales = featureRoutes('SALES', {}, (key) => !ORDER_FEATURES.includes(key));
    expect(orders.map((r) => r.path)).toEqual(['bills', 'returns/new', 'returns', 'refunds']);
    expect(sales.map((r) => r.path)).toEqual(['pos', 'customers']);
    expect(orders[0].data).toEqual({ anyOf: ['BILL_VIEW'], feature: 'BILLS' });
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
