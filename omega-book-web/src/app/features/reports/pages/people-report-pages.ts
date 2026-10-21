import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TabsModule } from 'primeng/tabs';

import { ReportChart } from '../components/report-chart';
import { ReportFrame } from '../components/report-frame';
import { ReportTable } from '../components/report-table';
import { ReportTile } from '../components/report-tile';
import {
  CASHIER_COLUMNS,
  GROUP_COLUMNS,
  RANK_COLUMNS,
  SELLER_COLUMNS,
  TOP_COLUMNS,
} from '../data/people-data';
import {
  CustomerReportStore,
  CustomerTab,
  EmployeeReportStore,
  EmployeeTab,
} from '../data/people-report.store';

/** Thống kê khách hàng (CustomerReportView của máy quầy). */
@Component({
  selector: 'ob-customer-report-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    SelectButtonModule,
    TabsModule,
    ReportChart,
    ReportFrame,
    ReportTable,
    ReportTile,
  ],
  styleUrl: './report-pages.css',
  providers: [CustomerReportStore],
  template: `
    <ob-report-frame
      [kit]="kit"
      title="Thống kê khách hàng"
      icon="pi-users"
      subtitle="Khách thành viên mua hàng theo hạng, giới tính, tuổi; khách mới, quay lại và mua nhiều nhất"
      [empty]="store.empty()"
      (refresh)="store.refresh()"
      (changed)="store.reload()"
      (exportExcel)="store.export()"
    >
      @if (store.tiles(); as t) {
        <div class="ob-report-tiles" data-testid="customer-tiles">
          <ob-report-tile
            label="Hoá đơn có khách thành viên"
            [tile]="t['memberShare']"
            testId="tile-member-share"
            icon="pi-id-card"
            tone="accent"
          />
          <ob-report-tile
            label="Khách thành viên mua hàng"
            [tile]="t['customers']"
            testId="tile-customers"
            icon="pi-users"
            tone="info"
          />
          <ob-report-tile
            label="Khách mới"
            [tile]="t['newCustomers']"
            testId="tile-new-customers"
            icon="pi-user-plus"
            tone="success"
          />
          <ob-report-tile
            label="Khách quay lại"
            [tile]="t['returning']"
            testId="tile-returning"
            icon="pi-replay"
            tone="accent"
          />
          <ob-report-tile
            label="Tỉ lệ mua lại trong kỳ"
            [tile]="t['repeat']"
            testId="tile-repeat"
            icon="pi-sync"
            tone="info"
          />
          <ob-report-tile
            label="Doanh thu thuần / khách"
            [tile]="t['revenuePerCustomer']"
            testId="tile-revenue-per-customer"
            icon="pi-wallet"
            tone="success"
          />
        </div>
      }
      <p class="ob-note">
        Chỉ tính khách thành viên (hoá đơn khách lẻ không gắn với khách nào). Khách mới: mua lần đầu
        trên toàn chuỗi trong kỳ; khách quay lại: đã mua trước kỳ. Doanh thu đã trừ hàng trả.
      </p>

      <p-tabs [value]="store.tab()" (valueChange)="setTab($event)">
        <p-tablist>
          <p-tab value="rank" data-testid="customer-tab-rank">Theo hạng thành viên</p-tab>
          <p-tab value="demographic" data-testid="customer-tab-demographic"
            >Theo giới tính, tuổi</p-tab
          >
          <p-tab value="top" data-testid="customer-tab-top">Khách mua nhiều nhất</p-tab>
        </p-tablist>
      </p-tabs>

      @switch (store.tab()) {
        @case ('rank') {
          <div class="grid gap-4 xl:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
            <section class="ob-card ob-report-card" aria-label="Tỉ trọng doanh thu theo hạng">
              <ob-report-chart
                type="pie"
                [series]="store.rankPie()"
                title="Doanh thu thuần theo hạng thành viên"
                emptyText="Không có khách thành viên mua hàng trong kỳ"
              />
            </section>
            <ob-report-table
              [columns]="rankColumns"
              [rows]="store.ranks().rows"
              [total]="store.ranks().total"
              label="Theo hạng thành viên"
              testId="customer-rank-table"
              placeholder="Không có khách thành viên mua hàng trong kỳ"
            />
          </div>
        }
        @case ('demographic') {
          <section
            class="ob-card ob-report-card flex flex-col gap-3"
            aria-labelledby="customer-demo-title"
          >
            <div class="flex flex-wrap items-start gap-3">
              <div class="grow">
                <h2 id="customer-demo-title" class="ob-report-card-title">
                  Khách mua theo giới tính và nhóm tuổi
                </h2>
                <p class="ob-note">
                  Giới tính và tuổi tại ngày cuối kỳ; "Không rõ": khách chưa có ngày sinh hoặc giới
                  tính
                </p>
              </div>
              <div class="flex flex-col gap-1">
                <span class="ob-label" id="customer-measure-label">Biểu đồ theo</span>
                <p-selectbutton
                  [options]="measures"
                  optionLabel="label"
                  optionValue="value"
                  [allowEmpty]="false"
                  ariaLabelledBy="customer-measure-label"
                  [ngModel]="store.byRevenue()"
                  (ngModelChange)="store.setByRevenue($event)"
                />
              </div>
            </div>
            <ob-report-chart
              type="stacked"
              [series]="store.demographicChart()"
              [money]="store.byRevenue()"
              title="Khách mua theo giới tính và nhóm tuổi"
              emptyText="Không có khách thành viên mua hàng trong kỳ"
            />
          </section>
          <ob-report-table
            [columns]="groupColumns"
            [rows]="store.groups().rows"
            [total]="store.groups().total"
            label="Theo giới tính, tuổi"
            testId="customer-demographic-table"
            placeholder="Không có khách thành viên mua hàng trong kỳ"
          />
        }
        @case ('top') {
          <p class="ob-note">
            Tối đa 20 khách có doanh thu thuần cao nhất trong kỳ; số điện thoại đã che bớt để bảo vệ
            dữ liệu cá nhân.
          </p>
          <ob-report-table
            [columns]="topColumns"
            [rows]="store.top()"
            label="Khách mua nhiều nhất"
            testId="customer-top-table"
            placeholder="Không có khách thành viên mua hàng trong kỳ"
          />
        }
      }
    </ob-report-frame>
  `,
})
export class CustomerReportPage {
  protected readonly store = inject(CustomerReportStore);
  protected readonly kit = this.store.kit;
  protected readonly rankColumns = RANK_COLUMNS;
  protected readonly groupColumns = GROUP_COLUMNS;
  protected readonly topColumns = TOP_COLUMNS;
  protected readonly measures = [
    { label: 'Số khách mua', value: false },
    { label: 'Doanh thu thuần', value: true },
  ];

  constructor() {
    void this.kit.loadStores();
    void this.store.reload();
  }

  protected setTab(value: string | number | undefined): void {
    this.store.setTab(value as CustomerTab);
  }
}

/** Thống kê nhân viên (EmployeeReportView của máy quầy). */
@Component({
  selector: 'ob-employee-report-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TabsModule, ReportChart, ReportFrame, ReportTable, ReportTile],
  styleUrl: './report-pages.css',
  providers: [EmployeeReportStore],
  template: `
    <ob-report-frame
      [kit]="kit"
      title="Thống kê nhân viên"
      icon="pi-user"
      subtitle="Bán hàng theo người bán và ca thu ngân trong kỳ"
      [empty]="store.empty()"
      (refresh)="store.refresh()"
      (changed)="store.reload()"
      (exportExcel)="store.export()"
    >
      @if (store.tiles(); as t) {
        <div class="ob-report-tiles" data-testid="employee-tiles">
          <ob-report-tile
            label="Người bán có hoá đơn"
            [tile]="t['sellers']"
            testId="tile-sellers"
            icon="pi-users"
            tone="accent"
          />
          <ob-report-tile
            label="Số hoá đơn"
            [tile]="t['bills']"
            testId="tile-employee-bills"
            icon="pi-receipt"
            tone="info"
          />
          <ob-report-tile
            label="Doanh thu thuần"
            [tile]="t['revenue']"
            testId="tile-employee-revenue"
            icon="pi-wallet"
            tone="success"
          />
        </div>
      }
      <section class="ob-card ob-report-card" aria-labelledby="employee-chart-title">
        <h2 id="employee-chart-title" class="ob-report-card-title">
          Doanh thu thuần theo người bán
        </h2>
        <p class="ob-note mb-2">Sắp theo tên, không xếp hạng</p>
        <ob-report-chart
          type="bars"
          [series]="store.chart()"
          title="Doanh thu thuần theo người bán"
          emptyText="Không có doanh thu trong kỳ"
          testId="employee-chart"
        />
      </section>

      <p-tabs [value]="tab()" (valueChange)="setTab($event)">
        <p-tablist>
          <p-tab value="sellers" data-testid="employee-tab-sellers">Người bán</p-tab>
          @if (store.hasCashiers()) {
            <p-tab value="cashiers" data-testid="employee-tab-cashiers">Ca thu ngân</p-tab>
          }
        </p-tablist>
      </p-tabs>

      @if (tab() === 'sellers') {
        <p class="ob-note">
          Sắp theo tên, không xếp hạng: đọc kèm số ngày có bán và cửa hàng. Hàng trả, đổi hàng tính
          cho người bán hoá đơn gốc, vào ngày duyệt; doanh thu thuần chưa gồm VAT.
        </p>
        <ob-report-table
          [columns]="sellerColumns"
          [rows]="store.sellers()"
          [profit]="store.profit()"
          [sort]="store.sellerSort()"
          label="Người bán"
          testId="employee-seller-table"
          placeholder="Không có nhân viên nào bán hàng trong kỳ"
          (sortChange)="store.setSellerSort($event)"
        />
        <p class="ob-note" data-testid="employee-seller-totals">{{ store.sellerTotals() }}</p>
      } @else {
        <p class="ob-note">
          Ca thu ngân theo ngày làm việc của ca; tiền thiếu ghi số dương. Ngưỡng lệch là ngưỡng của
          từng cửa hàng.
        </p>
        <ob-report-table
          [columns]="cashierColumns"
          [rows]="store.cashiers()"
          [sort]="store.cashierSort()"
          label="Ca thu ngân"
          testId="employee-cashier-table"
          placeholder="Không có ca thu ngân nào trong kỳ"
          (sortChange)="store.setCashierSort($event)"
        />
      }
    </ob-report-frame>
  `,
})
export class EmployeeReportPage {
  protected readonly store = inject(EmployeeReportStore);
  protected readonly kit = this.store.kit;
  protected readonly sellerColumns = SELLER_COLUMNS;
  protected readonly cashierColumns = CASHIER_COLUMNS;
  /** Không có quyền xem quỹ (không có thẻ ca thu ngân): luôn ở thẻ người bán. */
  protected readonly tab = computed<EmployeeTab>(() =>
    this.store.hasCashiers() ? this.store.tab() : 'sellers',
  );

  constructor() {
    void this.kit.loadStores();
    void this.store.reload();
  }

  protected setTab(value: string | number | undefined): void {
    this.store.setTab(value as EmployeeTab);
  }
}
