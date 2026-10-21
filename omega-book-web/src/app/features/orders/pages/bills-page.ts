import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  linkedSignal,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { IconFieldModule } from 'primeng/iconfield';
import { InputIconModule } from 'primeng/inputicon';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { firstValueFrom } from 'rxjs';

import { CanDirective } from '../../../core/access/can.directive';
import { BillControllerService } from '../../../core/api/endpoints/bill-controller/bill-controller.service';
import type { BillDto, BillSummaryDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { DateRangeFilter } from '../../../shared/ui/date-range-filter';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { DateRange } from '../../../shared/utils/date-range';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList, SEARCH_DELAY } from '../../../shared/utils/paged-list';
import { initials } from '../../../shared/utils/text';
import { methodName } from '../../../shared/utils/payment-methods';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { TableExporter } from '../../../shared/utils/table-export';
import { Breakdown, MoneyBox } from '../../../shared/ui/money-box';
import { BillFilters, NO_BILL_FILTERS, billParams } from '../data/order-queries';
import {
  PRICE_RANGES,
  billDiscountCaption,
  billTable,
  billTotals,
  customerText,
  lineNote,
  methodTone,
  points,
  promotionText,
  voucherText,
} from '../data/order-text';

/**
 * Quản lí đơn bán (BillsView của máy quầy, thay OrderManagement_GUI): hoá đơn đã thanh toán, mới
 * nhất trước; máy chủ lọc theo mã hoá đơn, khách hàng, ngày mua, số tiền khách trả và chia trang;
 * chi tiết trong ngăn kéo; in lại hoá đơn PDF; xuất Excel mọi hoá đơn khớp bộ lọc; "Tạo đổi trả"
 * mở Tạo đơn đổi trả với hoá đơn đang xem.
 */
@Component({
  selector: 'ob-bills-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DrawerModule,
    IconFieldModule,
    InputIconModule,
    InputTextModule,
    SelectModule,
    TableModule,
    TagModule,
    CanDirective,
    DateRangeFilter,
    ListRow,
    ListView,
    DetailHeader,
    ErrorState,
    LoadingState,
    PageHeader,
    MoneyBox,
    Breakdown,
  ],
  templateUrl: './bills-page.html',
  styleUrl: '../documents.css',
})
export class BillsPage {
  private readonly api = inject(BillControllerService);
  private readonly notifier = inject(Notifier);
  private readonly exporter = inject(TableExporter);
  private readonly printer = inject(PdfPrinter);
  private readonly router = inject(Router);

  protected readonly list = new PagedList<BillSummaryDto, BillFilters>(
    async (query, page, size) =>
      toPage(
        await firstValueFrom(
          this.api.billSearch(billParams(query.text, query.filters, page, size), {
            context: silentErrors(),
          }),
        ),
      ),
    NO_BILL_FILTERS,
  );

  protected readonly prices = [{ label: 'Tổng tiền: Tất cả', value: null }, ...PRICE_RANGES];
  /** Chữ ô "Khách hàng"; "Xoá bộ lọc" xoá luôn ô này. */
  protected readonly customerInput = linkedSignal(() => this.list.filters().customer ?? '');
  protected readonly selected = signal<BillSummaryDto | null>(null);
  protected readonly bill = signal<BillDto | null>(null);
  protected readonly loadError = signal<string | null>(null);
  protected readonly detailOpen = signal(false);
  protected readonly exporting = signal(false);
  protected readonly printing = signal(false);

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly methodName = methodName;
  protected readonly initials = initials;
  protected readonly methodTone = methodTone;
  protected readonly customerText = customerText;
  protected readonly promotionText = promotionText;
  protected readonly voucherText = voucherText;
  protected readonly points = points;
  protected readonly lineNote = lineNote;
  protected readonly totals = billTotals;
  protected readonly discountCaption = billDiscountCaption;

  private loadRequest = 0;
  private customerTimer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    void this.list.searchNow();
    inject(DestroyRef).onDestroy(() => this.cancelCustomerTimer());
  }

  /** Ô "Khách hàng": gõ xong (dừng 400 ms) hoặc Enter thì tìm lại (TextFilter). */
  protected typeCustomer(value: string): void {
    this.customerInput.set(value);
    this.cancelCustomerTimer();
    this.customerTimer = setTimeout(() => this.applyCustomer(), SEARCH_DELAY);
  }

  protected applyCustomer(): void {
    this.cancelCustomerTimer();
    const value = this.customerInput().trim() || null;
    if (value !== this.list.filters().customer) {
      void this.list.setFilters({ customer: value });
    }
  }

  protected setDates(range: DateRange): void {
    void this.list.setFilters({ from: range.from, to: range.to });
  }

  protected setFilter(patch: Partial<BillFilters>): void {
    void this.list.setFilters(patch);
  }

  /** Mở chi tiết rồi tải hoá đơn đầy đủ. */
  protected async open(summary: BillSummaryDto): Promise<void> {
    const request = ++this.loadRequest;
    this.selected.set(summary);
    this.bill.set(null);
    this.loadError.set(null);
    this.detailOpen.set(true);
    try {
      const bill = await firstValueFrom(
        this.api.billBill(summary.orderId!, { context: silentErrors() }),
      );
      if (request === this.loadRequest) {
        this.bill.set(bill);
      }
    } catch (error) {
      if (request === this.loadRequest) {
        this.loadError.set(describe(toProblem(error)));
      }
    }
  }

  protected hasNonReturnable(bill: BillDto): boolean {
    return (bill.lines ?? []).some((line) => !line.returnable);
  }

  /** In lại hoá đơn: PDF máy chủ dựng (cùng mẫu với máy quầy). */
  protected async print(bill: BillDto): Promise<void> {
    if (this.printing() || !bill.orderId) {
      return;
    }
    this.printing.set(true);
    try {
      await this.printer.print(`/api/bills/${encodeURIComponent(bill.orderId)}/pdf`);
    } catch (error) {
      this.notifier.error('Không thể xuất file hóa đơn', toProblem(error).message);
    } finally {
      this.printing.set(false);
    }
  }

  protected createReturn(bill: BillDto): void {
    void this.router.navigate(['/sales/returns/new'], { queryParams: { bill: bill.orderId } });
  }

  /** Xuất mọi hoá đơn khớp bộ lọc đang chọn (không chỉ trang đang xem). */
  protected async export(): Promise<void> {
    if (this.exporting()) {
      return;
    }
    const query = this.list.query();
    this.exporting.set(true);
    try {
      const all = await collectPages<BillSummaryDto>(async (page) =>
        toPage(
          await firstValueFrom(
            this.api.billSearch(billParams(query.text, query.filters, page, MAX_PAGE_SIZE), {
              context: silentErrors(),
            }),
          ),
        ),
      );
      if (all.length === 0) {
        this.notifier.info('Không có hóa đơn nào khớp điều kiện lọc');
        return;
      }
      const table = billTable(all);
      await this.exporter.save(table, table.fileName!);
      this.notifier.success(`Đã xuất ${formatNumber(all.length)} hóa đơn ra ${table.fileName}`);
    } catch (error) {
      this.notifier.error('Không thể xuất file Excel', toProblem(error).message);
    } finally {
      this.exporting.set(false);
    }
  }

  private cancelCustomerTimer(): void {
    if (this.customerTimer !== null) {
      clearTimeout(this.customerTimer);
      this.customerTimer = null;
    }
  }
}
