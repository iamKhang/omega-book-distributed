import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { StockLevelDto } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { PRODUCT_KINDS, labelOf } from '../../../shared/utils/catalog-labels';
import {
  blankZero,
  bucketLabel,
  movementLabel,
  movementTone,
  signed,
  signedClass,
} from '../../../shared/utils/stock-text';
import { MinQuantityDialog } from '../components/min-quantity-dialog';
import { levelState, levelTone } from '../data/stock-excel';
import { StockLevelFilters, StockLevelsStore } from '../data/stock-levels.store';

/** Tồn kho (StockLevelsView của máy quầy). */
@Component({
  selector: 'ob-stock-levels-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
    MinQuantityDialog,
  ],
  providers: [StockLevelsStore],
  template: `
    <ob-page-header
      title="Tồn kho"
      subtitle="Dòng đỏ: dưới tồn tối thiểu (tồn bán được cộng hàng đang về), cần nhập thêm"
    >
      <p-button
        label="Xuất Excel"
        icon="pi pi-file-excel"
        severity="secondary"
        [outlined]="true"
        data-testid="stock-export"
        [loading]="store.exporting()"
        (onClick)="store.exportExcel()"
      />
    </ob-page-header>

    <ob-list-view
      [list]="list"
      searchHint="Mã hoặc tên sản phẩm"
      emptyTitle="Chưa có tồn kho"
      emptyDetail="Tồn kho tăng khi nhận hàng, nhận chuyển kho hoặc kiểm kê."
      emptyIcon="pi-box"
    >
      <ng-container filters>
        @if (store.chooseStore) {
          <p-select
            inputId="filter-store"
            ariaLabel="Cửa hàng"
            [options]="store.storeOptions()"
            optionLabel="label"
            optionValue="value"
            [ngModel]="list.filters().storeId"
            (ngModelChange)="setFilters({ storeId: $event })"
          />
        }
        <p-select
          inputId="filter-kind"
          ariaLabel="Loại"
          [options]="kinds"
          optionLabel="label"
          optionValue="value"
          [ngModel]="list.filters().kind"
          (ngModelChange)="setFilters({ kind: $event })"
        />
        <p-select
          inputId="filter-low"
          ariaLabel="Tồn"
          [options]="lows"
          optionLabel="label"
          optionValue="value"
          [ngModel]="list.filters().lowOnly"
          (ngModelChange)="setFilters({ lowOnly: $event })"
        />
      </ng-container>
      <p-table [value]="list.items()" dataKey="productId" styleClass="text-sm" [rowHover]="true">
        <ng-template #header>
          <tr>
            <th>Mã sản phẩm</th>
            <th>Tên sản phẩm</th>
            <th>Loại</th>
            <th class="text-right">Giá bán</th>
            <th class="text-right">Giá vốn</th>
            <th class="text-right">Tồn bán được</th>
            <th class="text-right">Hàng lỗi</th>
            <th class="text-right">Tồn tối thiểu</th>
            <th class="text-right">Đang về</th>
            <th class="text-right">Giá trị tồn</th>
            <th>Tình trạng</th>
          </tr>
        </ng-template>
        <ng-template #body let-l>
          <tr
            obListRow
            (rowOpen)="store.open(l)"
            [class.p-highlight]="store.selected()?.productId === l.productId && store.detailOpen()"
            [class.ob-row-alert]="l.low"
            [attr.data-testid]="'stock-row-' + l.productId"
          >
            <td class="whitespace-nowrap">{{ l.productId }}</td>
            <td>{{ l.productName }}</td>
            <td>{{ kind(l.kind) }}</td>
            <td class="text-right whitespace-nowrap">{{ money(l.price) }}</td>
            <td class="text-right whitespace-nowrap">{{ money(l.costPrice) }}</td>
            <td class="text-right" data-testid="stock-on-hand">{{ number(l.onHand) }}</td>
            <td class="text-right">{{ blankZero(l.damaged) }}</td>
            <td class="text-right">{{ blankZero(l.minQuantity) }}</td>
            <td class="text-right" data-testid="stock-on-order">{{ blankZero(l.onOrder) }}</td>
            <td class="text-right whitespace-nowrap">{{ money(l.costPrice * l.onHand) }}</td>
            <td><p-tag [value]="state(l)" [severity]="tone(state(l))" /></td>
          </tr>
        </ng-template>
      </p-table>
    </ob-list-view>

    <p-drawer
      position="right"
      [visible]="store.detailOpen()"
      (visibleChange)="$event ? null : store.close()"
      [header]="'Tồn kho ' + (store.selected()?.productId ?? '')"
      styleClass="w-full md:w-[40rem]"
    >
      @if (store.selected(); as l) {
        <div class="flex flex-col gap-4" data-testid="stock-detail">
          <div>
            <div class="flex flex-wrap items-center gap-2">
              <h3 class="text-lg font-semibold">{{ l.productName }}</h3>
              <p-tag [value]="state(l)" [severity]="tone(state(l))" />
            </div>
            <p class="ob-muted text-sm">{{ l.productId }} · {{ kind(l.kind) }}</p>
          </div>
          <div class="ob-stat-row">
            <div class="ob-stat">
              <span class="ob-stat-value" data-testid="detail-on-hand">{{ number(l.onHand) }}</span>
              <span class="ob-stat-label">Tồn bán được</span>
            </div>
            <div class="ob-stat">
              <span class="ob-stat-value" [class.ob-danger]="l.damaged > 0">{{
                number(l.damaged)
              }}</span>
              <span class="ob-stat-label">Hàng lỗi</span>
            </div>
            <div class="ob-stat">
              <span class="ob-stat-value">{{ number(l.onOrder) }}</span>
              <span class="ob-stat-label">Đang về</span>
            </div>
            <div class="ob-stat">
              <span class="ob-stat-value" data-testid="detail-min">
                {{ l.minQuantity === 0 ? '—' : number(l.minQuantity) }}
              </span>
              <span class="ob-stat-label">Tồn tối thiểu</span>
            </div>
          </div>
          <div class="grid gap-2 md:grid-cols-3">
            <ob-money-box label="Giá trị tồn (giá vốn)" [value]="money(l.costPrice * l.onHand)" />
            <ob-money-box label="Giá bán" [value]="money(l.price)" tone="secondary" />
            <ob-money-box label="Giá vốn" [value]="money(l.costPrice)" tone="secondary" />
          </div>
          @if (l.low) {
            <p class="ob-callout ob-callout-warn text-sm">
              <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
              Tồn bán được cộng hàng đang về không quá tồn tối thiểu; sản phẩm có trong gợi ý khi
              lập đơn đặt hàng.
            </p>
          }
          <section>
            <h4 class="ob-section-title">Thẻ kho gần nhất</h4>
            @if (store.recent(); as recent) {
              <table class="ob-mini-table" data-testid="stock-recent">
                <thead>
                  <tr>
                    <th scope="col">Thời gian</th>
                    <th scope="col">Nghiệp vụ</th>
                    <th scope="col">Kho</th>
                    <th scope="col" class="ob-num">Nhập/xuất</th>
                    <th scope="col" class="ob-num">Tồn sau</th>
                    <th scope="col">Chứng từ</th>
                  </tr>
                </thead>
                <tbody>
                  @for (m of recent; track m.id) {
                    <tr>
                      <td class="whitespace-nowrap">{{ date(m.createdAt, 'datetime') }}</td>
                      <td>
                        <p-tag [value]="movement(m.type)" [severity]="movementTone(m.type)" />
                      </td>
                      <td>{{ bucket(m.bucket) }}</td>
                      <td class="ob-num" [class]="signedClass(m.quantity)">
                        {{ signed(m.quantity) }}
                      </td>
                      <td class="ob-num">{{ number(m.balanceAfter) }}</td>
                      <td class="whitespace-nowrap">{{ m.referenceId }}</td>
                    </tr>
                  } @empty {
                    <tr>
                      <td colspan="6" class="ob-muted">Chưa có dòng thẻ kho</td>
                    </tr>
                  }
                </tbody>
              </table>
            } @else if (store.recentError(); as error) {
              <p class="ob-danger text-sm" role="alert">{{ error }}</p>
            } @else {
              <ob-loading-state text="Đang tải thẻ kho..." />
            }
          </section>
        </div>
      }
      <ng-template #footer>
        @if (store.selected(); as l) {
          <div class="flex flex-wrap justify-end gap-2">
            <span
              *obCan="'STOCK_LEVEL_EDIT'"
              [pTooltip]="
                store.canEditMin(l) ? '' : 'Chỉ đặt được tồn tối thiểu ở cửa hàng của mình'
              "
            >
              <p-button
                label="Đặt tồn tối thiểu"
                icon="pi pi-pencil"
                severity="secondary"
                [outlined]="true"
                data-testid="stock-set-min"
                [disabled]="!store.canEditMin(l)"
                (onClick)="store.startMin(l)"
              />
            </span>
            <p-button
              label="Xem thẻ kho"
              icon="pi pi-list"
              data-testid="stock-open-card"
              (onClick)="openCard(l)"
            />
          </div>
        }
      </ng-template>
    </p-drawer>

    <ob-min-quantity-dialog
      [level]="store.editingMin()"
      [busy]="store.savingMin()"
      (saved)="store.saveMin($event)"
      (cancelled)="store.closeMin()"
    />
  `,
})
export class StockLevelsPage {
  protected readonly store = inject(StockLevelsStore);
  private readonly router = inject(Router);
  protected readonly list = this.store.list;
  protected readonly kinds = [{ label: 'Loại: Tất cả', value: null }, ...PRODUCT_KINDS];
  protected readonly lows = [
    { label: 'Tồn: Tất cả', value: false },
    { label: 'Chỉ hàng cần nhập thêm', value: true },
  ];
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly blankZero = blankZero;
  protected readonly signed = signed;
  protected readonly signedClass = signedClass;
  protected readonly movement = movementLabel;
  protected readonly movementTone = movementTone;
  protected readonly bucket = bucketLabel;
  protected readonly state = levelState;
  protected readonly tone = levelTone;

  constructor() {
    this.store.init();
  }

  protected kind(value: StockLevelDto['kind']): string {
    return labelOf(PRODUCT_KINDS, value);
  }

  protected setFilters(patch: Partial<StockLevelFilters>): void {
    void this.list.setFilters(patch);
  }

  /** Mở thẻ kho của sản phẩm ở cửa hàng đang xem (máy quầy mở cửa sổ riêng). */
  protected openCard(level: StockLevelDto): void {
    void this.router.navigate(['/inventory/stock-card'], {
      queryParams: { store: level.storeId, product: level.productId },
    });
  }
}
