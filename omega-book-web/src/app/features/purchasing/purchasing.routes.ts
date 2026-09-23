import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/** Nhóm "Nhập hàng" (W4): đơn đặt hàng, phiếu nhập kho, trả hàng nhà cung cấp, công nợ. */
const routes: Routes = featureRoutes('PURCHASING', {
  PURCHASE_ORDERS: () => import('./pages/purchase-orders-page').then((m) => m.PurchaseOrdersPage),
  GOODS_RECEIPTS: () => import('./pages/goods-receipts-page').then((m) => m.GoodsReceiptsPage),
  SUPPLIER_RETURNS: () =>
    import('./pages/supplier-returns-page').then((m) => m.SupplierReturnsPage),
  PAYABLES: () => import('./pages/payables-page').then((m) => m.PayablesPage),
});

export default routes;
