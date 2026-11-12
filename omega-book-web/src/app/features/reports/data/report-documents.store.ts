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

import { BillControllerService } from '../../../core/api/endpoints/bill-controller/bill-controller.service';
import { ReportControllerService } from '../../../core/api/endpoints/report-controller/report-controller.service';
import { ReturnControllerService } from '../../../core/api/endpoints/return-controller/return-controller.service';
import type {
  BillDto,
  ReportDocumentDto,
  ReportDocumentsDto,
  ReportExportRequest,
  ReturnOrderDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { methodName } from '../../../shared/utils/payment-methods';
import { ReportExporter } from '../../../shared/utils/table-export';
import {
  ReportColumn,
  SortState,
  dateTime,
  excelTable,
  moneyColumn,
  profitOnly,
  sortRows,
  text,
  visibleColumns,
  whenEmpty,
} from './report-columns';
import { describeLines, money, range } from './report-format';

/** Cột của danh sách chứng từ (DocumentsDialog của máy quầy). */
export const DOCUMENT_COLUMNS: ReportColumn<ReportDocumentDto>[] = [
  text('Loại', (d) => (d.returnOrder ? 'Đổi trả' : 'Hoá đơn')),
  text('Mã chứng từ', (d) => d.documentId),
  dateTime('Thời gian', (d) => d.at),
  text('Cửa hàng', (d) => d.storeName),
  text('Nhân viên', (d) => d.employeeName),
  text('Khách hàng', (d) => d.customerName),
  text('Thanh toán', (d) => (d.paymentMethod ? methodName(d.paymentMethod) : null)),
  moneyColumn('Doanh số thuần (gồm VAT)', (d) => d.netSalesAmount),
  moneyColumn('Doanh thu thuần', (d) => d.netRevenue),
  profitOnly(
    whenEmpty(
      moneyColumn('Lợi nhuận gộp', (d) => d.grossProfit),
      'Chưa có giá vốn',
    ),
  ),
];

/** Dòng trạng thái: cửa hàng · số chứng từ · doanh thu thuần (· cảnh báo bị cắt bớt). */
export function statusLine(result: ReportDocumentsDto): string {
  const documents = result.documents ?? [];
  const revenue = documents.reduce((sum, d) => sum + d.netRevenue, 0);
  let text =
    describeLines(result.header, null)[0] +
    `  ·  ${documents.length} chứng từ  ·  Doanh thu thuần: ${money(revenue)}`;
  if (result.truncated) {
    text += '  ·  Chỉ hiện các chứng từ mới nhất, chọn khoảng ngày ngắn hơn để xem hết';
  }
  return text;
}

/** Yêu cầu xuất Excel danh sách đang hiện. */
export function documentsExcel(
  result: ReportDocumentsDto,
  rows: readonly ReportDocumentDto[],
): ReportExportRequest {
  const lines = describeLines(result.header, null);
  if (result.truncated) {
    lines.push('Chỉ gồm các chứng từ mới nhất; chọn khoảng ngày ngắn hơn để xem hết');
  }
  const columns = visibleColumns(DOCUMENT_COLUMNS, !!result.header?.profitVisible, false);
  return {
    title: 'Chứng từ của số liệu thống kê',
    filterLines: lines,
    sheets: [{ name: 'Chứng từ', tables: [excelTable(null, columns, rows, null)] }],
    fileName: `ChungTu_${result.header?.from ?? ''}_${result.header?.to ?? ''}.xlsx`,
  };
}

interface DocumentsState {
  open: boolean;
  storeId: string | null;
  from: string | null;
  to: string | null;
  result: ReportDocumentsDto | null;
  loading: boolean;
  error: string | null;
  sort: SortState | null;
  selected: ReportDocumentDto | null;
  bill: BillDto | null;
  returnOrder: ReturnOrderDto | null;
  detailLoading: boolean;
  detailError: string | null;
  exporting: boolean;
}

const CLOSED: DocumentsState = {
  open: false,
  storeId: null,
  from: null,
  to: null,
  result: null,
  loading: false,
  error: null,
  sort: null,
  selected: null,
  bill: null,
  returnOrder: null,
  detailLoading: false,
  detailError: null,
  exporting: false,
};

/**
 * Các hoá đơn và đơn đổi trả đã duyệt tạo nên số liệu của một khoảng ngày (DocumentsDialog của máy
 * quầy): danh sách sắp xếp được, chi tiết chứng từ đang chọn (chọn nhanh nhiều dòng thì chỉ hiện
 * chứng từ chọn sau cùng), xuất Excel danh sách đang hiện.
 */
export const ReportDocumentsStore = signalStore(
  withState<DocumentsState>(CLOSED),
  withProps(() => ({
    _api: inject(ReportControllerService),
    _bills: inject(BillControllerService),
    _returns: inject(ReturnControllerService),
    _notifier: inject(Notifier),
    _exporter: inject(ReportExporter),
    _request: { list: 0, detail: 0 },
  })),
  withComputed((store) => ({
    title: computed(() => 'Chứng từ ' + range(store.from(), store.to())),
    profit: computed(() => !!store.result()?.header?.profitVisible),
    rows: computed(() => sortRows(store.result()?.documents ?? [], DOCUMENT_COLUMNS, store.sort())),
    status: computed(() => {
      const result = store.result();
      if (store.loading()) {
        return 'Đang tải chứng từ...';
      }
      const error = store.error();
      if (error) {
        return 'Không tải được chứng từ: ' + error;
      }
      return result ? statusLine(result) : '';
    }),
    statusError: computed(() => !!store.error() || !!store.result()?.truncated),
  })),
  withMethods((store) => ({
    /** Mở danh sách chứng từ của khoảng ngày (`storeId = null`: mọi cửa hàng được xem). */
    async show(storeId: string | null, from: string, to: string): Promise<void> {
      const request = ++store._request.list;
      store._request.detail++;
      patchState(store, { ...CLOSED, open: true, storeId, from, to, loading: true });
      try {
        const result = await firstValueFrom(
          store._api.reportDocuments(
            { ...(storeId ? { storeId } : {}), from, to },
            { context: silentErrors() },
          ),
        );
        if (request === store._request.list && store.open()) {
          patchState(store, { result, loading: false });
        }
      } catch (error) {
        if (request === store._request.list && store.open()) {
          patchState(store, { loading: false, error: toProblem(error).message });
        }
      }
    },

    close(): void {
      store._request.list++;
      store._request.detail++;
      patchState(store, CLOSED);
    },

    setSort(sort: SortState | null): void {
      patchState(store, { sort });
    },

    /** Chi tiết hoá đơn hoặc đơn đổi trả (tải nền; chỉ hiện chứng từ chọn sau cùng). */
    async select(document: ReportDocumentDto): Promise<void> {
      const id = document.documentId;
      if (!id) {
        return;
      }
      const request = ++store._request.detail;
      patchState(store, {
        selected: document,
        bill: null,
        returnOrder: null,
        detailLoading: true,
        detailError: null,
      });
      try {
        if (document.returnOrder) {
          const returnOrder = await firstValueFrom(
            store._returns.returnGet(id, { context: silentErrors() }),
          );
          if (request === store._request.detail) {
            patchState(store, { returnOrder, detailLoading: false });
          }
        } else {
          const bill = await firstValueFrom(store._bills.billBill(id, { context: silentErrors() }));
          if (request === store._request.detail) {
            patchState(store, { bill, detailLoading: false });
          }
        }
      } catch (error) {
        if (request === store._request.detail) {
          patchState(store, { detailLoading: false, detailError: toProblem(error).message });
        }
      }
    },

    async export(): Promise<void> {
      const result = store.result();
      if (!result || store.exporting()) {
        return;
      }
      const request = documentsExcel(result, store.rows());
      patchState(store, { exporting: true });
      try {
        await store._exporter.save(request, request.fileName!);
        store._notifier.success('Đã xuất chứng từ ra ' + request.fileName);
      } catch (error) {
        store._notifier.error('Không thể xuất file Excel', toProblem(error).message);
      } finally {
        patchState(store, { exporting: false });
      }
    },
  })),
);
