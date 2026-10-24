import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TabsModule } from 'primeng/tabs';

import type { BookCategory, ProductKind, StationeryType } from '../../../core/api/model';
import {
  BOOK_CATEGORIES,
  PRODUCT_KINDS,
  STATIONERY_TYPES,
} from '../../../shared/utils/catalog-labels';
import { ReportChart } from '../components/report-chart';
import { ReportFrame } from '../components/report-frame';
import { ReportTable } from '../components/report-table';
import { ReportTile } from '../components/report-tile';
import {
  GROUPINGS,
  GROUP_COLUMNS,
  Grouping,
  Measure,
  PRODUCT_COLUMNS,
  SLOW_COLUMNS,
  SLOW_DAYS,
} from '../data/product-data';
import { ProductReportStore, ProductTab, SalesView } from '../data/product-report.store';

const all = <T>(label: string, choices: readonly { label: string; value: T }[]) => [
  { label, value: null },
  ...choices,
];

/** Thống kê hàng hoá (ProductReportView của máy quầy). */
@Component({
  selector: 'ob-product-report-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    InputTextModule,
    SelectModule,
    SelectButtonModule,
    TabsModule,
    ReportChart,
    ReportFrame,
    ReportTable,
    ReportTile,
  ],
  styleUrl: './report-pages.css',
  providers: [ProductReportStore],
  template: `
    <ob-report-frame
      [kit]="kit"
      title="Thống kê hàng hoá"
      icon="pi-chart-bar"
      subtitle="Sản phẩm bán trong kỳ, số liệu theo nhóm và hàng chậm bán"
      [empty]="store.empty()"
      [exportable]="store.canExport()"
      (refresh)="store.refresh()"
      (changed)="store.reload()"
      (exportExcel)="store.export()"
    >
      @if (store.tiles(); as t) {
        <div class="ob-report-tiles" data-testid="product-tiles">
          <ob-report-tile
            label="Sản phẩm bán trong kỳ"
            [tile]="t.products"
            testId="tile-products"
            icon="pi-book"
            tone="accent"
          />
          <ob-report-tile
            label="Số lượng thực bán"
            [tile]="t.quantity"
            testId="tile-net-quantity"
            icon="pi-box"
            tone="info"
          />
          <ob-report-tile
            label="Doanh thu thuần"
            [tile]="t.revenue"
            testId="tile-product-revenue"
            icon="pi-wallet"
            tone="success"
          />
        </div>
      }

      <p-tabs [value]="store.tab()" (valueChange)="setTab($event)">
        <p-tablist>
          <p-tab value="sales" data-testid="product-tab-sales">Bán hàng</p-tab>
          <p-tab value="slow" data-testid="product-tab-slow">Hàng chậm bán</p-tab>
        </p-tablist>
      </p-tabs>

      @if (store.tab() === 'sales') {
        <section class="ob-card ob-report-card flex flex-col gap-3" aria-label="Lọc sản phẩm">
          <div class="flex flex-wrap items-end gap-3">
            <label class="flex flex-col gap-1">
              <span class="ob-label">Tìm sản phẩm</span>
              <input
                pInputText
                id="product-search"
                placeholder="Mã hoặc tên sản phẩm"
                [ngModel]="store.filter().search"
                (ngModelChange)="store.setSearch($event)"
              />
            </label>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-kind">Loại</label>
              <p-select
                appendTo="body"
                inputId="product-kind"
                ariaLabel="Loại"
                [options]="kinds"
                optionLabel="label"
                optionValue="value"
                [ngModel]="store.filter().kind"
                (ngModelChange)="setKind($event)"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-the-loai-sach">Thể loại sách</label>
              <p-select
                appendTo="body"
                inputId="product-the-loai-sach"
                ariaLabel="Thể loại sách"
                [options]="categories"
                optionLabel="label"
                optionValue="value"
                [disabled]="store.filter().kind === 'STATIONERY'"
                [ngModel]="store.filter().category"
                (ngModelChange)="setCategory($event)"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-loai-vpp">Loại VPP</label>
              <p-select
                appendTo="body"
                inputId="product-loai-vpp"
                ariaLabel="Loại VPP"
                [options]="stationeryTypes"
                optionLabel="label"
                optionValue="value"
                [disabled]="store.filter().kind === 'BOOK'"
                [ngModel]="store.filter().stationeryType"
                (ngModelChange)="setStationeryType($event)"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-nha-xuat-ban">Nhà xuất bản</label>
              <p-select
                appendTo="body"
                inputId="product-nha-xuat-ban"
                ariaLabel="Nhà xuất bản"
                [options]="publishers()"
                optionLabel="label"
                optionValue="value"
                [filter]="true"
                [disabled]="store.filter().kind === 'STATIONERY'"
                [ngModel]="store.filter().publisher"
                (ngModelChange)="store.setFilter({ publisher: $event })"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-thuong-hieu">Thương hiệu</label>
              <p-select
                appendTo="body"
                inputId="product-thuong-hieu"
                ariaLabel="Thương hiệu"
                [options]="brands()"
                optionLabel="label"
                optionValue="value"
                [filter]="true"
                [disabled]="store.filter().kind === 'BOOK'"
                [ngModel]="store.filter().brand"
                (ngModelChange)="store.setFilter({ brand: $event })"
              />
            </div>
            <p-button
              label="Bỏ lọc"
              icon="pi pi-times"
              severity="secondary"
              [text]="true"
              data-testid="product-clear-filters"
              (onClick)="store.clearFilters()"
            />
          </div>
          <p class="ob-note" data-testid="product-sales-totals">{{ store.totals() }}</p>
        </section>

        <p-selectbutton
          [options]="views"
          optionLabel="label"
          optionValue="value"
          [allowEmpty]="false"
          ariaLabelledBy="product-view-label"
          [ngModel]="store.view()"
          (ngModelChange)="setView($event)"
        />
        <span id="product-view-label" class="sr-only">Xem bán hàng</span>

        @if (store.view() === 'products') {
          <ob-report-table
            [columns]="productColumns"
            [rows]="store.productRows()"
            [profit]="store.profit()"
            [sort]="store.productSort()"
            maxHeight="70vh"
            label="Theo sản phẩm"
            testId="product-table"
            placeholder="Không có sản phẩm nào bán trong kỳ"
            (sortChange)="store.setProductSort($event)"
          />
        } @else {
          <div class="flex flex-wrap items-end gap-3">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-nhom-theo">Nhóm theo</label>
              <p-select
                appendTo="body"
                inputId="product-nhom-theo"
                ariaLabel="Nhóm theo"
                [options]="groupings"
                optionLabel="label"
                optionValue="value"
                [ngModel]="store.grouping()"
                (ngModelChange)="setGrouping($event)"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-sap-xep-theo">Sắp xếp theo</label>
              <p-select
                appendTo="body"
                inputId="product-sap-xep-theo"
                ariaLabel="Sắp xếp theo"
                [options]="store.measureChoices()"
                optionLabel="label"
                optionValue="value"
                [ngModel]="store.measureNow()"
                (ngModelChange)="setMeasure($event)"
              />
            </div>
          </div>
          <section class="ob-card ob-report-card" aria-labelledby="product-group-title">
            <h2 id="product-group-title" class="ob-report-card-title">{{ store.groupTitle() }}</h2>
            <ob-report-chart
              type="bars"
              [series]="store.groupChart()"
              [title]="store.groupTitle()"
              [money]="store.measureNow() !== 'NET_QUANTITY'"
              [emptyText]="store.groupEmpty()"
              testId="product-group-chart"
            />
            <p class="ob-note mt-2" data-testid="product-group-note">{{ store.groupNote() }}</p>
          </section>
          <ob-report-table
            [columns]="groupColumns"
            [rows]="store.groupRows()"
            [total]="store.groupTotal()"
            [profit]="store.profit()"
            [sort]="store.groupSort()"
            label="Theo nhóm"
            testId="product-group-table"
            placeholder="Không có sản phẩm nào bán trong kỳ"
            (sortChange)="store.setGroupSort($event)"
          />
        }
      } @else {
        <section class="ob-card ob-report-card flex flex-col gap-3" aria-label="Hàng chậm bán">
          <div class="flex flex-wrap items-end gap-3">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="product-khong-ban-trong">Không bán trong</label>
              <p-select
                appendTo="body"
                inputId="product-khong-ban-trong"
                ariaLabel="Không bán trong"
                [options]="dayChoices"
                optionLabel="label"
                optionValue="value"
                [ngModel]="store.days()"
                (ngModelChange)="store.setDays($event)"
              />
            </div>
            <p
              class="text-sm"
              [class.ob-danger]="!!store.slowError()"
              [class.ob-muted]="!store.slowError()"
              role="status"
              data-testid="product-slow-status"
            >
              {{ store.slowStatus() }}
            </p>
          </div>
          <p class="ob-note">
            Sản phẩm còn tồn tại cửa hàng, không bán và không nhập thêm trong số ngày đã chọn (không
            phụ thuộc kỳ thống kê ở trên).
          </p>
        </section>
        <ob-report-table
          [columns]="slowColumns"
          [rows]="store.slowRows()"
          [profit]="!!store.slow()?.profitVisible"
          [sort]="store.slowSort()"
          maxHeight="70vh"
          label="Hàng chậm bán"
          testId="product-slow-table"
          [placeholder]="store.slowLoading() ? 'Đang tải...' : 'Không có sản phẩm chậm bán'"
          (sortChange)="store.setSlowSort($event)"
        />
        <p class="ob-note" data-testid="product-slow-totals">{{ store.slowTotals() }}</p>
      }
    </ob-report-frame>
  `,
})
export class ProductReportPage {
  protected readonly store = inject(ProductReportStore);
  protected readonly kit = this.store.kit;
  protected readonly productColumns = PRODUCT_COLUMNS;
  protected readonly groupColumns = GROUP_COLUMNS;
  protected readonly slowColumns = SLOW_COLUMNS;
  protected readonly kinds = all('Tất cả', PRODUCT_KINDS);
  protected readonly categories = all('Tất cả', BOOK_CATEGORIES);
  protected readonly stationeryTypes = all('Tất cả', STATIONERY_TYPES);
  protected readonly groupings = [...GROUPINGS];
  protected readonly views: { label: string; value: SalesView }[] = [
    { label: 'Theo sản phẩm', value: 'products' },
    { label: 'Theo nhóm', value: 'groups' },
  ];
  protected readonly dayChoices = SLOW_DAYS.map((d) => ({ label: d + ' ngày', value: d }));

  protected readonly publishers = computed(() =>
    all('Tất cả nhà xuất bản', this.store.publishers()),
  );
  protected readonly brands = computed(() => all('Tất cả thương hiệu', this.store.brands()));

  constructor() {
    void this.kit.loadStores();
    void this.store.reload();
  }

  protected setTab(value: string | number | undefined): void {
    this.store.setTab(value as ProductTab);
  }

  protected setView(view: SalesView): void {
    this.store.setView(view);
  }

  protected setKind(kind: ProductKind | null): void {
    this.store.setKind(kind);
  }

  protected setCategory(category: BookCategory | null): void {
    this.store.setFilter({ category });
  }

  protected setStationeryType(stationeryType: StationeryType | null): void {
    this.store.setFilter({ stationeryType });
  }

  protected setGrouping(grouping: Grouping): void {
    this.store.setGrouping(grouping);
  }

  protected setMeasure(measure: Measure): void {
    this.store.setMeasure(measure);
  }
}
