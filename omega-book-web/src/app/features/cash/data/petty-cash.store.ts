import { computed, inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { PettyCashControllerService } from '../../../core/api/endpoints/petty-cash-controller/petty-cash-controller.service';
import type {
  PageResponsePettyCashDto,
  PettyCashDto,
  PettyCashPolicyDto,
  PettyCashSearchParams,
  PettyCashSummaryDto,
  PettyCashSummaryParams,
  TableExportRequest,
} from '../../../core/api/model';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { kindLabel, pettyPdfUrl, statusLabel } from '../../../core/cash/petty-cash-rules';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { formatNumber } from '../../../shared/pipes/format';
import { DocFilterValue, NO_DOC_FILTERS } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { ListQuery, PagedList } from '../../../shared/utils/paged-list';
import { TableExporter } from '../../../shared/utils/table-export';

/** Bộ lọc phiếu thu chi: như chứng từ (cửa hàng, trạng thái, ngày) thêm loại phiếu, khoản mục. */
export interface PettyFilters extends DocFilterValue {
  readonly kind: string | null;
  readonly category: string | null;
}

export const NO_PETTY_FILTERS: PettyFilters = { ...NO_DOC_FILTERS, kind: null, category: null };

/** Tham số lọc (không phân trang) dùng chung cho danh sách và tổng. */
export function pettyFilterParams(query: ListQuery<PettyFilters>): PettyCashSummaryParams {
  const { filters } = query;
  const params: PettyCashSummaryParams = {};
  const q = (query.text ?? '').trim();
  if (q) params.q = q;
  if (filters.storeId) params.storeId = filters.storeId;
  if (filters.kind) params.kind = filters.kind as PettyCashSummaryParams['kind'];
  if (filters.category) params.category = filters.category as PettyCashSummaryParams['category'];
  if (filters.status) params.status = filters.status as PettyCashSummaryParams['status'];
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}

export function pettyParams(
  query: ListQuery<PettyFilters>,
  page: number,
  size: number,
): PettyCashSearchParams {
  return { ...pettyFilterParams(query), page, size };
}

/** Bảng Excel của các phiếu (gửi `/api/exports/table`). */
export function pettyTable(slips: readonly PettyCashDto[]): TableExportRequest {
  return {
    title: 'Phiếu thu, phiếu chi quỹ tiền mặt',
    fileName: 'PhieuThuChi.xlsx',
    columns: [
      { name: 'Số phiếu' },
      { name: 'Loại' },
      { name: 'Khoản mục' },
      { name: 'Số tiền', format: 'MONEY' },
      { name: 'Lí do' },
      { name: 'Người nhận / nộp' },
      { name: 'Chứng từ kèm theo' },
      { name: 'Cửa hàng' },
      { name: 'Quầy' },
      { name: 'Ca' },
      { name: 'Lập lúc', format: 'DATE_TIME' },
      { name: 'Người lập' },
      { name: 'Người duyệt' },
      { name: 'Trạng thái' },
      { name: 'Lí do huỷ' },
    ],
    rows: slips.map((p) => [
      p.pettyCashId ?? null,
      kindLabel(p.kind),
      p.categoryLabel ?? null,
      p.amount,
      p.reason ?? null,
      p.counterparty ?? null,
      p.reference ?? null,
      p.storeName ?? null,
      p.registerName ?? null,
      p.sessionId ?? null,
      p.createdAt ?? null,
      p.createdByName ?? null,
      p.approvedByName ?? null,
      statusLabel(p.status),
      p.voidReason ?? null,
    ]),
  };
}

interface PettyState {
  summary: PettyCashSummaryDto | null;
  policy: PettyCashPolicyDto | null;
  exporting: boolean;
}

/**
 * Phiếu thu, phiếu chi quỹ tiền mặt (chỉ ở web, docs/quy-tien-mat.md): danh sách theo bộ lọc, tổng
 * chi / tổng thu, chi tiết kèm lịch sử, huỷ phiếu (ca còn mở, quyền duyệt), in phiếu, xuất Excel.
 * Lập phiếu dùng chung hộp thoại của thanh ca (CashRegisterStore.showPetty).
 */
export const PettyCashStore = signalStore(
  withState<PettyState>({ summary: null, policy: null, exporting: false }),
  withProps((store) => {
    const api = inject(PettyCashControllerService);
    const notifier = inject(Notifier);
    const options = { context: silentErrors() };
    const list = new PagedList<PettyCashDto, PettyFilters>(async (query, page, size) => {
      void firstValueFrom(api.pettyCashSummary(pettyFilterParams(query), options)).then(
        (summary) => patchState(store, { summary }),
        () => patchState(store, { summary: null }),
      );
      return toPage(
        await firstValueFrom(api.pettyCashSearch(pettyParams(query, page, size), options)),
      );
    }, NO_PETTY_FILTERS);
    return {
      _api: api,
      _notifier: notifier,
      _exporter: inject(TableExporter),
      _printer: inject(PdfPrinter),
      cash: inject(CashRegisterStore),
      list,
      detail: new DocumentDetail<PettyCashDto>(
        (id) => firstValueFrom(api.pettyCashGet(id, options)),
        (p) => p.pettyCashId,
        list,
        notifier,
      ),
    };
  }),
  withProps((store) => ({
    /** Có thể lập phiếu từ máy này (máy là quầy, có quyền lập tại cửa hàng của quầy). */
    canCreate: computed(() => store.cash.registered() && store.cash.canPetty()),
  })),
  withMethods((store) => {
    const api = store._api;
    const options = { context: silentErrors() };
    return {
      async loadPolicy(): Promise<void> {
        try {
          patchState(store, { policy: await firstValueFrom(api.pettyCashPolicy(options)) });
        } catch {
          patchState(store, { policy: null });
        }
      },

      open(item: PettyCashDto): void {
        if (item.pettyCashId) {
          void store.detail.show(item.pettyCashId);
        }
      },

      voidSlip(id: string, reason: string): Promise<PettyCashDto | null> {
        return store.detail.act(
          id,
          () => firstValueFrom(api.pettyCashVoidSlip(id, { reason }, options)),
          `Đã huỷ phiếu ${id}`,
          'Không huỷ được phiếu',
        );
      },

      async print(id: string): Promise<void> {
        try {
          await store._printer.print(pettyPdfUrl(id));
        } catch (error) {
          store._notifier.error('Không thể xuất phiếu', toProblem(error).message);
        }
      },

      /** Xuất mọi phiếu theo bộ lọc đang xem. */
      async export(): Promise<void> {
        if (store.exporting()) {
          return;
        }
        patchState(store, { exporting: true });
        try {
          const query = store.list.query();
          const all = await collectPages<PettyCashDto>(async (page) =>
            toPage(
              (await firstValueFrom(
                api.pettyCashSearch(pettyParams(query, page, MAX_PAGE_SIZE), options),
              )) as PageResponsePettyCashDto,
            ),
          );
          const table = pettyTable(all);
          await store._exporter.save(table, table.fileName!);
          store._notifier.success(`Đã xuất ${formatNumber(all.length)} phiếu ra Excel`);
        } catch (error) {
          store._notifier.error('Không thể xuất file Excel', toProblem(error).message);
        } finally {
          patchState(store, { exporting: false });
        }
      },
    };
  }),
);
