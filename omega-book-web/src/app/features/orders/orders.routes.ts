import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';
import { ORDER_FEATURES } from '../../core/layout/features';

/**
 * Đơn bán, đổi trả, hoàn tiền (W3), trong nhóm menu "Bán hàng" (/sales/...): Quản lí đơn bán, Tạo
 * đơn đổi trả, Quản lí đơn đổi trả, Hoàn tiền.
 */
const routes: Routes = featureRoutes(
  'SALES',
  {
    BILLS: () => import('./pages/bills-page').then((m) => m.BillsPage),
    RETURN_CREATE: () => import('./pages/create-return-page').then((m) => m.CreateReturnPage),
    RETURNS: () => import('./pages/returns-page').then((m) => m.ReturnsPage),
    REFUNDS: () => import('./pages/refunds-page').then((m) => m.RefundsPage),
  },
  (key) => ORDER_FEATURES.includes(key),
);

export default routes;
