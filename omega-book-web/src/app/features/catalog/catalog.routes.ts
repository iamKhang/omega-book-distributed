import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/**
 * Nhóm "Hàng hoá": Sản phẩm, Nhà cung cấp, Thương hiệu (W2); các màn hình chưa chuyển mở trang
 * "đang chuyển".
 */
const routes: Routes = featureRoutes('CATALOG', {
  PRODUCTS: () => import('./pages/products-page').then((m) => m.ProductsPage),
  SUPPLIERS: () => import('./pages/suppliers-page').then((m) => m.SuppliersPage),
  BRANDS: () => import('./pages/brands-page').then((m) => m.BrandsPage),
});

export default routes;
