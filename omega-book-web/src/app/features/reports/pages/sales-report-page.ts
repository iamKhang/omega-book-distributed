import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { SelectModule } from 'primeng/select';
import { TabsModule } from 'primeng/tabs';

import type { ReportGrouping } from '../../../core/api/model';
import { DocumentsDialog } from '../components/documents-dialog';
import { ReportChart } from '../components/report-chart';
import { ReportFrame } from '../components/report-frame';
import { ReportTable } from '../components/report-table';
import { ReportTile } from '../components/report-tile';
import { ReportDocumentsStore } from '../data/report-documents.store';
import { GROUPINGS } from '../data/report-format';
import {
  Line,
  PAYMENT_COLUMNS,
  PERIOD_COLUMNS,
  STORE_COLUMNS,
  VAT_COLUMNS,
} from '../data/sales-data';
import { SalesReportStore } from '../data/sales-report.store';

type Tab = 'period' | 'store' | 'vat' | 'payment';

/** Thống kê doanh thu (SalesReportView của máy quầy). */
@Component({
  selector: 'ob-sales-report-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    SelectModule,
    TabsModule,
    DocumentsDialog,
    ReportChart,
    ReportFrame,
    ReportTable,
    ReportTile,
  ],
  styleUrl: './report-pages.css',
  providers: [SalesReportStore, ReportDocumentsStore],
  template: `
    <ob-report-frame
      [kit]="kit"
      title="Thống kê doanh thu"
      icon="pi-chart-line"
      subtitle="Doanh thu, hoá đơn, hàng trả, thuế và thanh toán theo kỳ; bấm vào cột hoặc mở một dòng để xem chứng từ"
      [empty]="store.empty()"
      (refresh)="store.refresh()"
      (changed)="store.reload()"
      (exportExcel)="store.export()"
    >
      <div extras class="flex flex-col gap-1">
        <label class="ob-label" for="report-grouping">Nhóm theo</label>
        <p-select
          appendTo="body"
          inputId="report-grouping"
          ariaLabel="Nhóm theo"
          [options]="groupings"
          optionLabel="label"
          optionValue="value"
          [ngModel]="store.grouping()"
          (ngModelChange)="setGrouping($event)"
        />
      </div>

      @if (store.tiles(); as t) {
        <div class="ob-report-tiles" data-testid="sales-tiles">
          <ob-report-tile
            label="Doanh thu thuần (chưa VAT)"
            [tile]="t.revenue"
            testId="tile-revenue"
            icon="pi-wallet"
            tone="accent"
          />
          <ob-report-tile
            label="Số hoá đơn"
            [tile]="t.bills"
            testId="tile-bills"
            icon="pi-receipt"
            tone="info"
          />
          <ob-report-tile
            label="Trung bình / hoá đơn"
            [tile]="t.average"
            testId="tile-average"
            icon="pi-calculator"
            tone="accent"
          />
          <ob-report-tile
            label="Số lượng / hoá đơn"
            [tile]="t.quantity"
            testId="tile-quantity"
            icon="pi-box"
            tone="neutral"
          />
          <ob-report-tile
            label="Hàng bán bị trả lại"
            [tile]="t.returns"
            testId="tile-returns"
            icon="pi-replay"
            tone="danger"
          />
          @if (t.profit) {
            <ob-report-tile
              label="Lợi nhuận gộp"
              [tile]="t.profit"
              testId="tile-profit"
              icon="pi-chart-line"
              tone="success"
            />
          }
        </div>
      }
      @if (store.warning(); as warning) {
        <div class="ob-callout ob-callout-warn" role="note">
          <i class="pi pi-exclamation-triangle mt-0.5" aria-hidden="true"></i>
          <span>{{ warning }}</span>
        </div>
      }

      <section class="ob-card ob-report-card" aria-labelledby="sales-chart-title">
        <h2 id="sales-chart-title" class="ob-report-card-title">{{ store.chartTitle() }}</h2>
        <p class="ob-note mb-2">Bấm vào cột để xem các chứng từ của khoảng ngày</p>
        <ob-report-chart
          type="columns"
          [series]="store.chart()"
          [title]="store.chartTitle()"
          [clickable]="true"
          emptyText="Không có doanh thu trong kỳ"
          testId="sales-chart"
          (pick)="openPoint($event)"
        />
      </section>

      <p-tabs [value]="tab()" (valueChange)="setTab($event)">
        <p-tablist>
          <p-tab value="period">Theo thời gian</p-tab>
          @if (store.storeRows().length > 0) {
            <p-tab value="store">Theo cửa hàng</p-tab>
          }
          <p-tab value="vat">Thuế GTGT</p-tab>
          <p-tab value="payment">Thanh toán</p-tab>
        </p-tablist>
      </p-tabs>

      @switch (currentTab()) {
        @case ('period') {
          <ob-report-table
            [columns]="periodColumns"
            [rows]="store.periodRows()"
            [total]="store.periodTotal()"
            [profit]="store.profit()"
            [compare]="store.comparing()"
            [sort]="store.periodSort()"
            [openable]="true"
            label="Theo thời gian"
            testId="sales-period-table"
            (sortChange)="store.setPeriodSort($event)"
            (open)="openLine($event)"
          />
        }
        @case ('store') {
          <ob-report-table
            [columns]="storeColumns"
            [rows]="store.storeRows()"
            [total]="store.storeTotal()"
            [profit]="store.profit()"
            [sort]="store.storeSort()"
            label="Theo cửa hàng"
            testId="sales-store-table"
            (sortChange)="store.setStoreSort($event)"
          />
        }
        @case ('vat') {
          <ob-report-table
            [columns]="vatColumns"
            [rows]="store.vatRows()"
            [total]="store.vatTotal()"
            label="Thuế GTGT"
            testId="sales-vat-table"
          />
        }
        @case ('payment') {
          <div class="grid gap-4 lg:grid-cols-2">
            <section class="ob-card ob-report-card" aria-label="Tỉ trọng thanh toán">
              <ob-report-chart
                type="pie"
                [series]="store.paymentChart()"
                title="Doanh số theo hình thức thanh toán"
                emptyText="Chưa có hoá đơn trong kỳ"
              />
            </section>
            <ob-report-table
              [columns]="paymentColumns"
              [rows]="store.paymentRows()"
              label="Thanh toán"
              testId="sales-payment-table"
            />
          </div>
        }
      }
    </ob-report-frame>
    <ob-documents-dialog />
  `,
})
export class SalesReportPage {
  protected readonly store = inject(SalesReportStore);
  protected readonly kit = this.store.kit;
  private readonly documents = inject(ReportDocumentsStore);
  protected readonly groupings = [...GROUPINGS];
  protected readonly periodColumns = PERIOD_COLUMNS;
  protected readonly storeColumns = STORE_COLUMNS;
  protected readonly vatColumns = VAT_COLUMNS;
  protected readonly paymentColumns = PAYMENT_COLUMNS;
  protected readonly tab = signal<Tab>('period');

  constructor() {
    void this.kit.loadStores();
    void this.store.reload();
  }

  /** Thẻ "Theo cửa hàng" biến mất khi chỉ xem một cửa hàng: về "Theo thời gian". */
  protected currentTab(): Tab {
    const tab = this.tab();
    return tab === 'store' && this.store.storeRows().length === 0 ? 'period' : tab;
  }

  protected setTab(value: string | number | undefined): void {
    this.tab.set(value as Tab);
  }

  protected setGrouping(grouping: ReportGrouping): void {
    void this.store.setGrouping(grouping);
  }

  /** Bấm cột thứ `index` của biểu đồ: chứng từ của khoảng ngày đó. */
  protected openPoint(index: number): void {
    const point = this.kit.data()?.series?.[index];
    if (point?.from && point.to) {
      void this.documents.show(this.kit.query.loaded()?.storeId ?? null, point.from, point.to);
    }
  }

  protected openLine(line: Line): void {
    if (line.point?.from && line.point.to) {
      void this.documents.show(
        this.kit.query.loaded()?.storeId ?? null,
        line.point.from,
        line.point.to,
      );
    }
  }
}
