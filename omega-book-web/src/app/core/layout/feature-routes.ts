import { CanMatchFn, Routes, UrlSegment } from '@angular/router';

import { permissionGuard } from '../access/permission.guard';
import { APP_NAME } from '../config/client-info';
import { Area, FEATURES, areaOf, fullTitle } from './features';

/**
 * Route cho các màn hình của một nhóm. Màn hình chưa chuyển sang web mở trang "đang chuyển" cho
 * biết giai đoạn sẽ làm; `pages` thay bằng thành phần thật khi làm xong (ví dụ DEVICES).
 */
export function featureRoutes(
  area: Area,
  pages: Partial<Record<string, Routes[number]['loadComponent']>> = {},
  keys: ((key: string) => boolean) | null = null,
): Routes {
  return areaFeatures(area, keys).map((feature) => ({
    path: feature.path,
    title: `${fullTitle(feature)} · ${APP_NAME}`,
    canMatch: [permissionGuard],
    data: { anyOf: feature.anyOf, feature: feature.key },
    loadComponent:
      pages[feature.key] ?? (() => import('../../shared/ui/coming-soon').then((m) => m.ComingSoon)),
  }));
}

function areaFeatures(area: Area, keys: ((key: string) => boolean) | null) {
  return FEATURES.filter(
    (feature) => feature.area === area && (keys === null || keys(feature.key)),
  );
}

/**
 * Một nhóm menu chia cho hai thư mục tính năng (Bán hàng: `features/sales` và `features/orders`):
 * route của thư mục thứ hai chỉ khớp khi đường dẫn là một màn hình của nó, nên thư mục kia không
 * bị nạp khi không cần.
 */
export function areaPartMatch(area: Area, keys: readonly string[]): CanMatchFn {
  const root = areaOf(area).path;
  const paths = areaFeatures(area, (key) => keys.includes(key)).map((f) => f.path.split('/'));
  return (_route, segments: UrlSegment[]) => {
    const all = segments.map((segment) => segment.path);
    const rest = all[0] === root ? all.slice(1) : all;
    return paths.some(
      (path) => path.length === rest.length && path.every((part, i) => part === rest[i]),
    );
  };
}
