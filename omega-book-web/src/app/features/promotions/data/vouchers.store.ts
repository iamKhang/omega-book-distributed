import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import { VoucherBatchControllerService } from '../../../core/api/endpoints/voucher-batch-controller/voucher-batch-controller.service';
import type {
  StoreDto,
  VoucherBatchDetailDto,
  VoucherBatchSearchParams,
  VoucherBatchStatus,
  VoucherBatchSummaryDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import type { VoucherEditing } from '../components/voucher-batch-editor';
import { batchEditable, batchStatusLabel } from './promo-labels';
import { operating } from './store-choice';

export interface VoucherFilters {
  readonly status: VoucherBatchStatus | null;
  readonly storeId: string | null;
}

export const NO_VOUCHER_FILTERS: VoucherFilters = { status: null, storeId: null };

interface VouchersState {
  stores: StoreDto[];
  editing: VoucherEditing | null;
  opening: boolean;
  /** Cảnh báo (không chặn) của đợt vừa lưu, hiện trong hộp thoại "Cảnh báo về đợt ...". */
  warnings: { batchId: string; message: string } | null;
}

/** "Đã lưu, nhưng lưu ý:" và từng cảnh báo của đợt; `null` khi không có cảnh báo. */
export function savedWarnings(detail: VoucherBatchDetailDto): string | null {
  const warnings = detail.warnings ?? [];
  if (warnings.length === 0) {
    return null;
  }
  return 'Đã lưu, nhưng lưu ý:' + warnings.map((w) => '\n- ' + (w.message ?? '')).join('');
}

/** Câu hỏi kích hoạt đợt (VouchersView.activate của máy quầy). */
export function activateBatchMessage(detail: VoucherBatchDetailDto): string {
  let message =
    `Kích hoạt đợt "${detail.batch?.name}"? Sau khi kích hoạt mới phát hành được mã; ` +
    'chỉ còn sửa được tên, mô tả và ngày kết thúc.';
  const notes: string[] = [];
  if ((detail.counts?.total ?? 0) === 0) {
    notes.push('Đợt chưa có mã nào: có thể sinh hoặc nhập mã sau khi kích hoạt.');
  }
  const warnings = detail.warnings ?? [];
  if (warnings.length > 0) {
    notes.push('Lưu ý:' + warnings.map((w) => '\n- ' + (w.message ?? '')).join(''));
  }
  if (notes.length > 0) {
    message += '\n\n' + notes.join('\n');
  }
  return message;
}

/**
 * Đợt voucher (VouchersView của máy quầy): danh sách lọc theo trạng thái, cửa hàng; ngăn kéo chi
 * tiết (thẻ Mã, Phát hành, Điều kiện, Lịch sử); lưu nháp, kích hoạt, dừng có lí do, xoá nháp.
 */
export const VouchersStore = signalStore(
  withState<VouchersState>({ stores: [], editing: null, opening: false, warnings: null }),
  withProps(() => {
    const api = inject(VoucherBatchControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<VoucherBatchSummaryDto, VoucherFilters>(
      async (query, page, size) => {
        const params: VoucherBatchSearchParams = { page, size };
        if (query.text) params.q = query.text;
        if (query.filters.status) params.status = query.filters.status;
        if (query.filters.storeId) params.storeId = query.filters.storeId;
        return toPage(
          await firstValueFrom(api.voucherBatchSearch(params, { context: silentErrors() })),
        );
      },
      NO_VOUCHER_FILTERS,
    );
    return {
      _api: api,
      _notifier: notifier,
      _storesApi: inject(StockControllerService),
      list,
      detail: new DocumentDetail<VoucherBatchDetailDto>(
        (id) => firstValueFrom(api.voucherBatchGet(id, { context: silentErrors() })),
        (d) => d.batch?.batchId,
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

    function warn(detail: VoucherBatchDetailDto): void {
      const message = savedWarnings(detail);
      if (message) {
        patchState(store, { warnings: { batchId: detail.batch?.batchId ?? '', message } });
      }
    }

    return {
      init(): void {
        void store.list.searchNow();
        loadStores().catch((error) =>
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message),
        );
      },

      open(item: VoucherBatchSummaryDto): void {
        const id = item.batch?.batchId;
        if (id) {
          void store.detail.show(id);
        }
      },

      /** Sau một thao tác trên mã: đọc lại đợt (số mã, lịch sử) và tải lại danh sách. */
      changed(id: string): void {
        void store.detail.refresh(id);
        void store.list.reload();
      },

      async startCreate(): Promise<void> {
        if (store.opening() || store.editing()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const stores = await loadStores();
          patchState(store, { editing: { detail: null, stores: operating(stores) } });
        } catch (error) {
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      /** Đọc lại đợt (có thể vừa đổi ở máy khác) rồi mở hộp thoại sửa. */
      async startEdit(shown: VoucherBatchDetailDto): Promise<void> {
        const id = shown.batch?.batchId;
        if (!id || store.opening() || store.editing()) {
          return;
        }
        patchState(store, { opening: true });
        try {
          const [detail, stores] = await Promise.all([
            firstValueFrom(api.voucherBatchGet(id, options)),
            loadStores(),
          ]);
          store.detail.display(detail);
          if (!batchEditable(detail.status)) {
            notifier.warn(`Đợt ${id} không còn sửa được (${batchStatusLabel(detail.status)})`);
            void store.list.reload();
            return;
          }
          const keep = (detail.stores ?? []).map((s) => s.storeId!);
          patchState(store, { editing: { detail, stores: operating(stores, keep) } });
        } catch (error) {
          notifier.error('Không tải được đợt', toProblem(error).message);
        } finally {
          patchState(store, { opening: false });
        }
      },

      closeEditor(): void {
        patchState(store, { editing: null });
      },

      closeWarnings(): void {
        patchState(store, { warnings: null });
      },

      async saved(result: { detail: VoucherBatchDetailDto; created: boolean }): Promise<void> {
        patchState(store, { editing: null });
        const id = result.detail.batch?.batchId;
        if (result.created) {
          notifier.success(`Đã lưu nháp đợt ${id}. Sinh hoặc nhập mã, rồi bấm "Kích hoạt"`);
          await store.detail.created(result.detail);
        } else {
          notifier.success(`Đã lưu đợt ${id}`);
          store.detail.display(result.detail);
          void store.list.reload();
        }
        warn(result.detail);
      },

      activate(detail: VoucherBatchDetailDto): Promise<VoucherBatchDetailDto | null> {
        const id = detail.batch!.batchId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.voucherBatchActivate(id, options)),
          `Đã kích hoạt đợt ${id}`,
          'Không kích hoạt được',
        );
      },

      stop(detail: VoucherBatchDetailDto, reason: string): Promise<VoucherBatchDetailDto | null> {
        const id = detail.batch!.batchId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.voucherBatchStop(id, { reason }, options)),
          `Đã dừng đợt ${id}`,
          'Không dừng được',
        );
      },

      async remove(detail: VoucherBatchDetailDto): Promise<void> {
        const id = detail.batch!.batchId!;
        if (store.detail.acting()) {
          return;
        }
        store.detail.acting.set(true);
        try {
          await firstValueFrom(api.voucherBatchDelete(id, options));
          store.detail.close();
          notifier.success(`Đã xoá đợt nháp ${id}`);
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
