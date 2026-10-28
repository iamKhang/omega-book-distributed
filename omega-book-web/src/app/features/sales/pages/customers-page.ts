import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { ProgressBarModule } from 'primeng/progressbar';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { CanDirective } from '../../../core/access/can.directive';
import { CustomerControllerService } from '../../../core/api/endpoints/customer-controller/customer-controller.service';
import { CustomerHistoryControllerService } from '../../../core/api/endpoints/customer-history-controller/customer-history-controller.service';
import type {
  CustomerDto,
  CustomerPurchaseSummaryDto,
  PageResponseCustomerDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { CustomerFormDialog } from '../../../shared/ui/customer-form-dialog';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { AGE_GROUPS, CUSTOMER_RANKS, GENDERS } from '../../../shared/utils/catalog-labels';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { TableExporter } from '../../../shared/utils/table-export';
import { initials } from '../../../shared/utils/text';
import {
  CustomerFilters,
  NO_CUSTOMER_FILTERS,
  birthdayText,
  customerParams,
  customerTable,
  genderLabel,
  rankLabel,
  rankProgress,
  rankTone,
  toNextRank,
} from '../data/customer-text';
import { sinceText } from '../data/customer-history';

/**
 * Màn hình Khách hàng (CustomersView của máy quầy): tìm theo mã, số điện thoại, tên; lọc giới
 * tính, hạng, độ tuổi; chi tiết điểm và hạng; xuất Excel đúng danh sách đang lọc; thêm, sửa cần
 * CUSTOMER_EDIT (khách vãng lai không sửa được).
 */
@Component({
  selector: 'ob-customers-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ButtonModule,
    DrawerModule,
    ProgressBarModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    CustomerFormDialog,
    DetailHeader,
    ListRow,
    ListView,
    PageHeader,
  ],
  templateUrl: './customers-page.html',
  styles: `
    .ob-customer-rank {
      display: flex;
      flex-direction: column;
      gap: 0.6rem;
      padding: 1rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface-muted);
    }
  `,
})
export class CustomersPage {
  private readonly api = inject(CustomerControllerService);
  private readonly history = inject(CustomerHistoryControllerService);
  private readonly access = inject(AccessService);
  private readonly notifier = inject(Notifier);
  private readonly exporter = inject(TableExporter);
  private readonly dialog = viewChild.required(CustomerFormDialog);

  protected readonly list = new PagedList<CustomerDto, CustomerFilters>(
    async (query, page, size) =>
      toPage(
        (await firstValueFrom(
          this.api.customerSearch(customerParams(query.text, query.filters, page, size), {
            context: silentErrors(),
          }),
        )) as PageResponseCustomerDto,
      ),
    NO_CUSTOMER_FILTERS,
  );

  protected readonly genders = [{ label: 'Giới tính', value: null }, ...GENDERS];
  protected readonly ranks = [{ label: 'Hạng', value: null }, ...CUSTOMER_RANKS];
  protected readonly ages = [{ label: 'Độ tuổi', value: null }, ...AGE_GROUPS];

  protected readonly selected = signal<CustomerDto | null>(null);
  protected readonly detailOpen = signal(false);
  protected readonly exporting = signal(false);
  /** Tóm tắt mua hàng của khách đang xem (cần BILL_VIEW; khách vãng lai không có). */
  protected readonly purchases = signal<CustomerPurchaseSummaryDto | null>(null);
  protected readonly canBills = computed(() => this.access.can('BILL_VIEW'));
  protected readonly progress = computed(() => {
    const customer = this.selected();
    const value = customer ? rankProgress(customer) : null;
    return value === null ? null : Math.round(value * 100);
  });

  protected readonly number = formatNumber;
  protected readonly money = formatMoney;
  protected readonly since = (value: string | undefined) => sinceText(value);
  protected readonly date = formatDate;
  protected readonly rankLabel = rankLabel;
  protected readonly rankTone = rankTone;
  protected readonly genderLabel = genderLabel;
  protected readonly toNextRank = toNextRank;
  protected readonly avatar = (customer: CustomerDto) =>
    customer.defaultCustomer ? 'KL' : initials(customer.name);
  protected readonly birthdayText = (date: string | undefined) => birthdayText(date);

  private loadRequest = 0;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilter(patch: Partial<CustomerFilters>): void {
    void this.list.setFilters(patch);
  }

  /** Mở chi tiết rồi đọc lại khách từ máy chủ (CustomersView.load). */
  protected async open(customer: CustomerDto): Promise<void> {
    const request = ++this.loadRequest;
    this.selected.set(customer);
    this.detailOpen.set(true);
    this.purchases.set(null);
    if (this.canBills() && !customer.defaultCustomer) {
      void this.loadPurchases(customer.customerId!, request);
    }
    try {
      const fresh = await firstValueFrom(
        this.api.customerCustomer(customer.customerId!, { context: silentErrors() }),
      );
      if (request === this.loadRequest) {
        this.selected.set(fresh);
      }
    } catch {
      // Giữ dòng đang có
    }
  }

  private async loadPurchases(customerId: string, request: number): Promise<void> {
    try {
      const summary = await firstValueFrom(
        this.history.customerHistoryHistorySummary(customerId, {}, { context: silentErrors() }),
      );
      if (request === this.loadRequest) {
        this.purchases.set(summary);
      }
    } catch {
      // Không có số liệu: vẫn mở được Lịch sử mua hàng
    }
  }

  protected openCreate(): void {
    this.dialog().openCreate();
  }

  protected openEdit(customer: CustomerDto): void {
    if (customer.defaultCustomer) {
      this.notifier.warn('Không được sửa khách hàng mặc định (khách vãng lai)');
      return;
    }
    this.dialog().openEdit(customer);
  }

  protected async onSaved(event: { customer: CustomerDto; created: boolean }): Promise<void> {
    const id = event.customer.customerId!;
    this.notifier.success(
      event.created ? `Đã thêm khách hàng ${id}` : `Đã cập nhật thông tin khách hàng ${id}`,
    );
    if (event.created) {
      await this.list.searchFor(id);
    } else {
      await this.list.reload();
    }
    void this.open(event.customer);
  }

  /** Xuất đúng danh sách đang hiển thị theo bộ lọc hiện tại (mọi trang). */
  protected async export(): Promise<void> {
    if ((this.list.result()?.totalElements ?? 0) === 0) {
      this.notifier.warn('Danh sách khách hàng đang trống, không có gì để xuất');
      return;
    }
    const query = this.list.query();
    this.exporting.set(true);
    try {
      const all = await collectPages<CustomerDto>(async (page) =>
        toPage(
          (await firstValueFrom(
            this.api.customerSearch(
              customerParams(query.text, query.filters, page, MAX_PAGE_SIZE),
              { context: silentErrors() },
            ),
          )) as PageResponseCustomerDto,
        ),
      );
      const table = customerTable(all);
      await this.exporter.save(table, table.fileName!);
      this.notifier.success(`Đã xuất ${formatNumber(all.length)} khách hàng ra ${table.fileName}`);
    } catch (error) {
      this.notifier.error('Không thể xuất file Excel: ' + describe(toProblem(error)));
    } finally {
      this.exporting.set(false);
    }
  }
}
