import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { StocktakeControllerService } from '../../../core/api/endpoints/stocktake-controller/stocktake-controller.service';
import type { StocktakeDto, StocktakeSearchParams } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocFilterValue, NO_DOC_FILTERS, docParams } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { stocktakeStatusLabel } from '../../../shared/utils/stock-text';
import { balanceProblem } from './count-sheet';

export const NOT_MINE_COUNT = 'Chỉ đếm được ở cửa hàng của mình';
export const NO_BALANCE = 'Không có quyền cân bằng kho ở cửa hàng này';
export const NO_CANCEL = 'Không có quyền huỷ phiếu kiểm kê ở cửa hàng này';

export function isOpen(stocktake: StocktakeDto | null | undefined): boolean {
  return stocktake?.status === 'OPEN';
}

interface StocktakesState {
  /** Hộp thoại mở phiếu đang mở. */
  opening: boolean;
  /** Phiếu của bảng đếm đang mở. */
  counting: StocktakeDto | null;
  loading: boolean;
}

/**
 * Kiểm kê (StocktakesView của máy quầy): mở phiếu (toàn bộ, theo loại hoặc danh sách mã), đếm hàng
 * (STOCKTAKE_COUNT, ở cửa hàng mình), cân bằng kho theo chênh lệch lúc đếm hoặc huỷ phiếu
 * (STOCKTAKE_BALANCE).
 */
export const StocktakesStore = signalStore(
  withState<StocktakesState>({ opening: false, counting: null, loading: false }),
  withProps(() => {
    const api = inject(StocktakeControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<StocktakeDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.stocktakeSearch(
              docParams(query.text, query.filters, page, size) as StocktakeSearchParams,
              { context: silentErrors() },
            ),
          ),
        ),
      NO_DOC_FILTERS,
    );
    return {
      _api: api,
      _notifier: notifier,
      _scope: inject(StoreScope),
      list,
      detail: new DocumentDetail<StocktakeDto>(
        (id) => firstValueFrom(api.stocktakeGet(id, { context: silentErrors() })),
        (s) => s.stocktakeId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => {
    const notifier = store._notifier;
    const api = store._api;
    const options = { context: silentErrors() };

    /** Đọc lại phiếu mới nhất; còn đang kiểm thì trả về, không thì báo. */
    async function reloadOpen(shown: StocktakeDto): Promise<StocktakeDto | null> {
      const id = shown.stocktakeId!;
      try {
        const fresh = await firstValueFrom(api.stocktakeGet(id, options));
        store.detail.display(fresh);
        if (!isOpen(fresh)) {
          notifier.warn(`Phiếu ${id} không còn đang kiểm (${stocktakeStatusLabel(fresh.status)})`);
          void store.list.reload();
          return null;
        }
        return fresh;
      } catch (error) {
        notifier.error('Không tải được phiếu kiểm kê', toProblem(error).message);
        return null;
      }
    }

    return {
      open(stocktake: StocktakeDto): void {
        if (stocktake.stocktakeId) {
          void store.detail.show(stocktake.stocktakeId);
        }
      },

      canCount(stocktake: StocktakeDto): boolean {
        return store._scope.isHome(stocktake.storeId);
      },

      canBalance(stocktake: StocktakeDto): boolean {
        return store._scope.canAt('STOCKTAKE_BALANCE', stocktake.storeId);
      },

      startOpen(): void {
        patchState(store, { opening: true });
      },

      closeOpen(): void {
        patchState(store, { opening: false });
      },

      async opened(stocktake: StocktakeDto): Promise<void> {
        patchState(store, { opening: false });
        notifier.success(
          `Đã mở phiếu ${stocktake.stocktakeId} với ${stocktake.lineCount} sản phẩm`,
        );
        await store.detail.created(stocktake);
      },

      async startCount(shown: StocktakeDto): Promise<void> {
        if (store.loading() || store.counting()) {
          return;
        }
        patchState(store, { loading: true });
        try {
          const fresh = await reloadOpen(shown);
          if (fresh) {
            patchState(store, { counting: fresh });
          }
        } finally {
          patchState(store, { loading: false });
        }
      },

      /** Bảng đếm đã lưu: hiện số mới ở chi tiết và danh sách. */
      countSaved(stocktake: StocktakeDto): void {
        store.detail.display(stocktake);
        void store.list.reload();
      },

      closeCount(): void {
        patchState(store, { counting: null });
      },

      /**
       * Chuẩn bị cân bằng: đọc lại phiếu, kiểm tra nguyên nhân lệch và số đếm. Trả về phiếu mới nhất
       * để hỏi xác nhận, `null` nếu chưa cân bằng được (đã báo).
       */
      async prepareBalance(shown: StocktakeDto): Promise<StocktakeDto | null> {
        if (store.loading()) {
          return null;
        }
        patchState(store, { loading: true });
        try {
          const fresh = await reloadOpen(shown);
          if (!fresh) {
            return null;
          }
          const problem = balanceProblem(fresh);
          if (problem) {
            notifier.warn('Chưa cân bằng được kho', problem);
            return null;
          }
          return fresh;
        } finally {
          patchState(store, { loading: false });
        }
      },

      balance(stocktake: StocktakeDto): Promise<StocktakeDto | null> {
        const id = stocktake.stocktakeId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.stocktakeBalance(id, options)),
          `Đã cân bằng kho theo phiếu ${id}`,
          'Không cân bằng được kho',
        );
      },

      cancel(stocktake: StocktakeDto): Promise<StocktakeDto | null> {
        const id = stocktake.stocktakeId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.stocktakeCancel(id, options)),
          `Đã huỷ phiếu ${id}`,
          'Không huỷ được phiếu',
        );
      },
    };
  }),
);
