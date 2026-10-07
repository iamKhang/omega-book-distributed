import { CanMatchFn, Routes, UrlSegment } from '@angular/router';

import { permissionGuard } from '../access/permission.guard';
import { APP_NAME } from '../config/client-info';
import { Area, FEATURES, areaOf, fullTitle } from './features';

export type PageLoader = NonNullable<Routes[number]['loadComponent']>;

/**
 * Route cho các màn hình của một nhóm (thứ tự, đường dẫn, quyền theo `FEATURES`). Mọi màn hình của
 * nhóm (lọc theo `keys`) đều phải có trang trong `pages`: thiếu là lỗi ngay khi nạp route, không
 * còn trang "đang chuyển".
 */
export function featureRoutes(
  area: Area,
  pages: Readonly<Record<string, PageLoader>>,
  keys: ((key: string) => boolean) | null = null,
): Routes {
  const features = areaFeatures(area, keys);
  const missing = features.filter((feature) => !pages[feature.key]).map((f) => f.key);
  const extra = Object.keys(pages).filter((key) => !features.some((f) => f.key === key));
  if (missing.length > 0 || extra.length > 0) {
    throw new Error(
      `Route nhóm ${area}: thiếu trang ${missing.join(', ') || '—'}, thừa ${extra.join(', ') || '—'}`,
    );
  }
  return features.map((feature) => ({
    path: feature.path,
    title: `${fullTitle(feature)} · ${APP_NAME}`,
    canMatch: [permissionGuard],
    data: { anyOf: feature.anyOf, feature: feature.key },
    loadComponent: pages[feature.key],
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
