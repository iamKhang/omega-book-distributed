import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/**
 * Nhóm "Quản trị hệ thống": Cửa hàng, Máy quầy web, Cài đặt hệ thống, Thông tin doanh nghiệp,
 * Phiên bản máy quầy (StoresView, SystemSettingsView, CompanyInfoView, ClientReleasesView của máy
 * quầy JavaFX; Máy quầy web chỉ có ở bản web).
 */
const routes: Routes = featureRoutes('SYSTEM', {
  STORES: () => import('./pages/stores-page').then((m) => m.StoresPage),
  DEVICES: () => import('./pages/devices-page').then((m) => m.DevicesPage),
  SYSTEM_SETTINGS: () => import('./pages/settings-page').then((m) => m.SettingsPage),
  COMPANY_INFO: () => import('./pages/company-page').then((m) => m.CompanyPage),
  CLIENT_RELEASES: () => import('./pages/releases-page').then((m) => m.ReleasesPage),
});

export default routes;
