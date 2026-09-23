import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { GoodsReceiptControllerService } from '../../../core/api/endpoints/goods-receipt-controller/goods-receipt-controller.service';
import { PurchaseOrderControllerService } from '../../../core/api/endpoints/purchase-order-controller/purchase-order-controller.service';
import type {
  GoodsReceiptDto,
  GoodsReceiptSearchParams,
  PurchaseOrderDto,
  PurchaseOrderStatus,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocFilterValue, NO_DOC_FILTERS, docParams } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { ReceiveFlow } from './receive-flow';

interface GoodsReceiptsState {
  /** Đơn đang chờ giao để chọn (hộp chọn đơn), `null` khi đóng. */
  waiting: PurchaseOrderDto[] | null;
  loadingWaiting: boolean;
}

/** Đơn đặt sớm nhất ở trên (theo ngày đặt, rồi mã). */
export function byOrderedAt(a: PurchaseOrderDto, b: PurchaseOrderDto): number {
  const left = a.orderedAt ?? a.createdAt ?? '';
  const right = b.orderedAt ?? b.createdAt ?? '';
  return left < right
    ? -1
    : left > right
      ? 1
      : (a.purchaseOrderId ?? '').localeCompare(b.purchaseOrderId ?? '');
}

/**
 * Phiếu nhập kho (GoodsReceiptsView của máy quầy): mỗi lần nhận hàng theo đơn là một phiếu; cộng
 * kho, tính lại giá vốn, ghi nợ nhà cung cấp. "Nhận hàng theo đơn" chọn một đơn đã đặt hoặc đang
 * nhận dở của cửa hàng mình rồi mở bảng nhận hàng.
 */
export const GoodsReceiptsStore = signalStore(
  withState<GoodsReceiptsState>({ waiting: null, loadingWaiting: false }),
  withProps(() => {
    const api = inject(GoodsReceiptControllerService);
    const orders = inject(PurchaseOrderControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<GoodsReceiptDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.goodsReceiptSearch(
              docParams(query.text, query.filters, page, size) as GoodsReceiptSearchParams,
              { context: silentErrors() },
            ),
          ),
        ),
      NO_DOC_FILTERS,
    );
    return {
      _orders: orders,
      _notifier: notifier,
      _scope: inject(StoreScope),
      list,
      detail: new DocumentDetail<GoodsReceiptDto>(
        (id) => firstValueFrom(api.goodsReceiptGet(id, { context: silentErrors() })),
        (receipt) => receipt.receiptId,
        list,
        notifier,
      ),
      receive: new ReceiveFlow(orders, notifier),
    };
  }),
  withMethods((store) => {
    const notifier = store._notifier;

    async function waitingOf(
      status: PurchaseOrderStatus,
      storeId: string,
    ): Promise<PurchaseOrderDto[]> {
      return collectPages<PurchaseOrderDto>(async (page) =>
        toPage(
          await firstValueFrom(
            store._orders.purchaseOrderSearch(
              { status, storeId, page, size: MAX_PAGE_SIZE },
              { context: silentErrors() },
            ),
          ),
        ),
      );
    }

    return {
      open(receipt: GoodsReceiptDto): void {
        if (receipt.receiptId) {
          void store.detail.show(receipt.receiptId);
        }
      },

      /** Đơn đã đặt hoặc đang nhận dở của cửa hàng, đặt sớm nhất ở trên. */
      async chooseOrder(): Promise<void> {
        const home = store._scope.home();
        if (store.loadingWaiting() || store.waiting() || !home) {
          return;
        }
        patchState(store, { loadingWaiting: true });
        try {
          const [ordered, receiving] = await Promise.all([
            waitingOf('ORDERED', home),
            waitingOf('RECEIVING', home),
          ]);
          const all = [...ordered, ...receiving].sort(byOrderedAt);
          if (all.length === 0) {
            notifier.info('Cửa hàng không có đơn đặt hàng nào đang chờ giao');
            return;
          }
          patchState(store, { waiting: all });
        } catch (error) {
          notifier.error('Không tải được đơn đặt hàng đang chờ giao', toProblem(error).message);
        } finally {
          patchState(store, { loadingWaiting: false });
        }
      },

      closeChooser(): void {
        patchState(store, { waiting: null });
      },

      chosen(order: PurchaseOrderDto): void {
        patchState(store, { waiting: null });
        if (order.purchaseOrderId) {
          void store.receive.start(order.purchaseOrderId);
        }
      },

      async received(receipt: GoodsReceiptDto): Promise<void> {
        store.receive.close();
        notifier.success(`Đã lập phiếu nhập kho ${receipt.receiptId}`);
        await store.detail.created(receipt);
      },
    };
  }),
);
