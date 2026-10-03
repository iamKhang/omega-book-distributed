import { computed, signal } from '@angular/core';

import type { ReportCompare, StoreDto } from '../../../core/api/model';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { ReportPeriod, periodProblem, periodRange } from './report-format';

/**
 * Bộ lọc đang chọn trên màn hình thống kê (ReportFilter của máy quầy).
 *
 * @param storeId `null` = mọi cửa hàng người đăng nhập được xem thống kê
 */
export interface ReportFilter {
  readonly storeId: string | null;
  readonly from: string;
  readonly to: string;
  /** Kỳ so sánh ("NONE" với màn hình không so sánh). */
  readonly compare: ReportCompare;
}

export const ALL_STORES = 'Tất cả cửa hàng được xem';

export interface StoreChoice {
  readonly label: string;
  readonly value: string | null;
}

/**
 * Bộ lọc chung của các màn hình thống kê (ReportFilterBar): cửa hàng (các cửa hàng có quyền xem
 * thống kê, hoặc "Tất cả cửa hàng được xem"), kỳ chọn nhanh hoặc tuỳ chọn hai ngày (sửa ngày thì
 * chuyển sang "Tùy chọn"), kỳ so sánh (báo cáo có so sánh). Mặc định: tháng này, so với kỳ trước.
 */
export class ReportFilters {
  readonly storeId = signal<string | null>(null);
  readonly period = signal<ReportPeriod>('THIS_MONTH');
  readonly from = signal<string | null>(null);
  readonly to = signal<string | null>(null);
  readonly compare = signal<ReportCompare>('PREVIOUS_PERIOD');
  readonly stores = signal<readonly StoreChoice[]>([{ label: ALL_STORES, value: null }]);

  /** Lỗi của kỳ (thiếu ngày, ngày đầu sau ngày cuối, quá 366 ngày), `null` nếu hợp lệ. */
  readonly problem = computed(() => periodProblem(this.from(), this.to()));

  /** Bộ lọc đang chọn; `null` nếu kỳ chưa hợp lệ. */
  readonly filter = computed<ReportFilter | null>(() => {
    const from = this.from();
    const to = this.to();
    if (this.problem() !== null || !from || !to) {
      return null;
    }
    return {
      storeId: this.storeId(),
      from,
      to,
      compare: this.withCompare ? this.compare() : 'NONE',
    };
  });

  /** Khoảng ngày đang chọn (bỏ qua giới hạn độ dài), `null` nếu chưa hợp lệ. */
  readonly range = computed(() => {
    const from = this.from();
    const to = this.to();
    return from && to && from <= to ? { from, to } : null;
  });

  /**
   * @param withCompare báo cáo có kỳ so sánh (doanh thu, khách hàng)
   * @param today ngày hôm nay (đổi được khi test)
   */
  constructor(
    readonly withCompare: boolean,
    private readonly today: () => Date = () => new Date(),
  ) {
    this.applyPeriod();
  }

  /** Chọn kỳ nhanh (Tùy chọn giữ hai ngày đang có). */
  setPeriod(period: ReportPeriod): void {
    this.period.set(period);
    this.applyPeriod();
  }

  /** Người dùng sửa ngày: chuyển sang "Tùy chọn". */
  setFrom(value: string | null): void {
    this.from.set(value);
    this.period.set('CUSTOM');
  }

  setTo(value: string | null): void {
    this.to.set(value);
    this.period.set('CUSTOM');
  }

  /** Đặt lại ngày của kỳ chọn nhanh theo hôm nay (Làm mới khi màn hình mở qua nửa đêm). */
  applyPeriod(): void {
    const range = periodRange(this.period(), this.today());
    if (range) {
      this.from.set(range.from);
      this.to.set(range.to);
    }
  }

  /** Cửa hàng có quyền xem thống kê; không tải được danh sách thì dùng mã cửa hàng của quyền. */
  setStores(
    stores: readonly StoreDto[] | null,
    viewable: (storeId: string) => boolean,
    ids: readonly string[],
  ): void {
    const choices: StoreChoice[] = [{ label: ALL_STORES, value: null }];
    for (const s of stores ?? []) {
      if (s.storeId && viewable(s.storeId)) {
        choices.push({ label: s.name ?? s.storeId, value: s.storeId });
      }
    }
    if (choices.length === 1) {
      [...ids].sort().forEach((id) => choices.push({ label: id, value: id }));
    }
    this.stores.set(choices);
  }
}

/**
 * Một lần tải số liệu thống kê (phần tải của ReportPage): chỉ kết quả của lần tải mới nhất được
 * hiện (kết quả về muộn của bộ lọc cũ bị bỏ). Lỗi thì xoá số liệu cũ, giữ câu lỗi cho trạng thái
 * lỗi có nút Thử lại (không để màn hình nửa cũ nửa mới).
 */
export class ReportQuery<D> {
  readonly data = signal<D | null>(null);
  /** Bộ lọc của số liệu đang hiện. */
  readonly loaded = signal<ReportFilter | null>(null);
  readonly loading = signal(false);
  /** Câu lỗi khi tải hỏng, `null` nếu không lỗi. */
  readonly failure = signal<string | null>(null);
  /** Chưa tải xong lần nào (ô số hiện khung xương). */
  readonly first = signal(true);
  private request = 0;

  constructor(
    private readonly fetch: (filter: ReportFilter) => Promise<D>,
    private readonly notifier: Notifier,
  ) {}

  /** Tải theo bộ lọc; `null` (kỳ chưa hợp lệ): bỏ lần tải đang chạy, xoá số liệu. */
  async load(filter: ReportFilter | null): Promise<boolean> {
    const current = ++this.request;
    if (filter === null) {
      this.loading.set(false);
      this.clear(null);
      return false;
    }
    this.loading.set(true);
    try {
      const result = await this.fetch(filter);
      if (current !== this.request) {
        return false;
      }
      this.data.set(result);
      this.loaded.set(filter);
      this.failure.set(null);
      this.first.set(false);
      this.loading.set(false);
      return true;
    } catch (error) {
      if (current !== this.request) {
        return false;
      }
      const message = toProblem(error).message;
      this.loading.set(false);
      this.clear('Không tải được số liệu: ' + message);
      this.notifier.error('Không tải được số liệu thống kê', message);
      return false;
    }
  }

  private clear(failure: string | null): void {
    this.data.set(null);
    this.loaded.set(null);
    this.failure.set(failure);
    this.first.set(false);
  }
}
