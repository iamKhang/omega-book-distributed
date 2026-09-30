import { inject } from '@angular/core';
import { signalStore, withMethods, withProps } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { DayCloseControllerService } from '../../../core/api/endpoints/day-close-controller/day-close-controller.service';
import type { LegacyAccountingDto, LegacyCashCountDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { ALL_DATES, DateRange } from '../../../shared/utils/date-range';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';

const range = (r: DateRange) => ({
  ...(r.from ? { from: r.from } : {}),
  ...(r.to ? { to: r.to } : {}),
});

/**
 * Phiếu kiểm tiền, phiếu kết toán của hệ thống cũ (LegacyCashView của máy quầy): chỉ xem, lọc theo
 * ngày. Chênh lệch theo cách tính cũ (trừ cố định tiền lẻ đầu ca).
 */
export const LegacyCashStore = signalStore(
  withProps(() => {
    const api = inject(DayCloseControllerService);
    const notifier = inject(Notifier);
    const options = { context: silentErrors() };
    const counts = new PagedList<LegacyCashCountDto, DateRange>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.dayCloseLegacyCashCounts({ ...range(query.filters), page, size }, options),
          ),
        ),
      ALL_DATES,
    );
    const vouchers = new PagedList<LegacyAccountingDto, DateRange>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.dayCloseLegacyAccountingVouchers({ ...range(query.filters), page, size }, options),
          ),
        ),
      ALL_DATES,
    );
    return {
      counts,
      vouchers,
      countDetail: new DocumentDetail<LegacyCashCountDto>(
        (id) => firstValueFrom(api.dayCloseLegacyCashCount(id, options)),
        (c) => c.sheetId,
        counts,
        notifier,
      ),
      voucherDetail: new DocumentDetail<LegacyAccountingDto>(
        (id) => firstValueFrom(api.dayCloseLegacyAccountingVoucher(id, options)),
        (v) => v.voucherId,
        vouchers,
        notifier,
      ),
    };
  }),
  withMethods((store) => ({
    openCount(item: LegacyCashCountDto): void {
      if (item.sheetId) {
        void store.countDetail.show(item.sheetId);
      }
    },
    openVoucher(item: LegacyAccountingDto): void {
      if (item.voucherId) {
        void store.voucherDetail.show(item.voucherId);
      }
    },
  })),
);
