import { Routes } from '@angular/router';

import { authGuard, guestGuard } from './core/auth/auth.guards';
import { APP_NAME } from './core/config/client-info';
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
      { path: 'sales', loadChildren: () => import('./features/sales/sales.routes') },
      { path: 'catalog', loadChildren: () => import('./features/catalog/catalog.routes') },
      { path: 'purchasing', loadChildren: () => import('./features/purchasing/purchasing.routes') },
      { path: 'inventory', loadChildren: () => import('./features/inventory/inventory.routes') },
      { path: 'cash', loadChildren: () => import('./features/cash/cash.routes') },
      { path: 'reports', loadChildren: () => import('./features/reports/reports.routes') },
      { path: 'staff', loadChildren: () => import('./features/staff/staff.routes') },
      { path: 'admin', loadChildren: () => import('./features/admin/admin.routes') },
      {
        path: '**',
        title: `Không tìm thấy trang · ${APP_NAME}`,
        loadComponent: () => import('./shared/ui/not-found').then((m) => m.NotFound),
      },
    ],
  },
];
