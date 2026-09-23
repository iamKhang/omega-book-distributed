import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';

import { CanDirective } from '../../../core/access/can.directive';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { MoneyBox } from '../../../shared/ui/money-box';
import { PageHeader } from '../../../shared/ui/page-header';
import { LoadingState } from '../../../shared/ui/states';
import { StockLines } from '../../../shared/ui/stock-lines';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { orDash } from '../../../shared/utils/stock-text';
import { WriteOffDialog } from '../components/write-off-dialog';
import { WriteOffsStore } from '../data/write-offs.store';

/** Xuất huỷ (WriteOffsView của máy quầy). */
@Component({
  selector: 'ob-write-offs-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    TableModule,
    CanDirective,
    DocFilters,
    ListRow,
    ListView,
    LoadingState,
    MoneyBox,
    PageHeader,
    StockLines,
    WriteOffDialog,
  ],
  providers: [WriteOffsStore, ConfirmationService],
  template: `
    <ob-page-header title="Xuất huỷ" subtitle="Huỷ hàng hỏng, mất; trừ kho ngay theo giá vốn">
      <p-button
        *obCan="'WRITE_OFF_CREATE'"
        label="Lập phiếu xuất huỷ"
        icon="pi pi-plus"
        data-testid="write-off-create"
        (onClick)="store.startCreate()"
      />
    </ob-page-header>

    <ob-list-view
      [list]="list"
      searchHint="Mã phiếu xuất huỷ"
      emptyTitle="Chưa có phiếu xuất huỷ"
      emptyDetail="Lập phiếu khi hàng hỏng không trả được nhà cung cấp hoặc bị mất."
      emptyIcon="pi-trash"
    >
      <ng-container filters>
        <ob-doc-filters
          view="WRITE_OFF_VIEW"
          [value]="list.filters()"
          (changed)="setFilters($event)"
        />
      </ng-container>
      <p-table [value]="list.items()" dataKey="writeOffId" styleClass="text-sm" [rowHover]="true">
        <ng-template #header>
          <tr>
            <th>Mã phiếu</th>
            <th>Ngày lập</th>
            <th>Cửa hàng</th>
            <th>Người lập</th>
            <th>Lí do</th>
            <th class="text-right">Giá trị</th>
          </tr>
        </ng-template>
        <ng-template #body let-w>
          <tr
            obListRow
            (rowOpen)="store.open(w)"
            [class.p-highlight]="detail.selectedId() === w.writeOffId"
            [attr.data-testid]="'write-off-row-' + w.writeOffId"
          >
            <td class="whitespace-nowrap">{{ w.writeOffId }}</td>
            <td class="whitespace-nowrap">{{ date(w.createdAt, 'datetime') }}</td>
            <td>{{ w.storeName }}</td>
            <td>{{ w.employeeName }}</td>
            <td>{{ w.reason }}</td>
            <td class="text-right whitespace-nowrap">{{ money(w.total) }}</td>
          </tr>
        </ng-template>
      </p-table>
    </ob-list-view>

    <p-drawer
      position="right"
      [visible]="detail.open()"
      (visibleChange)="$event ? null : detail.close()"
      [header]="'Phiếu xuất huỷ ' + (detail.selectedId() ?? '')"
      styleClass="w-full md:w-[38rem]"
    >
      @if (detail.selected(); as w) {
        <div class="flex flex-col gap-4" data-testid="write-off-detail">
          <div>
            <h3 class="text-lg font-semibold">{{ w.writeOffId }}</h3>
            <p class="ob-muted text-sm">{{ w.storeName }} · {{ date(w.createdAt, 'datetime') }}</p>
          </div>
          <ob-money-box
            label="Giá trị (giá vốn)"
            [value]="money(w.total)"
            tone="danger"
            testId="write-off-total"
          />
          <section>
            <h4 class="ob-section-title">Thông tin</h4>
            <dl class="ob-detail-grid">
              <div>
                <dt>Cửa hàng</dt>
                <dd>{{ w.storeName }}</dd>
              </div>
              <div>
                <dt>Người lập</dt>
                <dd>{{ orDash(w.employeeName) }}</dd>
              </div>
              <div class="ob-wide">
                <dt>Lí do</dt>
                <dd>{{ orDash(w.reason) }}</dd>
              </div>
            </dl>
          </section>
          <section>
            <h4 class="ob-section-title">Dòng hàng ({{ (w.lines ?? []).length }})</h4>
            <ob-stock-lines [lines]="w.lines ?? []" testId="write-off-lines" />
          </section>
        </div>
      } @else if (detail.loadError(); as error) {
        <p class="ob-danger text-sm" role="alert">Không tải được phiếu xuất huỷ: {{ error }}</p>
      } @else {
        <ob-loading-state text="Đang tải phiếu xuất huỷ..." />
      }
    </p-drawer>

    <ob-write-off-dialog
      [visible]="store.creating()"
      (created)="store.created($event)"
      (cancelled)="store.closeCreate()"
    />
    <p-confirmdialog />
  `,
})
export class WriteOffsPage {
  protected readonly store = inject(WriteOffsStore);
  protected readonly list = this.store.list;
  protected readonly detail = this.store.detail;
  protected readonly money = formatMoney;
  protected readonly date = formatDate;
  protected readonly orDash = orDash;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }
}
