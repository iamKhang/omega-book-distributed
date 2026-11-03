import { computed, inject, signal } from '@angular/core';
import { signalStore, withMethods, withProps } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { CashSessionControllerService } from '../../../core/api/endpoints/cash-session-controller/cash-session-controller.service';
import { PettyCashControllerService } from '../../../core/api/endpoints/petty-cash-controller/petty-cash-controller.service';
import type {
  CashSessionDto,
  PettyCashDto,
  CashSessionSearchParams,
  CashSessionSummaryDto,
} from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { Choice } from '../../../shared/utils/catalog-labels';
import { DocFilterValue, NO_DOC_FILTERS } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { canClose, canExplain, canReview } from './cash-rules';

/** Lọc "Chờ quản lý xác nhận" (pendingReview=true), không phải một trạng thái của ca. */
export const PENDING_REVIEW = 'PENDING_REVIEW';

export const SESSION_STATUSES: readonly Choice<string>[] = [
  { label: 'Đang mở', value: 'OPEN' },
  { label: 'Đã kết ca', value: 'CLOSED' },
  { label: 'Chờ quản lý xác nhận', value: PENDING_REVIEW },
];

export function sessionParams(
  filters: DocFilterValue,
  page: number,
  size: number,
): CashSessionSearchParams {
  const params: CashSessionSearchParams = { page, size };
  if (filters.status === PENDING_REVIEW) {
    params.pendingReview = true;
  } else if (filters.status) {
    params.status = filters.status as CashSessionSearchParams['status'];
  }
  if (filters.storeId) params.storeId = filters.storeId;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}

export const EXPLAIN_HINT =
  'Chỉ người trong ca hoặc người có quyền "Duyệt nộp tiền và chênh lệch quỹ, kết ca hộ, kết toán ngày, cấu hình quầy" tại cửa hàng';
export const REVIEW_HINT =
  'Cần ghi lí do chênh lệch trước khi quản lý xác nhận; người mở ca không tự xác nhận';
export const CLOSE_HINT =
  'Kết ca hộ cần quyền "Duyệt nộp tiền và chênh lệch quỹ, kết ca hộ, kết toán ngày, cấu hình quầy" tại cửa hàng';

/**
 * Ca thu ngân (CashSessionsView của máy quầy): danh sách ca của các quầy, xem một ca (đếm mù khi
 * đang mở), giải trình và xác nhận chênh lệch, kết ca hộ, in phiếu kết ca. Kết ca dùng chung hộp
 * thoại của thanh ca (CashRegisterStore.showCloseFor).
 */
export const CashSessionsStore = signalStore(
  withProps(() => {
    const api = inject(CashSessionControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<CashSessionSummaryDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.cashSessionSearch(sessionParams(query.filters, page, size), {
              context: silentErrors(),
            }),
          ),
        ),
      NO_DOC_FILTERS,
    );
    const auth = inject(AuthService);
    return {
      _api: api,
      _petty: inject(PettyCashControllerService),
      /** Phiếu thu / chi của ca đang xem (chỉ khi có quyền xem phiếu ở cửa hàng của ca). */
      petty: signal<PettyCashDto[]>([]),
      _notifier: notifier,
      _scope: inject(StoreScope),
      _cash: inject(CashRegisterStore),
      me: computed(() => auth.employee()?.employeeId ?? null),
      list,
      detail: new DocumentDetail<CashSessionDto>(
        (id) => firstValueFrom(api.cashSessionGet(id, { context: silentErrors() })),
        (s) => s.sessionId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => {
    const api = store._api;
    const options = { context: silentErrors() };
    const manage = (s: CashSessionDto) => store._scope.canAt('CASH_MANAGE', s.storeId);
    return {
      open(item: CashSessionSummaryDto): void {
        if (item.sessionId) {
          void store.detail.show(item.sessionId);
        }
      },
      manage,

      /** Tải phiếu thu / chi của ca (dòng trong "Các bước"); không có quyền xem thì bỏ qua. */
      async loadPetty(s: CashSessionDto | null): Promise<void> {
        const id = s?.sessionId;
        if (!id || !store._scope.canAt('PETTY_CASH_VIEW', s.storeId)) {
          store.petty.set([]);
          return;
        }
        try {
          const page = await firstValueFrom(
            store._petty.pettyCashSearch({ sessionId: id, size: 200 }, options),
          );
          if (store.detail.selected()?.sessionId === id) {
            store.petty.set(page.content ?? []);
          }
        } catch {
          store.petty.set([]);
        }
      },
      canExplain: (s: CashSessionDto) => canExplain(s, manage(s), store.me()),
      canReview: (s: CashSessionDto) => canReview(s, manage(s), store.me()),
      canClose: (s: CashSessionDto) => canClose(s, manage(s), store.me()),

      explain(s: CashSessionDto, note: string): Promise<CashSessionDto | null> {
        const id = s.sessionId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.cashSessionExplain(id, { note }, options)),
          'Đã ghi lí do chênh lệch',
          'Không ghi được lí do',
        );
      },

      review(s: CashSessionDto, note: string): Promise<CashSessionDto | null> {
        const id = s.sessionId!;
        return store.detail.act(
          id,
          () => firstValueFrom(api.cashSessionReview(id, { note }, options)),
          `Đã xác nhận chênh lệch của ca ${id}`,
          'Không xác nhận được',
        );
      },

      /** Đọc lại ca (có thể vừa kết ở máy khác) rồi mở hộp thoại kết ca (kết hộ nếu không phải ca mình). */
      async startClose(s: CashSessionDto): Promise<void> {
        const id = s.sessionId!;
        try {
          const fresh = await firstValueFrom(api.cashSessionGet(id, options));
          store.detail.display(fresh);
          if (fresh.status !== 'OPEN') {
            store._notifier.info(`Ca ${id} đã được kết`);
            void store.list.reload();
            return;
          }
          // Hộp thoại kết ca ở khung ứng dụng: đóng ngăn chi tiết để hộp thoại không bị che.
          store.detail.close();
          await store._cash.showCloseFor(fresh);
        } catch (error) {
          store._notifier.error('Không tải được ca', toProblem(error).message);
        }
      },

      /** Hộp thoại kết ca vừa kết (hoặc giải trình) một ca: cập nhật danh sách và chi tiết. */
      closedElsewhere(closed: CashSessionDto): void {
        store.detail.display(closed);
        void store.list.reload();
      },

      print(s: CashSessionDto): Promise<void> {
        return store._cash.print(s.sessionId!);
      },
    };
  }),
);
