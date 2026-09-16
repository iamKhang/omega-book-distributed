import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/**
 * Nhóm "Bán hàng": Bán hàng (W1), Khách hàng (W2); các màn hình chưa chuyển mở trang "đang
 * chuyển".
 */
const routes: Routes = featureRoutes('SALES', {
  SALES: () => import('./pages/sales-page').then((m) => m.SalesPage),
  CUSTOMERS: () => import('./pages/customers-page').then((m) => m.CustomersPage),
});

export default routes;
