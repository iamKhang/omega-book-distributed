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

import { PayableControllerService } from '../../../core/api/endpoints/payable-controller/payable-controller.service';
import type { SupplierBalanceDto, SupplierTransactionDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { formatMoney } from '../../../shared/pipes/format';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { localPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';

export interface PayableFilters {
  readonly outstandingOnly: boolean;
}

export const DEFAULT_PAYABLE_FILTERS: PayableFilters = { outstandingOnly: true };

interface PayablesState {
  /** Toàn bộ dòng của lần tìm gần nhất (ô tổng hợp đầu trang). */
  all: SupplierBalanceDto[];
  /** Nhà cung cấp của hộp thoại thanh toán đang mở. */
  paying: SupplierBalanceDto | null;
  /** Tăng sau mỗi lần thanh toán để sổ chi tiết tải lại. */
  ledgerVersion: number;
}

/**
 * Công nợ nhà cung cấp (PayablesView của máy quầy): toàn chuỗi, dòng đỏ có khoản quá hạn; chi tiết
 * gồm sổ công nợ (nhập hàng, trả hàng, thanh toán) và nút "Thanh toán" (PAYABLE_PAY), trừ khoản nợ
 * cũ nhất trước. Máy chủ trả cả danh sách một lần nên chia trang tại máy.
 */
export const PayablesStore = signalStore(
  withState<PayablesState>({ all: [], paying: null, ledgerVersion: 0 }),
  withProps(() => {
    const api = inject(PayableControllerService);
    const notifier = inject(Notifier);
    return { _api: api, _notifier: notifier };
  }),
  withProps((store) => {
    const list = new PagedList<SupplierBalanceDto, PayableFilters>(async (query, page, size) => {
      const all = await firstValueFrom(
        store._api.payableBalances(
          {
            ...(query.text ? { q: query.text } : {}),
            outstandingOnly: query.filters.outstandingOnly,
          },
          { context: silentErrors() },
        ),
      );
      patchState(store, { all });
      return localPage(all, page, size);
    }, DEFAULT_PAYABLE_FILTERS);
    return {
      list,
      detail: new DocumentDetail<SupplierBalanceDto>(
        (id) => firstValueFrom(store._api.payableBalance(id, { context: silentErrors() })),
        (balance) => balance.supplierId,
        list,
        store._notifier,
      ),
    };
  }),
  withComputed((store) => ({
    totalBalance: computed(() => store.all().reduce((sum, b) => sum + b.balance, 0)),
    totalOverdue: computed(() => store.all().reduce((sum, b) => sum + b.overdueAmount, 0)),
    owing: computed(() => store.all().filter((b) => b.balance > 0).length),
  })),
  withMethods((store) => ({
    open(balance: SupplierBalanceDto): void {
      if (balance.supplierId) {
        void store.detail.show(balance.supplierId);
      }
    },

    startPay(balance: SupplierBalanceDto): void {
      if (balance.balance > 0) {
        patchState(store, { paying: balance });
      }
    },

    closePay(): void {
      patchState(store, { paying: null });
    },

    /** Hộp thoại đã ghi nhận thanh toán: báo số tiền và số còn nợ, tải lại số dư và sổ. */
    async paid(balance: SupplierBalanceDto, payment: SupplierTransactionDto): Promise<void> {
      patchState(store, { paying: null, ledgerVersion: store.ledgerVersion() + 1 });
      store._notifier.success(
        `Đã ghi nhận thanh toán ${formatMoney(-payment.amount)} cho ${balance.supplierName}, còn nợ ${formatMoney(payment.balanceAfter)}`,
      );
      if (balance.supplierId) {
        await store.detail.refresh(balance.supplierId);
      }
      void store.list.reload();
    },
  })),
);
