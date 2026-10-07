import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { ReturnControllerService } from '../../../core/api/endpoints/return-controller/return-controller.service';
import type { PaymentMethod, ReturnOrderDto, ReturnOrderSummaryDto } from '../../../core/api/model';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { Problem, describe, toProblem } from '../../../core/errors/problem';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { NO_RETURN_FILTERS, ReturnFilters, returnParams } from './order-queries';
import { CASH_HINT } from './order-text';

interface ReturnsState {
  /** Đơn đang xem ở ngăn kéo chi tiết (đã tải đầy đủ), `null` khi đang tải. */
  selected: ReturnOrderDto | null;
  /** Mã đơn của dòng vừa mở (tô dòng, tiêu đề ngăn kéo). */
  selectedId: string | null;
  loadError: string | null;
  detailOpen: boolean;
  /** Đơn đang mở hộp thoại xác nhận. */
  approving: ReturnOrderDto | null;
  deciding: boolean;
  printing: boolean;
}

export const pending = (order: ReturnOrderDto | null | undefined) => order?.status === 'PENDING';
/** Xác nhận được: đơn đang chờ, không phải đơn hệ thống cũ. */
export const approvable = (order: ReturnOrderDto | null | undefined) =>
  pending(order) && !order!.legacy;

/** Lỗi do máy quầy (chưa đăng kí, bị thu hồi, quầy khác, quầy ngưng): như thanh toán của màn hình Bán hàng. */
export function deviceError(problem: Problem): boolean {
  switch (problem.code) {
    case 'DEVICE_NOT_REGISTERED':
    case 'DEVICE_REVOKED':
    case 'DEVICE_REGISTER_MISMATCH':
    case 'REGISTER_INACTIVE':
      return true;
    default:
      return false;
  }
}

/**
 * Quản lí đơn đổi trả (ReturnsView của máy quầy): tìm theo mã đơn, hoá đơn, khách; lọc loại, trạng
 * thái, hoàn tiền, ngày lập; chi tiết; xác nhận, từ chối đơn đang chờ (RETURN_APPROVE, máy chủ kiểm
 * lại tại cửa hàng lập đơn); in phiếu PDF ở mọi trạng thái. Khách trả thêm khi đổi hàng thì tiền vào
 * ca đang mở của quầy gắn với máy này (máy chủ lấy quầy theo cookie mã máy). Xác nhận hoặc từ chối
 * lỗi (người khác vừa xử lí, chưa mở ca...) thì tải lại danh sách và chi tiết.
 */
export const ReturnsStore = signalStore(
  withState<ReturnsState>({
    selected: null,
    selectedId: null,
    loadError: null,
    detailOpen: false,
    approving: null,
    deciding: false,
    printing: false,
  }),
  withProps(() => {
    const api = inject(ReturnControllerService);
    return {
      _api: api,
      _notifier: inject(Notifier),
      _printer: inject(PdfPrinter),
      _cash: inject(CashRegisterStore),
      _request: { load: 0 },
      list: new PagedList<ReturnOrderSummaryDto, ReturnFilters>(
        async (query, page, size) =>
          toPage(
            await firstValueFrom(
              api.returnSearch(returnParams(query.text, query.filters, page, size), {
                context: silentErrors(),
              }),
            ),
          ),
        NO_RETURN_FILTERS,
      ),
    };
  }),
  withMethods((store) => {
    const notifier = store._notifier;

    async function fetchQuietly(id: string): Promise<ReturnOrderDto | null> {
      try {
        return await firstValueFrom(store._api.returnGet(id, { context: silentErrors() }));
      } catch {
        return null;
      }
    }

    function display(order: ReturnOrderDto): void {
      if (store.selectedId() === order.returnOrderId) {
        patchState(store, { selected: order, loadError: null });
      }
    }

    /** Gọi máy chủ; lỗi thì tải lại danh sách và chi tiết rồi báo. */
    async function decide(
      id: string,
      call: () => Promise<ReturnOrderDto>,
      done: string,
      failed: string,
    ): Promise<ReturnOrderDto | null> {
      patchState(store, { deciding: true });
      try {
        const order = await call();
        notifier.success(done);
        display(order);
        void store.list.reload();
        return order;
      } catch (error) {
        const problem = toProblem(error);
        if (problem.status !== 401) {
          // Đơn có thể không còn trong trang đang lọc: vẫn hiện trạng thái mới nhất
          const fresh = await fetchQuietly(id);
          if (fresh) {
            display(fresh);
          }
          void store.list.reload();
        }
        if (deviceError(problem)) {
          notifier.warn('Máy này chưa thu tiền được', problem.message);
          void store._cash.refresh();
        } else if (
          problem.code === 'CASH_SESSION_REQUIRED' ||
          problem.code === 'REGISTER_REQUIRED'
        ) {
          notifier.error(failed, problem.message + CASH_HINT);
          void store._cash.refresh();
        } else {
          notifier.error(failed, problem.message);
        }
        return null;
      } finally {
        patchState(store, { deciding: false });
      }
    }

    return {
      /** Mở chi tiết rồi tải đơn đầy đủ. */
      async open(summary: ReturnOrderSummaryDto): Promise<void> {
        const id = summary.returnOrderId ?? '';
        const request = ++store._request.load;
        patchState(store, { selectedId: id, selected: null, loadError: null, detailOpen: true });
        try {
          const order = await firstValueFrom(store._api.returnGet(id, { context: silentErrors() }));
          if (request === store._request.load) {
            patchState(store, { selected: order });
          }
        } catch (error) {
          if (request === store._request.load) {
            patchState(store, { loadError: describe(toProblem(error)) });
          }
        }
      },

      close(): void {
        patchState(store, { detailOpen: false });
      },

      /** Mở hộp thoại xác nhận; đơn khách trả thêm thì hỏi lại máy chủ quầy, ca của máy. */
      showApprove(order: ReturnOrderDto): void {
        if (!approvable(order)) {
          return;
        }
        patchState(store, { approving: order });
        if (order.amountDue > 0) {
          void store._cash.refresh();
        }
      },

      cancelApprove(): void {
        patchState(store, { approving: null });
      },

      async approve(method: PaymentMethod | null): Promise<ReturnOrderDto | null> {
        const order = store.approving();
        if (!order?.returnOrderId || !approvable(order) || store.deciding()) {
          return null;
        }
        const paymentMethod = order.amountDue > 0 ? method : null;
        if (order.amountDue > 0 && !paymentMethod) {
          notifier.warn('Chọn cách khách trả phần chênh lệch');
          return null;
        }
        const id = order.returnOrderId;
        patchState(store, { approving: null });
        // Tiền khách trả thêm vào ca đang mở của quầy gắn với máy này: máy chủ lấy quầy theo máy
        return decide(
          id,
          () =>
            firstValueFrom(
              store._api.returnApprove(id, paymentMethod ? { paymentMethod } : {}, {
                context: silentErrors(),
              }),
            ),
          `Đã xác nhận đơn ${id}`,
          'Không thể xác nhận đơn',
        );
      },

      async reject(order: ReturnOrderDto): Promise<ReturnOrderDto | null> {
        if (!order.returnOrderId || !pending(order) || store.deciding()) {
          return null;
        }
        const id = order.returnOrderId;
        return decide(
          id,
          () => firstValueFrom(store._api.returnReject(id, { context: silentErrors() })),
          `Đã từ chối đơn ${id}`,
          'Không thể từ chối đơn',
        );
      },

      async print(order: ReturnOrderDto): Promise<void> {
        if (store.printing() || !order.returnOrderId) {
          return;
        }
        patchState(store, { printing: true });
        try {
          await store._printer.print(`/api/returns/${encodeURIComponent(order.returnOrderId)}/pdf`);
        } catch (error) {
          notifier.error('Không thể xuất phiếu đổi trả', toProblem(error).message);
        } finally {
          patchState(store, { printing: false });
        }
      },
    };
  }),
);
