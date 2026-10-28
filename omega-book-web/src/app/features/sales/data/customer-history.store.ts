import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { BillControllerService } from '../../../core/api/endpoints/bill-controller/bill-controller.service';
import { CustomerControllerService } from '../../../core/api/endpoints/customer-controller/customer-controller.service';
import { CustomerHistoryControllerService } from '../../../core/api/endpoints/customer-history-controller/customer-history-controller.service';
import type {
  BillDto,
  CustomerBillDto,
  CustomerDto,
  CustomerPurchaseSummaryDto,
  PageResponseCustomerBillDto,
  PageResponseReturnOrderSummaryDto,
  ReturnOrderSummaryDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { billPdfUrl } from '../../../shared/utils/bill-text';
import { ALL_DATES, DateRange } from '../../../shared/utils/date-range';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { historyParams, historyTiles } from './customer-history';

/** Số dòng một trang của hai bảng lịch sử. */
export const HISTORY_PAGE_SIZE = 20;

export type HistoryTab = 'bills' | 'returns';

/**
 * Hai bảng không có bộ lọc riêng: khoảng ngày là của cả trang (cả ô chỉ số), đọc từ store khi tải,
 * nên "Xoá bộ lọc" của danh sách không lệch với ô chọn ngày.
 */
type NoFilters = Record<string, never>;
const NO_FILTERS: NoFilters = {};

interface HistoryState {
  customerId: string | null;
  customer: CustomerDto | null;
  customerError: string | null;
  range: DateRange;
  summary: CustomerPurchaseSummaryDto | null;
  summaryLoading: boolean;
  summaryError: string | null;
  /** Hoá đơn đang mở ở ngăn kéo: dòng của bảng và hoá đơn đầy đủ (`null` khi đang tải). */
  billRow: Pick<CustomerBillDto, 'orderId' | 'returnCount'> | null;
  bill: BillDto | null;
  billError: string | null;
  billOpen: boolean;
  printing: boolean;
}

/**
 * Lịch sử mua hàng của một khách (`/sales/customers/:id`): tóm tắt theo khoảng ngày, hoá đơn
 * (BILL_VIEW) và đơn đổi trả (RETURN_VIEW) của khách, mới nhất trước; chi tiết hoá đơn trong ngăn
 * kéo, in lại PDF. Đổi khoảng ngày thì tải lại cả ba. Chỉ gọi API mà người dùng có quyền.
 */
export const CustomerHistoryStore = signalStore(
  withState<HistoryState>({
    customerId: null,
    customer: null,
    customerError: null,
    range: ALL_DATES,
    summary: null,
    summaryLoading: false,
    summaryError: null,
    billRow: null,
    bill: null,
    billError: null,
    billOpen: false,
    printing: false,
  }),
  withProps((store) => {
    const api = inject(CustomerHistoryControllerService);
    const id = () => store.customerId() ?? '';
    return {
      _api: api,
      _customers: inject(CustomerControllerService),
      _bills: inject(BillControllerService),
      _printer: inject(PdfPrinter),
      _notifier: inject(Notifier),
      _access: inject(AccessService),
      _request: { summary: 0, customer: 0, bill: 0 },
      bills: new PagedList<CustomerBillDto, NoFilters>(
        async (_query, page, size) =>
          toPage(
            (await firstValueFrom(
              api.customerHistoryCustomerBills(id(), historyParams(store.range(), page, size), {
                context: silentErrors(),
              }),
            )) as PageResponseCustomerBillDto,
          ),
        NO_FILTERS,
        HISTORY_PAGE_SIZE,
      ),
      returns: new PagedList<ReturnOrderSummaryDto, NoFilters>(
        async (_query, page, size) =>
          toPage(
            (await firstValueFrom(
              api.customerHistoryCustomerReturns(id(), historyParams(store.range(), page, size), {
                context: silentErrors(),
              }),
            )) as PageResponseReturnOrderSummaryDto,
          ),
        NO_FILTERS,
        HISTORY_PAGE_SIZE,
      ),
    };
  }),
  withComputed((store) => ({
    canBills: computed(() => store._access.can('BILL_VIEW')),
    canReturns: computed(() => store._access.can('RETURN_VIEW')),
    tiles: computed(() => {
      const summary = store.summary();
      return summary ? historyTiles(summary) : [];
    }),
    topProducts: computed(() => store.summary()?.topProducts ?? []),
  })),
  withMethods((store) => {
    async function loadSummary(): Promise<void> {
      if (!store.canBills()) {
        return;
      }
      const request = ++store._request.summary;
      patchState(store, { summaryLoading: true, summaryError: null });
      try {
        const summary = await firstValueFrom(
          store._api.customerHistoryHistorySummary(
            store.customerId() ?? '',
            historyParams(store.range()),
            { context: silentErrors() },
          ),
        );
        if (request === store._request.summary) {
          patchState(store, { summary, summaryLoading: false });
        }
      } catch (error) {
        if (request === store._request.summary) {
          patchState(store, { summaryLoading: false, summaryError: describe(toProblem(error)) });
        }
      }
    }

    async function loadCustomer(): Promise<void> {
      const request = ++store._request.customer;
      patchState(store, { customerError: null });
      try {
        const customer = await firstValueFrom(
          store._customers.customerCustomer(store.customerId() ?? '', { context: silentErrors() }),
        );
        if (request === store._request.customer) {
          patchState(store, { customer });
        }
      } catch (error) {
        if (request === store._request.customer) {
          patchState(store, { customerError: describe(toProblem(error)) });
        }
      }
    }

    function loadLists(): Promise<unknown> {
      return Promise.all([
        store.canBills() ? store.bills.searchNow() : null,
        store.canReturns() ? store.returns.searchNow() : null,
      ]);
    }

    return {
      /** Mở lịch sử của một khách (mã trên đường dẫn), từ trước tới nay. */
      async load(customerId: string): Promise<void> {
        patchState(store, {
          customerId: customerId.trim().toUpperCase(),
          customer: null,
          summary: null,
          range: ALL_DATES,
          billOpen: false,
        });
        await Promise.all([loadCustomer(), loadSummary(), loadLists()]);
      },

      async setRange(range: DateRange): Promise<void> {
        patchState(store, { range });
        await Promise.all([loadSummary(), loadLists()]);
      },

      reloadSummary: loadSummary,
      reloadCustomer: loadCustomer,

      /** Mở chi tiết hoá đơn (dòng của bảng, hoặc mã trên đường dẫn `?bill=`) rồi tải đầy đủ. */
      async openBill(row: Pick<CustomerBillDto, 'orderId' | 'returnCount'>): Promise<void> {
        const request = ++store._request.bill;
        patchState(store, { billRow: row, bill: null, billError: null, billOpen: true });
        try {
          const bill = await firstValueFrom(
            store._bills.billBill(row.orderId ?? '', { context: silentErrors() }),
          );
          if (request === store._request.bill) {
            patchState(store, { bill });
          }
        } catch (error) {
          if (request === store._request.bill) {
            patchState(store, { billError: describe(toProblem(error)) });
          }
        }
      },

      closeBill(): void {
        patchState(store, { billOpen: false });
      },

      /** In lại hoá đơn: PDF máy chủ dựng (cùng mẫu với máy quầy). */
      async print(orderId: string | null | undefined): Promise<void> {
        if (store.printing() || !orderId) {
          return;
        }
        patchState(store, { printing: true });
        try {
          await store._printer.print(billPdfUrl(orderId));
        } catch (error) {
          store._notifier.error('Không thể xuất file hóa đơn', toProblem(error).message);
        } finally {
          patchState(store, { printing: false });
        }
      },
    };
  }),
);
