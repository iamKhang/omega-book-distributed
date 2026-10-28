import type {
  CustomerBillDto,
  CustomerHistoryCustomerBillsParams,
  CustomerPurchaseSummaryDto,
  CustomerTopProductDto,
} from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber, parseLocal } from '../../../shared/pipes/format';
import type { StatTone } from '../../../shared/ui/stat-card';
import type { DateRange } from '../../../shared/utils/date-range';
import type { Tone } from '../../../shared/utils/tone';

/**
 * Câu chữ và số liệu của Lịch sử mua hàng của khách (chỉ có ở bản web). Hàm thuần, kiểm thử được.
 */

/** Tham số của ba API lịch sử (tóm tắt, hoá đơn, đổi trả): khoảng ngày và trang. */
export function historyParams(
  range: DateRange,
  page?: number,
  size?: number,
): CustomerHistoryCustomerBillsParams {
  const params: CustomerHistoryCustomerBillsParams = {};
  if (range.from) params.from = range.from;
  if (range.to) params.to = range.to;
  if (page !== undefined) params.page = page;
  if (size !== undefined) params.size = size;
  return params;
}

/** Trạng thái của một hoá đơn trong lịch sử: đã có đơn đổi trả hay chưa. */
export function billState(bill: Pick<CustomerBillDto, 'returnCount'>): {
  label: string;
  tone: Tone;
} {
  return bill.returnCount > 0
    ? { label: `Có ${formatNumber(bill.returnCount)} đơn đổi trả`, tone: 'warn' }
    : { label: 'Hoàn tất', tone: 'success' };
}

/** "3 sản phẩm" và dòng phụ "2 mặt hàng". */
export function itemsText(bill: Pick<CustomerBillDto, 'itemCount' | 'lineCount'>): {
  main: string;
  sub: string;
} {
  return {
    main: `${formatNumber(bill.itemCount)} sản phẩm`,
    sub: `${formatNumber(bill.lineCount)} mặt hàng`,
  };
}

const DAY = 24 * 60 * 60 * 1000;

/** Lần mua gần nhất so với hôm nay: "Hôm nay", "Hôm qua", "5 ngày trước", "2 tháng trước". */
export function sinceText(value: string | null | undefined, now: Date = new Date()): string {
  const at = parseLocal(value);
  if (!at) {
    return 'Chưa mua lần nào';
  }
  const start = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
  const days = Math.round((start(now) - start(at)) / DAY);
  if (days <= 0) return 'Hôm nay';
  if (days === 1) return 'Hôm qua';
  if (days < 30) return `${days} ngày trước`;
  const months = Math.floor(days / 30);
  if (months < 12) return `${months} tháng trước`;
  return `${Math.floor(days / 365)} năm trước`;
}

/** Một ô chỉ số (`ob-stat-card`) của Lịch sử mua hàng. */
export interface HistoryTile {
  readonly key: string;
  readonly label: string;
  readonly value: string;
  readonly detail: string;
  readonly icon: string;
  readonly tone: StatTone;
}

/** Các ô chỉ số: tổng chi tiêu, số hoá đơn, giá trị trung bình, lần mua gần nhất, đổi trả. */
export function historyTiles(
  summary: CustomerPurchaseSummaryDto,
  now: Date = new Date(),
): HistoryTile[] {
  const none = summary.billCount === 0;
  return [
    {
      key: 'total',
      label: 'Tổng chi tiêu',
      value: formatMoney(summary.totalSpent),
      detail:
        summary.refunded > 0
          ? `Thực chi ${formatMoney(summary.netSpent)} sau hoàn tiền`
          : `${formatNumber(summary.itemCount)} sản phẩm đã mua`,
      icon: 'pi-wallet',
      tone: 'accent',
    },
    {
      key: 'bills',
      label: 'Số hoá đơn',
      value: formatNumber(summary.billCount),
      detail: none ? 'Chưa có hoá đơn' : 'Lần đầu ' + formatDate(summary.firstPurchaseAt),
      icon: 'pi-receipt',
      tone: 'info',
    },
    {
      key: 'average',
      label: 'Giá trị trung bình',
      value: formatMoney(summary.averageBill),
      detail: 'mỗi hoá đơn',
      icon: 'pi-chart-bar',
      tone: 'success',
    },
    {
      key: 'last',
      label: 'Lần mua gần nhất',
      value: sinceText(summary.lastPurchaseAt, now),
      detail: none ? '—' : formatDate(summary.lastPurchaseAt, 'datetime'),
      icon: 'pi-clock',
      tone: 'neutral',
    },
    {
      key: 'returns',
      label: 'Đổi trả',
      value: `${formatNumber(summary.returnCount)} đơn`,
      detail: returnsDetail(summary),
      icon: 'pi-replay',
      tone: summary.returnCount > 0 ? 'warn' : 'neutral',
    },
  ];
}

function returnsDetail(summary: CustomerPurchaseSummaryDto): string {
  const parts: string[] = [];
  if (summary.refunded > 0) parts.push(`Đã hoàn ${formatMoney(summary.refunded)}`);
  if (summary.pendingReturnCount > 0) {
    parts.push(`${formatNumber(summary.pendingReturnCount)} đơn đang chờ`);
  }
  return parts.length > 0 ? parts.join(' · ') : 'Chưa có đơn đổi trả';
}

/** Độ dài thanh của một sản phẩm hay mua (phần trăm so với sản phẩm mua nhiều nhất). */
export function productShare(
  product: Pick<CustomerTopProductDto, 'quantity'>,
  top: readonly Pick<CustomerTopProductDto, 'quantity'>[],
): number {
  const max = Math.max(0, ...top.map((p) => p.quantity));
  return max <= 0 ? 0 : Math.round((product.quantity / max) * 100);
}

/** Dòng phụ của một sản phẩm hay mua: "3 hoá đơn · gần nhất 20/12/2026". */
export function productDetail(product: CustomerTopProductDto): string {
  return (
    `${formatNumber(product.billCount)} hoá đơn` +
    (product.lastBoughtAt ? ` · gần nhất ${formatDate(product.lastBoughtAt)}` : '')
  );
}

/** Câu dưới tiêu đề: khoảng ngày đang xem. */
export function rangeCaption(range: DateRange): string {
  if (!range.from && !range.to) {
    return 'Từ trước tới nay';
  }
  if (range.from && range.to && range.from === range.to) {
    return 'Ngày ' + formatDate(range.from);
  }
  return [
    range.from ? 'Từ ' + formatDate(range.from) : null,
    range.to ? 'đến ' + formatDate(range.to) : null,
  ]
    .filter(Boolean)
    .join(' ');
}
