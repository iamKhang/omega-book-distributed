import type { VoucherEventDto, VoucherLookupDto } from '../../../core/api/model';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { labelOf } from '../../../shared/utils/catalog-labels';
import type { EventItem } from '../../../shared/ui/event-list';
import { VOUCHER_ACTIONS, voucherActionTone } from './promo-labels';

/** Một thao tác của đợt hoặc của mã (BatchPanel.event của máy quầy). */
export function batchEvent(e: VoucherEventDto): EventItem {
  let meta = formatDate(e.at, 'datetime');
  if (e.employeeName || e.employeeId) {
    meta += ' · ' + (e.employeeName ?? e.employeeId);
  }
  if (e.storeId) {
    meta += ' · ' + e.storeId;
  }
  if (e.orderId) {
    meta += ' · hoá đơn ' + e.orderId;
  }
  return {
    label: labelOf(VOUCHER_ACTIONS, e.action),
    tone: voucherActionTone(e.action),
    meta,
    detail: e.detail,
  };
}

/** Lịch sử của mã và các lần dùng (kể cả khôi phục khi trả hàng), mới nhất trước (LookupDialog.events). */
export function lookupEvents(found: VoucherLookupDto): EventItem[] {
  const all: { at: string | undefined; event: EventItem }[] = [];
  for (const e of found.history ?? []) {
    all.push({ at: e.at, event: batchEvent(e) });
  }
  for (const use of found.redemptions ?? []) {
    all.push({
      at: use.usedAt,
      event: {
        label: 'Dùng ở hoá đơn ' + (use.orderId ?? ''),
        tone: 'success',
        meta: `${formatDate(use.usedAt, 'datetime')} · ${use.storeName ?? ''} · ${use.employeeName ?? ''}`,
        detail: 'Giảm ' + formatMoney(use.discount),
      },
    });
    if (use.reversedAt) {
      all.push({
        at: use.reversedAt,
        event: {
          label: 'Khôi phục mã',
          tone: 'info',
          meta: formatDate(use.reversedAt, 'datetime'),
          detail: use.returnOrderId ? 'Trả hàng ở đơn ' + use.returnOrderId : null,
        },
      });
    }
  }
  // Mới nhất trước; không có thời điểm thì xuống cuối (chuỗi ISO so được theo thứ tự chữ)
  all.sort((a, b) => {
    if (!a.at || !b.at) {
      return a.at ? -1 : b.at ? 1 : 0;
    }
    return a.at < b.at ? 1 : a.at > b.at ? -1 : 0;
  });
  return all.map((x) => x.event);
}
