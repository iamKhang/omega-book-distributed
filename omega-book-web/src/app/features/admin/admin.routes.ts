import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/** Nhóm "Quản trị hệ thống": Máy quầy web làm ở W0, các màn hình khác ở W8. */
const routes: Routes = featureRoutes('SYSTEM', {
  DEVICES: () => import('./pages/devices-page').then((m) => m.DevicesPage),
});

export default routes;
