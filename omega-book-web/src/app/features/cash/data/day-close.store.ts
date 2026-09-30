import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { DayCloseControllerService } from '../../../core/api/endpoints/day-close-controller/day-close-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type {
  DayCloseDto,
  DayClosePreviewDto,
  DayCloseRequest,
  Permission,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatDate } from '../../../shared/pipes/format';
import { DocFilterValue, NO_DOC_FILTERS, docParams } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { StoreScope } from '../../../shared/utils/store-scope';
import { StoresList } from '../../../shared/utils/stores-list';
import { isoDate } from '../../../shared/utils/date-range';

/** Hộp thoại số liệu ngày: chỉ xem (CASH_VIEW) hoặc kết toán (CASH_MANAGE). */
export type DayDialogMode = 'view' | 'close';

interface DayCloseState {
  mode: DayDialogMode | null;
  /** Cửa hàng chọn được trong hộp thoại. */
  choices: { label: string; value: string }[];
  storeId: string | null;
  date: string | null;
  preview: DayClosePreviewDto | null;
  previewLoading: boolean;
  previewError: string | null;
  saving: boolean;
}

/**
 * Kết toán ngày (DayCloseView, DayCloseDialog của máy quầy): danh sách phiếu kết toán, xem số liệu
 * một ngày (chặn khi còn ca mở, chưa giải trình, chưa xác nhận), chốt sổ với tổng tiền máy POS, in
 * phiếu kết toán (PDF của máy chủ).
 */
export const DayCloseStore = signalStore(
  withState<DayCloseState>({
    mode: null,
    choices: [],
    storeId: null,
    date: null,
    preview: null,
    previewLoading: false,
    previewError: null,
    saving: false,
  }),
  withProps(() => {
    const api = inject(DayCloseControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<DayCloseDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.dayCloseSearch(docParams(null, query.filters, page, size), {
              context: silentErrors(),
            }),
          ),
        ),
      NO_DOC_FILTERS,
    );
    return {
      _api: api,
      _notifier: notifier,
      _scope: inject(StoreScope),
      _printer: inject(PdfPrinter),
      _stores: new StoresList(inject(StockControllerService), notifier),
      _previewRequest: { n: 0 },
      list,
      detail: new DocumentDetail<DayCloseDto>(
        (id) => firstValueFrom(api.dayCloseGet(id, { context: silentErrors() })),
        (d) => d.dayCloseId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => {
    const api = store._api;
    const notifier = store._notifier;

    async function loadPreview(): Promise<void> {
      const storeId = store.storeId();
      const date = store.date();
      const request = ++store._previewRequest.n;
      if (!storeId || !date) {
        patchState(store, { preview: null, previewLoading: false, previewError: null });
        return;
      }
      patchState(store, { previewLoading: true, previewError: null });
      try {
        const preview = await firstValueFrom(
          api.dayClosePreview({ storeId, date }, { context: silentErrors() }),
        );
        // Kết quả cũ (người dùng đã đổi cửa hàng, ngày) thì bỏ.
        if (request === store._previewRequest.n) {
          patchState(store, { preview, previewLoading: false });
        }
      } catch (error) {
        if (request === store._previewRequest.n) {
          patchState(store, {
            preview: null,
            previewLoading: false,
            previewError: describe(toProblem(error)),
          });
        }
      }
    }

    return {
      open(item: DayCloseDto): void {
        if (item.dayCloseId) {
          void store.detail.show(item.dayCloseId);
        }
      },

      async showDialog(mode: DayDialogMode): Promise<void> {
        if (store.mode() !== null) {
          return;
        }
        const permission: Permission = mode === 'close' ? 'CASH_MANAGE' : 'CASH_VIEW';
        let choices: { label: string; value: string }[];
        try {
          const stores = await store._stores.load();
          choices = store._scope.choices(
            permission,
            stores.filter((s) => s.active !== false),
          );
        } catch (error) {
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
          return;
        }
        const home = store._scope.home();
        const storeId = choices.some((c) => c.value === home) ? home : (choices[0]?.value ?? null);
        patchState(store, {
          mode,
          choices,
          storeId,
          date: isoDate(new Date()),
          preview: null,
          previewError: null,
          saving: false,
        });
        await loadPreview();
      },

      closeDialog(): void {
        store._previewRequest.n++;
        patchState(store, { mode: null, preview: null, previewLoading: false });
      },

      setStore(storeId: string | null): Promise<void> {
        patchState(store, { storeId });
        return loadPreview();
      },

      setDate(date: string | null): Promise<void> {
        patchState(store, { date: date || null });
        return loadPreview();
      },

      /** Chốt sổ (đã kiểm và hỏi lại ở hộp thoại); trả phiếu vừa lập hoặc `null`. */
      async create(request: DayCloseRequest): Promise<DayCloseDto | null> {
        if (store.saving()) {
          return null;
        }
        patchState(store, { saving: true });
        try {
          const saved = await firstValueFrom(
            api.dayCloseCreate(request, { context: silentErrors() }),
          );
          notifier.success(
            `Đã kết toán ngày ${formatDate(saved.businessDate)} (${saved.dayCloseId})`,
          );
          patchState(store, { mode: null, preview: null });
          return saved;
        } catch (error) {
          notifier.error('Không kết toán được', toProblem(error).message);
          void loadPreview();
          return null;
        } finally {
          patchState(store, { saving: false });
        }
      },

      /** Mở phiếu vừa lập (sau câu hỏi in phiếu, để ngăn chi tiết không che hộp thoại hỏi). */
      showCreated(saved: DayCloseDto): Promise<void> {
        return store.detail.created(saved);
      },

      async print(dayCloseId: string): Promise<void> {
        try {
          await store._printer.print(`/api/day-closes/${encodeURIComponent(dayCloseId)}/pdf`);
        } catch (error) {
          notifier.error('Không thể xuất phiếu kết toán', toProblem(error).message);
        }
      },
    };
  }),
);
