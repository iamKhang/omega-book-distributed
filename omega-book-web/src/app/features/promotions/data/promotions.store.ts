import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { PromotionControllerService } from '../../../core/api/endpoints/promotion-controller/promotion-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type {
  PromotionDetailDto,
  PromotionKind,
  PromotionSearchParams,
  PromotionStatus,
  PromotionSummaryDto,
  StoreDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import type { PromotionEditing } from '../components/promotion-editor';
import { promotionEditable, promotionStatusLabel } from './promo-labels';
import { operating } from './store-choice';

export const NO_RIGHT = 'Cần quyền quản lí khuyến mãi ở mọi cửa hàng của chương trình';

export interface PromotionFilters {
  readonly kind: PromotionKind | null;
  readonly status: PromotionStatus | null;
  readonly storeId: string | null;
}

export const NO_PROMOTION_FILTERS: PromotionFilters = { kind: null, status: null, storeId: null };

interface PromotionsState {
  stores: StoreDto[];
  editing: PromotionEditing | null;
  opening: boolean;
}

/**
 * Chương trình khuyến mãi (PromotionsView của máy quầy): khuyến mãi sản phẩm và khuyến mãi hoá
 * đơn; lưu nháp, kích hoạt (kèm cảnh báo dưới giá vốn, trùng chương trình), dừng có lí do, xoá
 * nháp. Thao tác cần quyền quản lí khuyến mãi ở mọi cửa hàng của chương trình.
 */
export const PromotionsStore = signalStore(
  withState<PromotionsState>({ stores: [], editing: null, opening: false }),
  withProps(() => {
    const api = inject(PromotionControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<PromotionSummaryDto, PromotionFilters>(async (query, page, size) => {
      const params: PromotionSearchParams = { page, size };
      if (query.text) params.q = query.text;
      if (query.filters.kind) params.kind = query.filters.kind;
      if (query.filters.status) params.status = query.filters.status;
      if (query.filters.storeId) params.storeId = query.filters.storeId;
      return toPage(await firstValueFrom(api.promotionSearch(params, { context: silentErrors() })));
    }, NO_PROMOTION_FILTERS);
    return {
      _api: api,
      _notifier: notifier,
      _access: inject(AccessService),
      _storesApi: inject(StockControllerService),
      list,
      detail: new DocumentDetail<PromotionDetailDto>(
        (id) => firstValueFrom(api.promotionGet(id, { context: silentErrors() })),
        (d) => d.promotion?.promotionId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => {
    const api = store._api;
    const notifier = store._notifier;
    const options = { context: silentErrors() };

    async function loadStores(): Promise<StoreDto[]> {
      const stores = await firstValueFrom(store._storesApi.stockStores(options));
      patchState(store, { stores });
      return stores;
    }

    return {
      init(): void {
        void store.list.searchNow();
        loadStores().catch((error) =>
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message),
        );
      },

      open(item: PromotionSummaryDto): void {
        const id = item.promotion?.promotionId;
        if (id) {
          void store.detail.show(id);
        }
      },

      /** Có quyền quản lí ở mọi cửa hàng của chương trình (toàn chuỗi: mọi cửa hàng của chuỗi). */
      canManage(detail: PromotionDetailDto | null | undefined): boolean {
        if (!detail) {
          return false;
        }
        const can = (id: string | undefined) => store._access.canAt('PROMOTION_MANAGE', id);
        if (detail.allStores) {
          const all = store.stores();
          return all.length > 0 && all.every((s) => can(s.storeId));
        }
        return (detail.stores ?? []).every((s) => can(s.storeId));
      },

      async startCreate(kind: PromotionKind): Promise<void> {
        if (store.opening() || store.editing()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const stores = await loadStores();
          patchState(store, { editing: { kind, detail: null, stores: operating(stores) } });
        } catch (error) {
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      /** Đọc lại chương trình (có thể vừa đổi ở máy khác) rồi mở hộp thoại sửa. */
      async startEdit(shown: PromotionDetailDto): Promise<void> {
        const id = shown.promotion?.promotionId;
        if (!id || store.opening() || store.editing()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const [detail, stores] = await Promise.all([
            firstValueFrom(api.promotionGet(id, options)),
            loadStores(),
          ]);
          store.detail.display(detail);
          if (!promotionEditable(detail.status)) {
            notifier.warn(
              `Chương trình ${id} không còn sửa được (${promotionStatusLabel(detail.status)})`,
            );
            void store.list.reload();
            return;
          }
          const keep = (detail.stores ?? []).map((s) => s.storeId!);
          patchState(store, {
            editing: {
              kind: detail.promotion?.kind ?? 'PRODUCT',
              detail,
              stores: operating(stores, keep),
            },
          });
        } catch (error) {
          notifier.error('Không tải được chương trình', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      closeEditor(): void {
        patchState(store, { editing: null });
      },

      async saved(result: { detail: PromotionDetailDto; created: boolean }): Promise<void> {
        patchState(store, { editing: null });
        const id = result.detail.promotion?.promotionId;
        if (result.created) {
          notifier.success(`Đã lưu nháp chương trình ${id}. Bấm "Kích hoạt" để áp dụng`);
          await store.detail.created(result.detail);
        } else {
          notifier.success(`Đã lưu chương trình ${id}`);
          store.detail.display(result.detail);
          void store.list.reload();
        }
      },

      activate(detail: PromotionDetailDto): Promise<PromotionDetailDto | null> {
        const id = detail.promotion!.promotionId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.promotionActivate(id, options)),
          `Đã kích hoạt chương trình ${id}`,
          'Không kích hoạt được',
        );
      },

      stop(detail: PromotionDetailDto, reason: string): Promise<PromotionDetailDto | null> {
        const id = detail.promotion!.promotionId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.promotionStop(id, { reason }, options)),
          `Đã dừng chương trình ${id}`,
          'Không dừng được',
        );
      },

      async remove(detail: PromotionDetailDto): Promise<void> {
        const id = detail.promotion!.promotionId!;
        if (store.detail.acting()) {
          return;
        }
        store.detail.acting.set(true);
        try {
          await firstValueFrom(api.promotionDelete(id, options));
          store.detail.close();
          notifier.success(`Đã xoá chương trình nháp ${id}`);
          void store.list.reload();
        } catch (error) {
          notifier.error('Không xoá được', toProblem(error).message);
          void store.detail.refresh(id);
        } finally {
          store.detail.acting.set(false);
        }
      },
    };
  }),
);
