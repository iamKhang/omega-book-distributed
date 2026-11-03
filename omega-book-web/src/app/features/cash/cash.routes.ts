import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/** Nhóm "Quỹ tiền mặt": ca thu ngân, phiếu thu chi, kết toán ngày, quầy, đối soát thanh toán, phiếu cũ. */
const routes: Routes = featureRoutes('CASH', {
  CASH_SESSIONS: () => import('./pages/cash-sessions-page').then((m) => m.CashSessionsPage),
  PETTY_CASH: () => import('./pages/petty-cash-page').then((m) => m.PettyCashPage),
  DAY_CLOSE: () => import('./pages/day-close-page').then((m) => m.DayClosePage),
  REGISTERS: () => import('./pages/registers-page').then((m) => m.RegistersPage),
  PAYMENT_TRANSACTIONS: () => import('./pages/payments-page').then((m) => m.PaymentsPage),
  LEGACY_CASH: () => import('./pages/legacy-cash-page').then((m) => m.LegacyCashPage),
});

export default routes;
