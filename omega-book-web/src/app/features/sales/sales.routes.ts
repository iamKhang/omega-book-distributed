import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';
import { ORDER_FEATURES } from '../../core/layout/features';

/**
 * Nhóm "Bán hàng": Bán hàng (W1), Khách hàng (W2). Đơn bán, đổi trả, hoàn tiền (W3) cùng nhóm menu
 * nhưng nằm ở features/orders (app.routes.ts).
 */
const routes: Routes = featureRoutes(
  'SALES',
  {
    SALES: () => import('./pages/sales-page').then((m) => m.SalesPage),
    CUSTOMERS: () => import('./pages/customers-page').then((m) => m.CustomersPage),
  },
  (key) => !ORDER_FEATURES.includes(key),
);

export default routes;
