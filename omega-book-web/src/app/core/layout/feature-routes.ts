import { Routes } from '@angular/router';

import { permissionGuard } from '../access/permission.guard';
import { APP_NAME } from '../config/client-info';
import { Area, FEATURES, fullTitle } from './features';

/**
 * Route cho các màn hình của một nhóm. Màn hình chưa chuyển sang web mở trang "đang chuyển" cho
 * biết giai đoạn sẽ làm; `pages` thay bằng thành phần thật khi làm xong (ví dụ DEVICES).
 */
export function featureRoutes(
  area: Area,
  pages: Partial<Record<string, Routes[number]['loadComponent']>> = {},
): Routes {
  return FEATURES.filter((feature) => feature.area === area).map((feature) => ({
    path: feature.path,
    title: `${fullTitle(feature)} · ${APP_NAME}`,
    canMatch: [permissionGuard],
    data: { anyOf: feature.anyOf, feature: feature.key },
    loadComponent:
      pages[feature.key] ?? (() => import('../../shared/ui/coming-soon').then((m) => m.ComingSoon)),
  }));
}
