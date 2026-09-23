import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { PurchaseOrderControllerService } from '../../../core/api/endpoints/purchase-order-controller/purchase-order-controller.service';
import { SupplierControllerService } from '../../../core/api/endpoints/supplier-controller/supplier-controller.service';
import type {
  GoodsReceiptDto,
  PurchaseOrderDto,
  PurchaseOrderSearchParams,
  PurchaseOrderStatus,
  SupplierDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatMoney } from '../../../shared/pipes/format';
import { DocFilterValue, NO_DOC_FILTERS, docParams } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { orderStatusLabel } from '../../../shared/utils/stock-text';
import { ReceiveFlow } from './receive-flow';

/** Hộp thoại lập / sửa đơn nháp đang mở. */
export interface OrderEditorData {
  readonly suppliers: readonly SupplierDto[];
  /** Đơn nháp đang sửa, `null` khi lập mới. */
  readonly order: PurchaseOrderDto | null;
}

interface PurchaseOrdersState {
  editor: OrderEditorData | null;
  opening: boolean;
}

export const NOT_MINE = 'Chỉ cửa hàng lập đơn mới thao tác được trên đơn này';
export const NOT_MINE_RECEIVE = 'Chỉ cửa hàng đặt hàng mới nhận được hàng của đơn này';
export const RECEIVED_NO_CANCEL =
  'Đơn đã nhận hàng không huỷ được; dùng Đóng đơn khi nhà cung cấp không giao nốt';

export function is(
  order: PurchaseOrderDto | null | undefined,
  ...statuses: PurchaseOrderStatus[]
): boolean {
  return !!order?.status && statuses.includes(order.status);
}

/** Tổng số còn chờ giao và số đã đặt (cái). */
export function remaining(order: PurchaseOrderDto): { left: number; ordered: number } {
  const lines = order.lines ?? [];
  return {
    left: lines.reduce((sum, l) => sum + l.remainingQuantity, 0),
    ordered: lines.reduce((sum, l) => sum + l.quantity, 0),
  };
}

/**
 * Đơn đặt hàng nhà cung cấp (PurchaseOrdersView của máy quầy): nháp → đã đặt → nhận một hay nhiều
 * đợt → hoàn tất; đóng đơn đang nhận dở khi nhà cung cấp không giao nốt; huỷ đơn nháp hoặc đã đặt
 * chưa nhận lần nào. Cửa hàng trưởng lập, sửa, đặt, đóng, huỷ đơn của cửa hàng mình
 * (PURCHASE_ORDER_MANAGE); nhân viên nhận hàng (GOODS_RECEIPT_CREATE); kế toán chỉ xem. Máy chủ
 * kiểm tra lại mọi thao tác.
 */
export const PurchaseOrdersStore = signalStore(
  withState<PurchaseOrdersState>({ editor: null, opening: false }),
  withProps(() => {
    const api = inject(PurchaseOrderControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<PurchaseOrderDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.purchaseOrderSearch(
              docParams(query.text, query.filters, page, size) as PurchaseOrderSearchParams,
              { context: silentErrors() },
            ),
          ),
        ),
      NO_DOC_FILTERS,
    );
    return {
      _api: api,
      _suppliers: inject(SupplierControllerService),
      _notifier: notifier,
      _scope: inject(StoreScope),
      list,
      detail: new DocumentDetail<PurchaseOrderDto>(
        (id) => firstValueFrom(api.purchaseOrderGet(id, { context: silentErrors() })),
        (order) => order.purchaseOrderId,
        list,
        notifier,
      ),
      receive: new ReceiveFlow(api, notifier),
    };
  }),
  withMethods((store) => {
    const notifier = store._notifier;
    const api = store._api;
    const options = { context: silentErrors() };

    async function suppliers(): Promise<SupplierDto[]> {
      return firstValueFrom(store._suppliers.supplierList({}, options));
    }

    return {
      /** Đơn của cửa hàng gốc (chỉ cửa hàng lập đơn mới thao tác được). */
      mine(order: PurchaseOrderDto | null | undefined): boolean {
        return !!order && store._scope.isHome(order.storeId);
      },

      /** Huỷ được: đơn nháp, hoặc đã đặt mà chưa nhận lần nào. */
      cancellable(order: PurchaseOrderDto): boolean {
        return (
          store._scope.isHome(order.storeId) &&
          (is(order, 'DRAFT') || (order.receipts ?? []).length === 0)
        );
      },

      open(order: PurchaseOrderDto): void {
        if (order.purchaseOrderId) {
          void store.detail.show(order.purchaseOrderId);
        }
      },

      async startCreate(): Promise<void> {
        if (store.opening() || store.editor()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const list = await suppliers();
          if (list.length === 0) {
            notifier.warn('Chưa có nhà cung cấp nào, hãy thêm nhà cung cấp trước');
            return;
          }
          patchState(store, { editor: { suppliers: list, order: null } });
        } catch (error) {
          notifier.error('Không tải được danh sách nhà cung cấp', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      async startEdit(shown: PurchaseOrderDto): Promise<void> {
        const id = shown.purchaseOrderId;
        if (!id || store.opening() || store.editor()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const [list, order] = await Promise.all([
            suppliers(),
            firstValueFrom(api.purchaseOrderGet(id, options)),
          ]);
          if (order.status !== 'DRAFT') {
            notifier.warn(
              `Đơn ${id} không còn là nháp (${orderStatusLabel(order.status)}), không sửa được nữa`,
            );
            store.detail.display(order);
            void store.list.reload();
            return;
          }
          if (list.length === 0) {
            notifier.warn('Chưa có nhà cung cấp nào, hãy thêm nhà cung cấp trước');
            return;
          }
          patchState(store, { editor: { suppliers: list, order } });
        } catch (error) {
          notifier.error('Không tải được đơn đặt hàng', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      closeEditor(): void {
        patchState(store, { editor: null });
      },

      /** Hộp thoại đã lưu nháp. */
      async saved(order: PurchaseOrderDto): Promise<void> {
        const editing = store.editor()?.order ?? null;
        patchState(store, { editor: null });
        if (editing) {
          notifier.success(`Đã cập nhật đơn ${order.purchaseOrderId}`);
          store.detail.display(order);
          void store.list.reload();
        } else {
          notifier.success(`Đã lưu nháp đơn ${order.purchaseOrderId}. Bấm "Đặt hàng" để chốt đơn`);
          await store.detail.created(order);
        }
      },

      /** Câu hỏi trước khi đặt hàng. */
      placeQuestion(order: PurchaseOrderDto): string {
        return `Chốt đơn ${order.purchaseOrderId} gửi ${order.supplierName} với tổng tiền ${formatMoney(order.total)}? Sau khi đặt, đơn không sửa được nữa.`;
      },

      place(order: PurchaseOrderDto): Promise<PurchaseOrderDto | null> {
        const id = order.purchaseOrderId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.purchaseOrderPlace(id, options)),
          `Đã đặt hàng ${id}`,
          'Không đặt hàng được',
        );
      },

      cancel(order: PurchaseOrderDto, reason: string): Promise<PurchaseOrderDto | null> {
        const id = order.purchaseOrderId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.purchaseOrderCancel(id, { reason }, options)),
          `Đã huỷ đơn ${id}`,
          'Không huỷ được đơn',
        );
      },

      close(order: PurchaseOrderDto, reason: string): Promise<PurchaseOrderDto | null> {
        const id = order.purchaseOrderId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.purchaseOrderClose(id, { reason }, options)),
          `Đã đóng đơn ${id}`,
          'Không đóng được đơn',
        );
      },

      /** Câu hỏi lí do đóng đơn: số sản phẩm chưa giao sẽ không nhận nữa. */
      closeMessage(order: PurchaseOrderDto): string {
        return `Còn ${remaining(order).left} sản phẩm chưa giao sẽ không nhận nữa. Lí do đóng đơn:`;
      },

      startReceive(order: PurchaseOrderDto): Promise<void> {
        return store.receive.start(order.purchaseOrderId!);
      },

      /** Hộp thoại nhận hàng đã lập phiếu nhập kho. */
      received(receipt: GoodsReceiptDto): void {
        store.receive.close();
        notifier.success(`Đã lập phiếu nhập kho ${receipt.receiptId}`);
        if (receipt.purchaseOrderId) {
          void store.detail.refresh(receipt.purchaseOrderId);
        }
        void store.list.reload();
      },
    };
  }),
);
