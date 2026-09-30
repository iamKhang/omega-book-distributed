import { inject } from '@angular/core';
import { signalStore, withMethods, withProps } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { PaymentTransactionControllerService } from '../../../core/api/endpoints/payment-transaction-controller/payment-transaction-controller.service';
import type {
  PaymentTransactionDetailDto,
  PaymentTransactionDto,
  PaymentTransactionSearchParams,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocFilterValue, NO_DOC_FILTERS } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { attemptStatusLabel } from './cash-rules';

/** Bộ lọc đối soát: như chứng từ (cửa hàng, trạng thái, ngày tạo) thêm cổng và "Cần xử lí". */
export interface PaymentFilters extends DocFilterValue {
  readonly provider: string | null;
  readonly issuesOnly: boolean;
}

export const NO_PAYMENT_FILTERS: PaymentFilters = {
  ...NO_DOC_FILTERS,
  provider: null,
  issuesOnly: false,
};

export function paymentParams(
  filters: PaymentFilters,
  page: number,
  size: number,
): PaymentTransactionSearchParams {
  const params: PaymentTransactionSearchParams = { page, size };
  if (filters.storeId) params.storeId = filters.storeId;
  if (filters.provider)
    params.provider = filters.provider as PaymentTransactionSearchParams['provider'];
  if (filters.status) params.status = filters.status as PaymentTransactionSearchParams['status'];
  if (filters.issuesOnly) params.issuesOnly = true;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}

/**
 * Đối soát thanh toán (PaymentTransactionsView của máy quầy): các lần thu PayOS, MoMo; giao dịch
 * lệch, tiền tới muộn, xác nhận tay, hoàn tiền. Hỏi lại cổng, hoàn qua MoMo, đánh dấu đã xử lí cần
 * quyền đối soát (PAYMENT_RECONCILE) tại cửa hàng của giao dịch; máy chủ kiểm.
 */
export const PaymentsStore = signalStore(
  withProps(() => {
    const api = inject(PaymentTransactionControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<PaymentTransactionDto, PaymentFilters>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.paymentTransactionSearch(paymentParams(query.filters, page, size), {
              context: silentErrors(),
            }),
          ),
        ),
      NO_PAYMENT_FILTERS,
    );
    return {
      _api: api,
      _notifier: notifier,
      list,
      detail: new DocumentDetail<PaymentTransactionDetailDto>(
        (id) => firstValueFrom(api.paymentTransactionDetail(id, { context: silentErrors() })),
        (d) => d.transaction?.attemptId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => {
    const api = store._api;
    const options = { context: silentErrors() };
    return {
      open(item: PaymentTransactionDto): void {
        if (item.attemptId) {
          void store.detail.show(item.attemptId);
        }
      },

      async recheck(id: string): Promise<void> {
        if (store.detail.acting()) {
          return;
        }
        store.detail.acting.set(true);
        try {
          const fresh = await firstValueFrom(api.paymentTransactionRecheck(id, options));
          const t = fresh.transaction;
          store._notifier.info(
            `Đã hỏi lại cổng: ${attemptStatusLabel(t?.status)}` +
              (t?.orderId ? `, hoá đơn ${t.orderId}` : ''),
          );
          store.detail.display(fresh);
          void store.list.reload();
        } catch (error) {
          store._notifier.error('Không hỏi lại được cổng', toProblem(error).message);
        } finally {
          store.detail.acting.set(false);
        }
      },

      refund(id: string, reason: string): Promise<PaymentTransactionDetailDto | null> {
        return store.detail.act(
          id,
          () => firstValueFrom(api.paymentTransactionRefund(id, { reason }, options)),
          `Đã gửi lệnh hoàn cho giao dịch ${id}`,
          'Không hoàn được',
        );
      },

      resolve(id: string, note: string): Promise<PaymentTransactionDetailDto | null> {
        return store.detail.act(
          id,
          () => firstValueFrom(api.paymentTransactionResolve(id, { note }, options)),
          `Đã đánh dấu đã xử lí giao dịch ${id}`,
          'Không đánh dấu được',
        );
      },
    };
  }),
);
