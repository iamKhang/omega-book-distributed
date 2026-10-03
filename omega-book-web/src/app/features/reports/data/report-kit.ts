import { Signal, computed, inject, signal } from '@angular/core';
import { Observable, firstValueFrom } from 'rxjs';

import { ReportControllerService } from '../../../core/api/endpoints/report-controller/report-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type { ReportExportRequest, ReportHeader, Sheet } from '../../../core/api/model';
import { AccessService } from '../../../core/access/access.service';
import { HttpContext } from '@angular/common/http';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { StoresList } from '../../../shared/utils/stores-list';
import { ReportExporter } from '../../../shared/utils/table-export';
import { describeLines } from './report-format';
import { ReportFilter, ReportFilters, ReportQuery } from './report-query';

/** Mô tả một màn hình thống kê: tên báo cáo, tên file, cách gọi máy chủ, đầu số liệu. */
export interface ReportSpec<D> {
  /** "Thống kê doanh thu" (tiêu đề file Excel). */
  readonly title: string;
  /** Tên file gợi ý không dấu, không đuôi: "ThongKeDoanhThu". */
  readonly fileName: string;
  readonly withCompare: boolean;
  readonly fetch: (
    api: ReportControllerService,
    filter: ReportFilter,
    context: HttpContext,
  ) => Observable<D>;
  readonly header: (data: D) => ReportHeader | undefined;
}

/** Phần khung màn hình (ReportFrame) cần: không phụ thuộc kiểu số liệu. */
export interface ReportView {
  readonly filters: ReportFilters;
  readonly exporting: Signal<boolean>;
  readonly loading: Signal<boolean>;
  readonly failure: Signal<string | null>;
  readonly hasData: Signal<boolean>;
  readonly canExport: Signal<boolean>;
  readonly status: Signal<{ text: string; error: boolean }>;
}

/**
 * Phần chung của mọi màn hình thống kê (ReportPage của máy quầy): bộ lọc, lần tải mới nhất, dòng
 * trạng thái (phạm vi số liệu máy chủ đã trả về, hoặc lỗi của kỳ), Làm mới (tính lại kỳ chọn nhanh
 * theo hôm nay), Xuất Excel qua máy chủ. Tạo trong `withProps` của store từng màn hình.
 */
export class ReportKit<D> implements ReportView {
  readonly api = inject(ReportControllerService);
  readonly notifier = inject(Notifier);
  readonly access = inject(AccessService);
  private readonly exporter = inject(ReportExporter);
  private readonly storesList = new StoresList(inject(StockControllerService), this.notifier);

  readonly filters: ReportFilters;
  readonly query: ReportQuery<D>;
  readonly exporting = signal(false);

  readonly data = computed(() => this.query.data());
  readonly loading = computed(() => this.query.loading());
  readonly failure = computed(() => this.query.failure());
  readonly hasData = computed(() => this.query.data() !== null);

  /** Dòng trạng thái dưới bộ lọc và có phải lỗi không. */
  readonly status = computed<{ text: string; error: boolean }>(() => {
    const problem = this.filters.problem();
    if (problem) {
      return { text: problem, error: true };
    }
    if (this.query.loading()) {
      return { text: 'Đang tải số liệu...', error: false };
    }
    const failure = this.query.failure();
    if (failure) {
      return { text: failure, error: true };
    }
    const data = this.query.data();
    const loaded = this.query.loaded();
    if (data === null || loaded === null) {
      return { text: '', error: false };
    }
    return { text: this.headerLines(data, loaded).join('  ·  '), error: false };
  });

  constructor(readonly spec: ReportSpec<D>) {
    this.filters = new ReportFilters(spec.withCompare);
    this.query = new ReportQuery<D>(
      (filter) => firstValueFrom(spec.fetch(this.api, filter, silentErrors())),
      this.notifier,
    );
  }

  /** Các dòng phạm vi số liệu (cửa hàng, kỳ, so sánh) của số liệu đang hiện. */
  headerLines(data: D, filter: ReportFilter): string[] {
    return describeLines(this.spec.header(data), this.spec.withCompare ? filter.compare : null);
  }

  /** Tải danh sách cửa hàng có quyền xem thống kê (không tải lại số liệu). */
  async loadStores(): Promise<void> {
    const access = this.access.access();
    const ids = access.storesWith('REPORT_VIEW');
    const viewable = (id: string) => this.access.canAt('REPORT_VIEW', id);
    try {
      this.filters.setStores(await this.storesList.load(), viewable, ids);
    } catch (error) {
      this.filters.setStores(null, viewable, ids);
      this.notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
    }
  }

  /** Tải lại theo bộ lọc đang chọn. */
  reload(): Promise<boolean> {
    return this.query.load(this.filters.filter());
  }

  /** Làm mới: kỳ chọn nhanh tính lại theo ngày hiện tại rồi tải lại. */
  refresh(): Promise<boolean> {
    this.filters.applyPeriod();
    return this.reload();
  }

  /** Có số liệu để xuất. */
  readonly canExport = computed(
    () => this.query.data() !== null && !this.query.loading() && !this.exporting(),
  );

  /** Tên file gợi ý kèm kỳ: "ThongKeDoanhThu_2026-12-01_2026-12-31.xlsx". */
  fileNameFor(filter: ReportFilter | null): string {
    return filter === null
      ? this.spec.fileName + '.xlsx'
      : `${this.spec.fileName}_${filter.from}_${filter.to}.xlsx`;
  }

  /** Yêu cầu xuất mặc định: tiêu đề, phạm vi số liệu (+ dòng thêm), các trang tính. */
  request(sheets: Sheet[], extraLines: readonly string[] = []): ReportExportRequest | null {
    const data = this.query.data();
    const loaded = this.query.loaded();
    if (data === null || loaded === null) {
      return null;
    }
    return {
      title: this.spec.title,
      filterLines: [...this.headerLines(data, loaded), ...extraLines]
        .filter((l) => l.trim() !== '')
        .slice(0, 20),
      sheets,
      fileName: this.fileNameFor(loaded),
    };
  }

  /** Xuất Excel; `request = null`: "Chưa có số liệu để xuất". */
  async export(
    request: ReportExportRequest | null,
    success = 'Đã xuất số liệu ra ',
  ): Promise<void> {
    if (this.exporting()) {
      return;
    }
    if (request === null) {
      this.notifier.info('Chưa có số liệu để xuất');
      return;
    }
    this.exporting.set(true);
    try {
      const name = request.fileName ?? this.spec.fileName + '.xlsx';
      await this.exporter.save(request, name);
      this.notifier.success(success + name);
    } catch (error) {
      this.notifier.error('Không thể xuất file Excel', toProblem(error).message);
    } finally {
      this.exporting.set(false);
    }
  }
}
