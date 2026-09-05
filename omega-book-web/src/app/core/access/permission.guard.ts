import { inject } from '@angular/core';
import { CanMatchFn, Route, Router } from '@angular/router';

import type { Permission } from '../api/model';
import { AuthService } from '../auth/auth.service';
import { Notifier } from '../errors/notifier';
import { AccessService } from './access.service';

export const FORBIDDEN_FEATURE = 'Tài khoản của bạn không thể sử dụng chức năng này';

/** Quyền cần có (một trong số) để vào route, đặt ở data.anyOf. */
export function anyOfData(route: Route): readonly Permission[] {
  const anyOf: unknown = route.data?.['anyOf'];
  return Array.isArray(anyOf) ? (anyOf as Permission[]) : [];
}

/**
 * Chặn route theo quyền (data.anyOf), không theo vai trò. Không đủ quyền thì báo như máy quầy và
 * về trang chủ. Máy chủ vẫn kiểm lại ở từng yêu cầu.
 */
export const permissionGuard: CanMatchFn = (route) => {
  const access = inject(AccessService);
  const router = inject(Router);
  if (!inject(AuthService).isAuthenticated()) {
    // canMatch chạy trước canActivate của khung: chưa đăng nhập thì về đăng nhập, nhớ trang định mở
    const url = router.currentNavigation()?.extractedUrl.toString() ?? '/';
    return router.createUrlTree(['/login'], { queryParams: url !== '/' ? { returnUrl: url } : {} });
  }
  if (access.canAny(anyOfData(route))) {
    return true;
  }
  inject(Notifier).warn('Không có quyền', FORBIDDEN_FEATURE);
  return router.createUrlTree(['/']);
};
