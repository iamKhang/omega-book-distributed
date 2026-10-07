import { Routes } from '@angular/router';

import { authGuard, guestGuard } from './core/auth/auth.guards';
import { APP_NAME } from './core/config/client-info';
import { areaPartMatch } from './core/layout/feature-routes';
import { ORDER_FEATURES, PROMOTION_FEATURES } from './core/layout/features';
import { Shell } from './core/layout/shell';

/**
 * Route gốc: /login (chưa đăng nhập) và khung ứng dụng với các nhóm màn hình nạp lười
 * (features/<nhóm>/<nhóm>.routes.ts). Quyền từng màn hình đặt trong core/layout/features.ts.
 */
export const routes: Routes = [
  {
    path: 'login',
    canMatch: [guestGuard],
    loadChildren: () => import('./features/login/login.routes'),
  },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    canActivateChild: [authGuard],
    children: [
      { path: '', pathMatch: 'full', loadChildren: () => import('./features/home/home.routes') },
      // Đơn bán, đổi trả, hoàn tiền cùng nhóm menu Bán hàng nhưng ở thư mục features/orders
      {
        path: 'sales',
        canMatch: [areaPartMatch('SALES', ORDER_FEATURES)],
        loadChildren: () => import('./features/orders/orders.routes'),
      },
      { path: 'sales', loadChildren: () => import('./features/sales/sales.routes') },
      // Khuyến mãi, voucher cùng nhóm menu Hàng hoá nhưng ở thư mục features/promotions
      {
        path: 'catalog',
        canMatch: [areaPartMatch('CATALOG', PROMOTION_FEATURES)],
        loadChildren: () => import('./features/promotions/promotions.routes'),
      },
      { path: 'catalog', loadChildren: () => import('./features/catalog/catalog.routes') },
      { path: 'purchasing', loadChildren: () => import('./features/purchasing/purchasing.routes') },
      { path: 'inventory', loadChildren: () => import('./features/inventory/inventory.routes') },
      { path: 'cash', loadChildren: () => import('./features/cash/cash.routes') },
      { path: 'reports', loadChildren: () => import('./features/reports/reports.routes') },
      { path: 'staff', loadChildren: () => import('./features/staff/staff.routes') },
      { path: 'admin', loadChildren: () => import('./features/admin/admin.routes') },
      // Giao diện (của người dùng trên máy này, không cần quyền)
      { path: 'appearance', loadChildren: () => import('./features/settings/settings.routes') },
      {
        path: '**',
        title: `Không tìm thấy trang · ${APP_NAME}`,
        loadComponent: () => import('./shared/ui/not-found').then((m) => m.NotFound),
      },
    ],
  },
];
