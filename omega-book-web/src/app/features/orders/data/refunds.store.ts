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

import { RefundControllerService } from '../../../core/api/endpoints/refund-controller/refund-controller.service';
import type { PageResponseRefundDto, RefundDto, RefundStatus } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { TableExporter } from '../../../shared/utils/table-export';
import { DEFAULT_REFUND_FILTERS, RefundFilters } from './order-queries';
import { canComplete, canRetryGateway, channel, refundSummary, refundTable } from './order-text';

interface RefundsState {
  /** Khoản đang xem (dòng danh sách đã đủ thông tin: không có API chi tiết riêng). */
  selected: RefundDto | null;
  detailOpen: boolean;
  /** Khoản đang mở hộp thoại "Xác nhận đã hoàn tiền". */
  completing: RefundDto | null;
  busy: boolean;
  exporting: boolean;
}

/**
 * Hoàn tiền cho khách, chỉ người có REFUND_PROCESS (RefundsView của máy quầy, thay
 * RefundManagement_GUI). Đơn trả hàng hoặc đổi sang hàng rẻ hơn, sau khi được xác nhận, sinh một
 * khoản chờ hoàn hạn 7 ngày; kế toán chuyển khoản vào tài khoản khách để lại rồi ghi mã giao dịch.
 * Khoản quá hạn tô đỏ. Sao chép số tài khoản, xuất Excel danh sách đang xem (mọi trang); gửi lại lệnh
 * hoàn MoMo bị từ chối.
 */
export const RefundsStore = signalStore(
  withState<RefundsState>({
    selected: null,
    detailOpen: false,
    completing: null,
    busy: false,
    exporting: false,
  }),
  withProps(() => {
    const api = inject(RefundControllerService);
    return {
      _api: api,
      _notifier: inject(Notifier),
      _exporter: inject(TableExporter),
      list: new PagedList<RefundDto, RefundFilters>(
        async (query, page, size) =>
          toPage(
            (await firstValueFrom(
              api.refundSearch(
                { status: query.filters.status, page, size },
                { context: silentErrors() },
              ),
            )) as PageResponseRefundDto,
          ),
        DEFAULT_REFUND_FILTERS,
      ),
    };
  }),
  withComputed((store) => {
    const items = computed(() => store.list.items());
    /** Trạng thái của trang đang hiện (bộ lọc đã chụp lúc tìm). */
    const shownStatus = computed<RefundStatus>(() => store.list.query().filters.status);
    const total = computed(() => store.list.result()?.totalElements ?? 0);
    const overdue = computed(() => items().filter((r) => r.overdue).length);
    return {
      shownStatus,
      total,
      overdue,
      pendingShown: computed(() => shownStatus() !== 'REFUNDED'),
      amount: computed(() => items().reduce((sum, r) => sum + r.amount, 0)),
      summary: computed(() => refundSummary(shownStatus(), total(), overdue())),
    };
  }),
  withMethods((store) => {
    const notifier = store._notifier;

    function show(refund: RefundDto): void {
      patchState(store, { selected: refund });
    }

    /** Lỗi: khoản đã được người khác hoàn thì đóng chi tiết cũ; còn lại tải lại danh sách. */
    function failed(id: string, error: unknown, prefix: string): void {
      const problem = toProblem(error);
      if (problem.code === 'REFUND_NOT_PENDING') {
        if (store.selected()?.returnOrderId === id) {
          patchState(store, { detailOpen: false, selected: null });
        }
        void store.list.reload();
      } else if (problem.status !== 401) {
        void store.list.reload();
      }
      notifier.error(prefix, problem.message);
    }

    return {
      open(refund: RefundDto): void {
        patchState(store, { selected: refund, detailOpen: true });
      },
      close(): void {
        patchState(store, { detailOpen: false });
      },
      setStatus(status: RefundStatus): void {
        patchState(store, { detailOpen: false, selected: null });
        void store.list.setFilters({ status });
      },

      async copyAccount(refund: RefundDto): Promise<void> {
        const number = refund.bankAccount?.accountNumber;
        if (!number) {
          return;
        }
        await copyText(number, `Đã sao chép số tài khoản ${number}`, notifier);
      },

      copy(label: string, value: string): Promise<void> {
        return copyText(value, `Đã sao chép ${label.toLowerCase()} ${value}`, notifier);
      },

      showComplete(refund: RefundDto): void {
        if (canComplete(refund)) {
          patchState(store, { completing: refund });
        }
      },
      cancelComplete(): void {
        patchState(store, { completing: null });
      },

      /** Ghi nhận đã chuyển khoản với mã giao dịch; lỗi thì hộp thoại vẫn mở để sửa. */
      async complete(reference: string): Promise<RefundDto | null> {
        const refund = store.completing();
        const id = refund?.returnOrderId;
        if (!id || store.busy()) {
          return null;
        }
        patchState(store, { busy: true });
        try {
          const done = await firstValueFrom(
            store._api.refundComplete(
              id,
              { reference: reference.trim() },
              { context: silentErrors() },
            ),
          );
          notifier.success(`Đã ghi nhận hoàn tiền cho đơn ${done.returnOrderId}`);
          patchState(store, { completing: null });
          show(done);
          void store.list.reload();
          return done;
        } catch (error) {
          if (toProblem(error).code === 'REFUND_NOT_PENDING') {
            patchState(store, { completing: null });
          }
          failed(id, error, 'Không thể ghi nhận hoàn tiền');
          return null;
        } finally {
          patchState(store, { busy: false });
        }
      },

      async retryGateway(refund: RefundDto): Promise<RefundDto | null> {
        const id = refund.returnOrderId;
        if (!id || !canRetryGateway(refund) || store.busy()) {
          return null;
        }
        patchState(store, { busy: true });
        try {
          const value = await firstValueFrom(
            store._api.refundRetryGateway(id, { context: silentErrors() }),
          );
          if (value.status === 'REFUNDED') {
            notifier.success(`Đã hoàn ${formatMoney(value.amount)} về ví MoMo cho đơn ${id}`);
          } else {
            notifier.warn(
              `Lệnh hoàn MoMo cho đơn ${id}: ${channel(value)}` +
                (value.gatewayMessage ? ` (${value.gatewayMessage})` : ''),
            );
          }
          show(value);
          void store.list.reload();
          return value;
        } catch (error) {
          failed(id, error, 'Không gửi lại được lệnh hoàn');
          return null;
        } finally {
          patchState(store, { busy: false });
        }
      },

      /** Xuất danh sách đang xem (trạng thái đang chọn, mọi trang). */
      async export(): Promise<void> {
        if (store.exporting()) {
          return;
        }
        const status = store.list.query().filters.status;
        patchState(store, { exporting: true });
        try {
          const all = await collectPages<RefundDto>(async (page) =>
            toPage(
              (await firstValueFrom(
                store._api.refundSearch(
                  { status, page, size: MAX_PAGE_SIZE },
                  { context: silentErrors() },
                ),
              )) as PageResponseRefundDto,
            ),
          );
          const table = refundTable(all, status);
          await store._exporter.save(table, table.fileName!);
          notifier.success(`Đã xuất ${formatNumber(all.length)} khoản ra ${table.fileName}`);
        } catch (error) {
          notifier.error('Không thể xuất file Excel', toProblem(error).message);
        } finally {
          patchState(store, { exporting: false });
        }
      },
    };
  }),
);

/** Chép chữ vào bộ nhớ tạm rồi báo (OrderParts.copy). */
async function copyText(text: string, message: string, notifier: Notifier): Promise<void> {
  try {
    await navigator.clipboard.writeText(text);
    notifier.info(message);
  } catch {
    notifier.warn('Trình duyệt không cho sao chép', text);
  }
}
