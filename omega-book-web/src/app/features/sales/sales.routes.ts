import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/** Nhóm "Bán hàng": màn hình Bán hàng (W1); các màn hình chưa chuyển mở trang "đang chuyển". */
const routes: Routes = featureRoutes('SALES', {
  SALES: () => import('./pages/sales-page').then((m) => m.SalesPage),
});

export default routes;
