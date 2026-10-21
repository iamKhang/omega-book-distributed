import { ChangeDetectionStrategy, Component, inject } from '@angular/core';

import { ReportChart } from '../components/report-chart';
import { ReportFrame } from '../components/report-frame';
import { ReportTable } from '../components/report-table';
import { ReportTile } from '../components/report-tile';
import { BATCH_COLUMNS, BILL_COLUMNS, PROMOTION_COLUMNS, VAT_COLUMNS } from '../data/campaign-data';
import { PromotionReportStore, VoucherReportStore } from '../data/campaign-report.store';

const IMPORTS = [ReportChart, ReportFrame, ReportTable, ReportTile];

/** Thống kê khuyến mãi (PromotionReportView của máy quầy). */
@Component({
  selector: 'ob-promotion-report-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: IMPORTS,
  styleUrl: './report-pages.css',
  providers: [PromotionReportStore],
  template: `
    <ob-report-frame
      [kit]="kit"
      title="Thống kê khuyến mãi"
      icon="pi-chart-pie"
      subtitle="Hiệu quả từng chương trình trong kỳ, hoá đơn có và không có khuyến mãi"
      [empty]="store.empty()"
      (refresh)="store.refresh()"
      (changed)="store.reload()"
      (exportExcel)="store.export()"
    >
      @if (store.tiles(); as t) {
        <div class="ob-report-tiles" data-testid="promotion-tiles">
          <ob-report-tile
            label="Hoá đơn có khuyến mãi"
            [tile]="t.bills"
            testId="tile-promotion-bills"
            icon="pi-receipt"
            tone="accent"
          />
          <ob-report-tile
            label="Tổng tiền giảm"
            [tile]="t.discount"
            testId="tile-promotion-discount"
            icon="pi-percentage"
            tone="warn"
          />
          <ob-report-tile
            label="Chương trình có hoá đơn"
            [tile]="t.programs"
            testId="tile-promotion-programs"
            icon="pi-megaphone"
            tone="info"
          />
        </div>
      }
      <p class="ob-note">
        Số liệu theo ngày thanh toán hoá đơn, chưa trừ hàng trả. Chỉ có từ khi hoá đơn ghi chương
        trình khuyến mãi (giai đoạn 6); hoá đơn cũ hơn tính là không có khuyến mãi. Doanh số được
        giảm: của các dòng được giảm (khuyến mãi sản phẩm) hoặc của cả hoá đơn (khuyến mãi hoá đơn).
      </p>
      <div class="grid gap-4 xl:grid-cols-2">
        <section
          class="ob-card ob-report-card flex flex-col gap-3"
          aria-labelledby="promotion-bills-title"
        >
          <h2 id="promotion-bills-title" class="ob-report-card-title">
            Hoá đơn có và không có khuyến mãi
          </h2>
          <ob-report-chart
            type="pie"
            [series]="store.pie()"
            [money]="false"
            title="Số hoá đơn có và không có khuyến mãi"
            emptyText="Không có hoá đơn nào trong kỳ"
          />
          <ob-report-table
            [columns]="billColumns"
            [rows]="store.billRows()"
            [total]="store.billTotal()"
            label="Hoá đơn có và không có khuyến mãi"
            testId="promotion-bill-table"
          />
        </section>
        <section class="ob-card ob-report-card" aria-labelledby="promotion-top-title">
          <h2 id="promotion-top-title" class="ob-report-card-title">
            Chương trình giảm nhiều nhất
          </h2>
          <ob-report-chart
            type="bars"
            [series]="store.chart()"
            title="Chương trình giảm nhiều nhất"
            emptyText="Không có chương trình nào giảm tiền trong kỳ"
            testId="promotion-chart"
          />
          @if (store.chartNote()) {
            <p class="ob-note mt-2">{{ store.chartNote() }}</p>
          }
        </section>
      </div>
      <section class="flex flex-col gap-2" aria-labelledby="promotion-table-title">
        <h2 id="promotion-table-title" class="ob-report-card-title">{{ store.tableTitle() }}</h2>
        <ob-report-table
          [columns]="programColumns"
          [rows]="store.rows()"
          [sort]="store.sort()"
          label="Các chương trình khuyến mãi"
          testId="promotion-table"
          placeholder="Không có chương trình khuyến mãi nào được dùng trong kỳ"
          (sortChange)="store.setSort($event)"
        />
      </section>
    </ob-report-frame>
  `,
})
export class PromotionReportPage {
  protected readonly store = inject(PromotionReportStore);
  protected readonly kit = this.store.kit;
  protected readonly billColumns = BILL_COLUMNS;
  protected readonly programColumns = PROMOTION_COLUMNS;

  constructor() {
    void this.kit.loadStores();
    void this.store.reload();
  }
}

/** Thống kê voucher (VoucherReportView của máy quầy). */
@Component({
  selector: 'ob-voucher-report-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: IMPORTS,
  styleUrl: './report-pages.css',
  providers: [VoucherReportStore],
  template: `
    <ob-report-frame
      [kit]="kit"
      title="Thống kê voucher"
      icon="pi-ticket"
      subtitle="Mã voucher phát hành, đã dùng và tiền giảm của từng đợt; hoá đơn có và không có mã"
      [empty]="store.empty()"
      (refresh)="store.refresh()"
      (changed)="store.reload()"
      (exportExcel)="store.export()"
    >
      @if (store.tiles(); as t) {
        <div class="ob-report-tiles" data-testid="voucher-tiles">
          <ob-report-tile
            label="Hoá đơn dùng mã voucher"
            [tile]="t.bills"
            testId="tile-voucher-bills"
            icon="pi-receipt"
            tone="accent"
          />
          <ob-report-tile
            label="Tiền voucher đã giảm"
            [tile]="t.discount"
            testId="tile-voucher-discount"
            icon="pi-percentage"
            tone="warn"
          />
          <ob-report-tile
            label="Mã đã dùng / phát hành"
            [tile]="t.codes"
            testId="tile-voucher-codes"
            icon="pi-ticket"
            tone="info"
          />
        </div>
      }
      <p class="ob-note">
        Hoá đơn tính theo ngày thanh toán tại cửa hàng bán, chưa trừ hàng trả. Mã tạo, phát hành,
        huỷ, hết hạn tính theo ngày xảy ra trong kỳ; tỉ lệ dùng = số lần dùng / số mã phát hành
        trong kỳ. Lần dùng đã được khôi phục (khách trả cả hoá đơn) không tính.
      </p>
      <div class="grid gap-4 xl:grid-cols-2">
        <section
          class="ob-card ob-report-card flex flex-col gap-3"
          aria-labelledby="voucher-bills-title"
        >
          <h2 id="voucher-bills-title" class="ob-report-card-title">
            Hoá đơn có và không có mã voucher
          </h2>
          <ob-report-chart
            type="pie"
            [series]="store.pie()"
            [money]="false"
            title="Số hoá đơn có và không có mã voucher"
            emptyText="Không có hoá đơn nào trong kỳ"
          />
          <ob-report-table
            [columns]="billColumns"
            [rows]="store.billRows()"
            [total]="store.billTotal()"
            label="Hoá đơn có và không có mã voucher"
            testId="voucher-bill-table"
          />
        </section>
        <section
          class="ob-card ob-report-card flex flex-col gap-3"
          aria-labelledby="voucher-vat-title"
        >
          <h2 id="voucher-vat-title" class="ob-report-card-title">
            Tiền voucher đã giảm theo thuế suất
          </h2>
          <ob-report-table
            [columns]="vatColumns"
            [rows]="store.vatRows()"
            [total]="store.vatTotal()"
            label="Tiền voucher đã giảm theo thuế suất"
            testId="voucher-vat-table"
            placeholder="Không có tiền voucher đã giảm trong kỳ"
          />
        </section>
      </div>
      <section class="ob-card ob-report-card" aria-labelledby="voucher-top-title">
        <h2 id="voucher-top-title" class="ob-report-card-title">Đợt giảm nhiều nhất</h2>
        <ob-report-chart
          type="bars"
          [series]="store.chart()"
          title="Đợt giảm nhiều nhất"
          emptyText="Không có đợt nào giảm tiền trong kỳ"
          testId="voucher-chart"
        />
        @if (store.chartNote()) {
          <p class="ob-note mt-2">{{ store.chartNote() }}</p>
        }
      </section>
      <section class="flex flex-col gap-2" aria-labelledby="voucher-table-title">
        <h2 id="voucher-table-title" class="ob-report-card-title">{{ store.tableTitle() }}</h2>
        <ob-report-table
          [columns]="batchColumns"
          [rows]="store.rows()"
          [sort]="store.sort()"
          label="Các đợt phát hành voucher"
          testId="voucher-table"
          placeholder="Không có đợt voucher nào có số liệu trong kỳ"
          (sortChange)="store.setSort($event)"
        />
      </section>
    </ob-report-frame>
  `,
})
export class VoucherReportPage {
  protected readonly store = inject(VoucherReportStore);
  protected readonly kit = this.store.kit;
  protected readonly billColumns = BILL_COLUMNS;
  protected readonly vatColumns = VAT_COLUMNS;
  protected readonly batchColumns = BATCH_COLUMNS;

  constructor() {
    void this.kit.loadStores();
    void this.store.reload();
  }
}
