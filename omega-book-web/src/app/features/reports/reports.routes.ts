import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/**
 * Nhóm "Thống kê" (W7): doanh thu, hàng hoá, khuyến mãi, voucher, khách hàng, nhân viên. chart.js
 * chỉ nạp khi trang vẽ biểu đồ đầu tiên (components/chart-setup.ts).
 */
const routes: Routes = featureRoutes('REPORTS', {
  SALES_REPORT: () => import('./pages/sales-report-page').then((m) => m.SalesReportPage),
  PRODUCT_REPORT: () => import('./pages/product-report-page').then((m) => m.ProductReportPage),
  PROMOTION_REPORT: () =>
    import('./pages/campaign-report-pages').then((m) => m.PromotionReportPage),
  VOUCHER_REPORT: () => import('./pages/campaign-report-pages').then((m) => m.VoucherReportPage),
  CUSTOMER_REPORT: () => import('./pages/people-report-pages').then((m) => m.CustomerReportPage),
  EMPLOYEE_REPORT: () => import('./pages/people-report-pages').then((m) => m.EmployeeReportPage),
});

export default routes;
