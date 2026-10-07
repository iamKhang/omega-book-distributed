import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';
import { PROMOTION_FEATURES } from '../../core/layout/features';

/**
 * Nhóm "Hàng hoá": Sản phẩm, Nhà cung cấp, Thương hiệu; khuyến mãi, voucher ở
 * features/promotions (app.routes.ts).
 */
const routes: Routes = featureRoutes(
  'CATALOG',
  {
    PRODUCTS: () => import('./pages/products-page').then((m) => m.ProductsPage),
    SUPPLIERS: () => import('./pages/suppliers-page').then((m) => m.SuppliersPage),
    BRANDS: () => import('./pages/brands-page').then((m) => m.BrandsPage),
  },
  (key) => !PROMOTION_FEATURES.includes(key),
);

export default routes;
