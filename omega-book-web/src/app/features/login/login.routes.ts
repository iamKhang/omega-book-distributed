import { Routes } from '@angular/router';

import { APP_NAME } from '../../core/config/client-info';

const routes: Routes = [
  {
    path: '',
    title: `Đăng nhập · ${APP_NAME}`,
    loadComponent: () => import('./pages/login-page').then((m) => m.LoginPage),
  },
];

export default routes;
