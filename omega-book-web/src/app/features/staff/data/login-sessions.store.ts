import { inject } from '@angular/core';
import { signalStore, withMethods, withProps } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { LoginSessionControllerService } from '../../../core/api/endpoints/login-session-controller/login-session-controller.service';
import type { LoginSessionDto, LoginSessionSearchParams } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocFilterValue, NO_DOC_FILTERS } from '../../../shared/utils/doc-query';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { StoreScope } from '../../../shared/utils/store-scope';
import { accessHint } from './access-math';

/** Lọc trạng thái phiên: "Đang đăng nhập" là openOnly=true. */
export const OPEN_ONLY = 'OPEN';

export function sessionParams(
  text: string | null,
  filters: DocFilterValue,
  page: number,
  size: number,
): LoginSessionSearchParams {
  const params: LoginSessionSearchParams = { page, size };
  const q = (text ?? '').trim().toUpperCase();
  if (q) params.employeeId = q;
  if (filters.storeId) params.storeId = filters.storeId;
  if (filters.status === OPEN_ONLY) params.openOnly = true;
  if (filters.from) params.from = filters.from;
  if (filters.to) params.to = filters.to;
  return params;
}

export const REMOTE_LOGOUT_HINT =
  'Chỉ đăng xuất được phiên đang mở của người khác, tại cửa hàng bạn có quyền "Quản lý nhân viên"';

/**
 * Phiên đăng nhập (LoginSessionsView của máy quầy): ai đang đăng nhập ở máy nào; đăng xuất từ xa
 * phiên bị bỏ quên (EMPLOYEE_MANAGE tại cửa hàng của phiên). Máy bị đăng xuất nhận 401 ở lần gọi
 * tiếp theo và về màn hình đăng nhập.
 */
export const LoginSessionsStore = signalStore(
  withProps(() => {
    const api = inject(LoginSessionControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<LoginSessionDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.loginSessionSearch(sessionParams(query.text, query.filters, page, size), {
              context: silentErrors(),
            }),
          ),
        ),
      NO_DOC_FILTERS,
    );
    return { _api: api, _notifier: notifier, _scope: inject(StoreScope), list };
  }),
  withMethods((store) => ({
    canEnd(s: LoginSessionDto): boolean {
      return !s.endedAt && !s.current && store._scope.canAt('EMPLOYEE_MANAGE', s.storeId);
    },

    /** Đăng xuất từ xa; trả phiên đã kết thúc hoặc `null`. */
    async end(s: LoginSessionDto): Promise<LoginSessionDto | null> {
      try {
        const ended = await firstValueFrom(
          store._api.loginSessionEnd(s.sessionId!, { context: silentErrors() }),
        );
        store._notifier.success(`Đã đăng xuất phiên ${s.sessionId}`);
        void store.list.reload();
        return ended;
      } catch (error) {
        const problem = toProblem(error);
        const hint = accessHint(problem.code);
        store._notifier.error(
          'Không đăng xuất được',
          hint ? `${problem.message}\n${hint}` : problem.message,
        );
        void store.list.reload();
        return null;
      }
    },
  })),
);
