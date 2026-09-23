import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { SupplierControllerService } from '../../../core/api/endpoints/supplier-controller/supplier-controller.service';
import { SupplierReturnControllerService } from '../../../core/api/endpoints/supplier-return-controller/supplier-return-controller.service';
import type {
  SupplierDto,
  SupplierReturnDto,
  SupplierReturnSearchParams,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatMoney } from '../../../shared/pipes/format';
import { DocFilterValue, NO_DOC_FILTERS, docParams } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';

interface SupplierReturnsState {
  /** Nhà cung cấp của hộp thoại lập phiếu đang mở, `null` khi đóng. */
  creating: SupplierDto[] | null;
  opening: boolean;
}

/**
 * Trả hàng nhà cung cấp (SupplierReturnsView của máy quầy): xuất kho ngay khi lập phiếu, trừ vào
 * công nợ nhà cung cấp. Lập phiếu cần SUPPLIER_RETURN_CREATE ở cửa hàng mình.
 */
export const SupplierReturnsStore = signalStore(
  withState<SupplierReturnsState>({ creating: null, opening: false }),
  withProps(() => {
    const api = inject(SupplierReturnControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<SupplierReturnDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.supplierReturnSearch(
              docParams(query.text, query.filters, page, size) as SupplierReturnSearchParams,
              { context: silentErrors() },
            ),
          ),
        ),
      NO_DOC_FILTERS,
    );
    return {
      _suppliers: inject(SupplierControllerService),
      _notifier: notifier,
      list,
      detail: new DocumentDetail<SupplierReturnDto>(
        (id) => firstValueFrom(api.supplierReturnGet(id, { context: silentErrors() })),
        (doc) => doc.supplierReturnId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => ({
    open(doc: SupplierReturnDto): void {
      if (doc.supplierReturnId) {
        void store.detail.show(doc.supplierReturnId);
      }
    },

    async startCreate(): Promise<void> {
      if (store.opening() || store.creating()) {
        return;
      }
      patchState(store, { opening: true });
      try {
        const suppliers = await firstValueFrom(
          store._suppliers.supplierList({}, { context: silentErrors() }),
        );
        if (suppliers.length === 0) {
          store._notifier.warn('Chưa có nhà cung cấp nào');
          return;
        }
        patchState(store, { creating: suppliers });
      } catch (error) {
        store._notifier.error('Không tải được danh sách nhà cung cấp', toProblem(error).message);
      } finally {
        patchState(store, { opening: false });
      }
    },

    closeCreate(): void {
      patchState(store, { creating: null });
    },

    async created(doc: SupplierReturnDto): Promise<void> {
      patchState(store, { creating: null });
      store._notifier.success(
        `Đã lập phiếu trả hàng ${doc.supplierReturnId}, trừ công nợ ${formatMoney(doc.total)}`,
      );
      await store.detail.created(doc);
    },
  })),
);
