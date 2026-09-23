import { Routes } from '@angular/router';

import { featureRoutes } from '../../core/layout/feature-routes';

/** Nhóm "Kho" (W4): tồn kho, thẻ kho, chuyển kho, kiểm kê, xuất huỷ. */
const routes: Routes = featureRoutes('INVENTORY', {
  STOCK_LEVELS: () => import('./pages/stock-levels-page').then((m) => m.StockLevelsPage),
  STOCK_CARD: () => import('./pages/stock-card-page').then((m) => m.StockCardPage),
  TRANSFERS: () => import('./pages/transfers-page').then((m) => m.TransfersPage),
  STOCKTAKES: () => import('./pages/stocktakes-page').then((m) => m.StocktakesPage),
  WRITE_OFFS: () => import('./pages/write-offs-page').then((m) => m.WriteOffsPage),
});

export default routes;
