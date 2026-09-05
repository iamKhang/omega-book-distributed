import { Routes } from '@angular/router';

import { APP_NAME } from '../../core/config/client-info';

const routes: Routes = [
  {
    path: '',
    title: `Trang chủ · ${APP_NAME}`,
    loadComponent: () => import('./pages/home-page').then((m) => m.HomePage),
  },
];

export default routes;
