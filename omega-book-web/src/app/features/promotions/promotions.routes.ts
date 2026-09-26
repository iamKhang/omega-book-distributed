import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';
import { PROMOTION_FEATURES } from '../../core/layout/features';

/**
 * Khuyến mãi và voucher (W5), trong nhóm menu "Hàng hoá" (/catalog/...): Chương trình khuyến mãi,
 * Voucher.
 */
const routes: Routes = featureRoutes(
  'CATALOG',
  {
    PROMOTIONS: () => import('./pages/promotions-page').then((m) => m.PromotionsPage),
    VOUCHERS: () => import('./pages/vouchers-page').then((m) => m.VouchersPage),
  },
  (key) => PROMOTION_FEATURES.includes(key),
);

export default routes;
