import { Injectable, inject, signal } from '@angular/core';
import { Observable, firstValueFrom } from 'rxjs';

import { CashSessionControllerService } from '../../../core/api/endpoints/cash-session-controller/cash-session-controller.service';
import { ReportControllerService } from '../../../core/api/endpoints/report-controller/report-controller.service';
import { ReturnControllerService } from '../../../core/api/endpoints/return-controller/return-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import { AccessService } from '../../../core/access/access.service';
import { silentErrors } from '../../../core/errors/http-context';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';

/** Một ô chỉ số của trang chủ (KpiTile của máy quầy). */
export interface Figure {
  readonly id: string;
  readonly label: string;
  readonly icon: string;
  readonly loading: boolean;
  readonly value: string;
  readonly caption: string;
  /** % thay đổi so với hôm qua đã làm tròn một chữ số, `null` khi không so được. */
  readonly delta: number | null;
}

/** Hôm nay theo giờ máy, dạng yyyy-MM-dd. */
export function today(now = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/** % thay đổi so với kỳ trước, `null` khi kỳ trước bằng 0 (như ReportFormat.change). */
export function change(current: number, previous: number): number | null {
  return previous === 0 ? null : Math.round(((current - previous) * 1000) / previous) / 10;
}

/** "+12,5%", "−3%", "0%". */
export function deltaText(delta: number): string {
  const text = formatNumber(Math.abs(delta)) + '%';
  return delta === 0 ? '0%' : (delta > 0 ? '+' : '−') + text;
}

/**
 * Chỉ số hôm nay của trang chủ (HomeController.buildFigures của máy quầy): doanh số và số hoá đơn
 * hôm nay so với hôm qua, ca đang mở, hàng sắp hết, đổi trả chờ duyệt; mỗi ô chỉ hiện khi có quyền
 * xem, ô nào tải hỏng thì ghi "—" và "Không tải được".
 */
@Injectable()
export class HomeFigures {
  private readonly access = inject(AccessService);
  private readonly reports = inject(ReportControllerService);
  private readonly cash = inject(CashSessionControllerService);
  private readonly stock = inject(StockControllerService);
  private readonly returns = inject(ReturnControllerService);

  readonly figures = signal<readonly Figure[]>([]);

  load(): void {
    const figures: Figure[] = [];
    const add = (id: string, label: string, icon: string) =>
      figures.push({ id, label, icon, loading: true, value: '', caption: '', delta: null });
    const reports = this.access.canAnywhere('REPORT_VIEW');
    const cash = this.access.canAnywhere('CASH_VIEW');
    const stock = this.access.canAnywhere('STOCK_VIEW');
    const returns = this.access.can('RETURN_VIEW');
    if (reports) {
      add('kpi-sales', 'Doanh số hôm nay', 'pi-wallet');
      add('kpi-bills', 'Số hoá đơn', 'pi-receipt');
    }
    if (cash) {
      add('kpi-cash', 'Ca đang mở', 'pi-desktop');
    }
    if (stock) {
      add('kpi-low-stock', 'Hàng sắp hết', 'pi-exclamation-triangle');
    }
    if (returns) {
      add('kpi-returns', 'Đổi trả chờ duyệt', 'pi-replay');
    }
    this.figures.set(figures);

    const context = silentErrors();
    if (reports) {
      const day = today();
      void this.run(
        this.reports.reportSales(
          { from: day, to: day, compare: 'PREVIOUS_PERIOD', grouping: 'DAY' },
          { context },
        ),
        (report) => {
          const now = report.totals;
          const before = report.compareTotals;
          this.set('kpi-sales', {
            value: formatMoney(now?.salesAmount ?? 0),
            delta: before ? change(now?.salesAmount ?? 0, before.salesAmount) : null,
            caption: before ? 'so với hôm qua' : '',
          });
          this.set('kpi-bills', {
            value: formatNumber(now?.billCount ?? 0),
            delta: before ? change(now?.billCount ?? 0, before.billCount) : null,
            caption: before ? 'so với hôm qua' : '',
          });
        },
        ['kpi-sales', 'kpi-bills'],
      );
    }
    if (cash) {
      void this.run(
        this.cash.cashSessionSearch({ status: 'OPEN', page: 0, size: 1 }, { context }),
        (page) =>
          this.set('kpi-cash', {
            value: formatNumber(page.totalElements),
            caption: 'ở các cửa hàng bạn được xem',
          }),
        ['kpi-cash'],
      );
    }
    if (stock) {
      const storeId = this.stockStore();
      void this.run(
        this.stock.stockLevels(
          { ...(storeId ? { storeId } : {}), lowOnly: true, page: 0, size: 1 },
          { context },
        ),
        (page) =>
          this.set('kpi-low-stock', {
            value: formatNumber(page.totalElements),
            caption: 'sản phẩm dưới tồn tối thiểu',
          }),
        ['kpi-low-stock'],
      );
    }
    if (returns) {
      void this.run(
        this.returns.returnSearch({ status: 'PENDING', page: 0, size: 1 }, { context }),
        (page) =>
          this.set('kpi-returns', { value: formatNumber(page.totalElements), caption: 'đơn' }),
        ['kpi-returns'],
      );
    }
  }

  /** Cửa hàng xem tồn: cửa hàng gốc nếu có quyền ở đó, không thì cửa hàng đầu tiên được xem. */
  private stockStore(): string | null {
    const access = this.access.access();
    if (this.access.can('STOCK_VIEW')) {
      return access.homeStoreId;
    }
    return access.storesWith('STOCK_VIEW')[0] ?? null;
  }

  private async run<T>(
    request: Observable<T>,
    done: (result: T) => void,
    ids: readonly string[],
  ): Promise<void> {
    try {
      done(await firstValueFrom(request));
    } catch {
      ids.forEach((id) => this.set(id, { value: '—', caption: 'Không tải được', delta: null }));
    }
  }

  private set(id: string, patch: Partial<Figure>): void {
    this.figures.update((list) =>
      list.map((f) => (f.id === id ? { ...f, ...patch, loading: false } : f)),
    );
  }
}
