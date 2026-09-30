import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/** Nhóm "Nhân sự" (W6): nhân viên, vai trò và quyền, phiên đăng nhập. */
const routes: Routes = featureRoutes('STAFF', {
  EMPLOYEES: () => import('./pages/employees-page').then((m) => m.EmployeesPage),
  ROLES: () => import('./pages/roles-page').then((m) => m.RolesPage),
  LOGIN_SESSIONS: () => import('./pages/login-sessions-page').then((m) => m.LoginSessionsPage),
});

export default routes;
