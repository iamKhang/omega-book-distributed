import { Routes } from '@angular/router';

import { permissionGuard } from '../../core/access/permission.guard';
import { APP_NAME } from '../../core/config/client-info';
import { featureRoutes } from '../../core/layout/feature-routes';
import { ORDER_FEATURES } from '../../core/layout/features';

/**
 * Nhóm "Bán hàng": Bán hàng, Khách hàng. Đơn bán, đổi trả, hoàn tiền cùng nhóm menu
 * nhưng nằm ở features/orders (app.routes.ts).
 */
const routes: Routes = [
  ...featureRoutes(
    'SALES',
    {
      SALES: () => import('./pages/sales-page').then((m) => m.SalesPage),
      CUSTOMERS: () => import('./pages/customers-page').then((m) => m.CustomersPage),
    },
    (key) => !ORDER_FEATURES.includes(key),
  ),
  // Lịch sử mua hàng của một khách (chỉ bản web): cùng quyền với hoá đơn, đơn đổi trả
  {
    path: 'customers/:id',
    title: `Lịch sử mua hàng · Bán hàng · ${APP_NAME}`,
    canMatch: [permissionGuard],
    data: { anyOf: ['BILL_VIEW', 'RETURN_VIEW'], feature: 'CUSTOMERS' },
    loadComponent: () => import('./pages/customer-history-page').then((m) => m.CustomerHistoryPage),
  },
];

export default routes;
