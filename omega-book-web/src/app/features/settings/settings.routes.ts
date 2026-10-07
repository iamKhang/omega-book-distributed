import { Routes } from '@angular/router';

import { APP_NAME } from '../../core/config/client-info';

/**
 * Cài đặt của người dùng trên máy này (không cần quyền): trang "Giao diện" (AppearancePage của
 * máy quầy JavaFX, mở từ menu người dùng hoặc tìm nhanh).
 */
const routes: Routes = [
  {
    path: '',
    title: `Giao diện · ${APP_NAME}`,
    loadComponent: () => import('./pages/appearance-page').then((m) => m.AppearancePage),
  },
];

export default routes;
