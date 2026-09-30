import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import { TransferControllerService } from '../../../core/api/endpoints/transfer-controller/transfer-controller.service';
import type {
  StoreDto,
  TransferDto,
  TransferSearchParams,
  TransferStatus,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocFilterValue, NO_DOC_FILTERS, docParams } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { transferStatusLabel } from '../../../shared/utils/stock-text';
import { StoresList } from '../../../shared/utils/stores-list';

export const NOT_RECEIVER = 'Chỉ cửa hàng nhận mới xác nhận nhận hàng';
export const NOT_SENDER = 'Chỉ cửa hàng chuyển mới huỷ được phiếu';

export function inTransit(transfer: TransferDto | null | undefined): boolean {
  return transfer?.status === ('IN_TRANSIT' satisfies TransferStatus);
}

interface TransfersState {
  /** Cửa hàng nhận có thể chọn của hộp thoại lập phiếu, `null` khi đóng. */
  targets: StoreDto[] | null;
  opening: boolean;
  /** Phiếu của hộp thoại nhận hàng đang mở. */
  receiving: TransferDto | null;
}

/**
 * Chuyển kho (TransfersView của máy quầy): xuất chuyển hàng bán được sang cửa hàng khác trong chuỗi
 * (TRANSFER_CREATE), cửa hàng nhận xác nhận số thực nhận (TRANSFER_RECEIVE), cửa hàng chuyển huỷ
 * phiếu đang chuyển (TRANSFER_CANCEL) để nhập lại kho.
 */
export const TransfersStore = signalStore(
  withState<TransfersState>({ targets: null, opening: false, receiving: null }),
  withProps(() => {
    const api = inject(TransferControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<TransferDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.transferSearch(
              docParams(query.text, query.filters, page, size) as TransferSearchParams,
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
      _stores: new StoresList(inject(StockControllerService), notifier),
      list,
      detail: new DocumentDetail<TransferDto>(
        (id) => firstValueFrom(api.transferGet(id, { context: silentErrors() })),
        (t) => t.transferId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => {
    const notifier = store._notifier;
    const api = store._api;
    const options = { context: silentErrors() };
    return {
      open(transfer: TransferDto): void {
        if (transfer.transferId) {
          void store.detail.show(transfer.transferId);
        }
      },

      homeName(): string {
        return store._scope.homeName() ?? store._scope.home() ?? '';
      },

      canReceive(transfer: TransferDto): boolean {
        return store._scope.isHome(transfer.toStoreId);
      },

      canCancel(transfer: TransferDto): boolean {
        return store._scope.canAt('TRANSFER_CANCEL', transfer.fromStoreId);
      },

      async startCreate(): Promise<void> {
        if (store.opening() || store.targets()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const home = store._scope.home();
          const stores = (await store._stores.load()).filter(
            (s) => s.active !== false && s.storeId !== home,
          );
          if (stores.length === 0) {
            notifier.warn('Không có cửa hàng nào khác để chuyển hàng tới');
            return;
          }
          patchState(store, { targets: [...stores] });
        } catch (error) {
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      closeCreate(): void {
        patchState(store, { targets: null });
      },

      async created(transfer: TransferDto): Promise<void> {
        patchState(store, { targets: null });
        notifier.success(`Đã xuất chuyển ${transfer.transferId} đến ${transfer.toStoreName}`);
        await store.detail.created(transfer);
      },

      /** Tải lại phiếu (có thể vừa nhận hoặc huỷ ở máy khác) rồi mở bảng nhận hàng. */
      async startReceive(shown: TransferDto): Promise<void> {
        const id = shown.transferId;
        if (!id || store.opening() || store.receiving()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const transfer = await firstValueFrom(api.transferGet(id, options));
          store.detail.display(transfer);
          if (!inTransit(transfer)) {
            notifier.warn(
              `Phiếu ${id} không còn đang chuyển (${transferStatusLabel(transfer.status)})`,
            );
            void store.list.reload();
            return;
          }
          patchState(store, { receiving: transfer });
        } catch (error) {
          notifier.error('Không tải được phiếu chuyển', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      closeReceive(): void {
        patchState(store, { receiving: null });
      },

      received(transfer: TransferDto): void {
        patchState(store, { receiving: null });
        notifier.success(
          `Đã nhận hàng ${transfer.transferId}` +
            (transfer.shortage > 0 ? `, thiếu ${transfer.shortage} sản phẩm` : ''),
        );
        store.detail.display(transfer);
        void store.list.reload();
      },

      cancel(transfer: TransferDto, reason: string): Promise<TransferDto | null> {
        const id = transfer.transferId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.transferCancel(id, { reason }, options)),
          `Đã huỷ phiếu ${id}`,
          'Không huỷ được phiếu',
        );
      },
    };
  }),
);
