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
import { ErrorState, LoadingState } from '../../../shared/ui/states';
import { StockLines } from '../../../shared/ui/stock-lines';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { orDash } from '../../../shared/utils/stock-text';
import { WriteOffDialog } from '../components/write-off-dialog';
import { WriteOffsStore } from '../data/write-offs.store';
import { TagModule } from 'primeng/tag';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { initials } from '../../../shared/utils/text';

/** Xuất huỷ (WriteOffsView của máy quầy). */
@Component({
  selector: 'ob-write-offs-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    TagModule,
    DetailHeader,
    ErrorState,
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
  styleUrl: '../documents.css',
  template: `
    <ob-page-header
      title="Xuất huỷ"
      subtitle="Huỷ hàng hỏng, mất; trừ kho ngay theo giá vốn"
      icon="pi-trash"
    >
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
            <th>Cửa hàng</th>
            <th>Người lập</th>
            <th>Lí do</th>
            <th class="ob-num">Giá trị</th>
          </tr>
        </ng-template>
        <ng-template #body let-w>
          <tr
            obListRow
            (rowOpen)="store.open(w)"
            [class.p-highlight]="detail.selectedId() === w.writeOffId"
            [attr.data-testid]="'write-off-row-' + w.writeOffId"
          >
            <td>
              <span class="ob-cell-code">{{ w.writeOffId }}</span>
              <span class="ob-cell-sub">{{ date(w.createdAt, 'datetime') }}</span>
            </td>
            <td>{{ w.storeName }}</td>
            <td>
              <span class="ob-cell-person">
                <span class="ob-avatar ob-avatar-xs" aria-hidden="true">{{
                  initials(w.employeeName)
                }}</span>
                {{ w.employeeName }}
              </span>
            </td>
            <td class="max-w-80">{{ w.reason }}</td>
            <td class="ob-num ob-cell-strong ob-tone-danger">{{ money(w.total) }}</td>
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
        <div class="ob-doc" data-testid="write-off-detail">
          <div class="ob-doc-hero">
            <ob-detail-header
              icon="pi-trash"
              [title]="w.writeOffId ?? ''"
              [subtitle]="w.storeName + ' · ' + date(w.createdAt, 'datetime')"
            >
              <ng-container badges>
                <p-tag value="Đã trừ kho" severity="danger" />
              </ng-container>
            </ob-detail-header>
            <ul class="ob-doc-meta" aria-label="Tóm tắt phiếu xuất huỷ">
              <li><i class="pi pi-user" aria-hidden="true"></i>{{ orDash(w.employeeName) }}</li>
              <li><i class="pi pi-comment" aria-hidden="true"></i>{{ orDash(w.reason) }}</li>
            </ul>
            <ob-money-box
              label="Giá trị (giá vốn)"
              [value]="money(w.total)"
              tone="danger"
              testId="write-off-total"
            />
          </div>
          <section class="ob-doc-panel">
            <div class="ob-doc-panel-head">
              <h4 class="ob-section-title">Dòng hàng</h4>
              <span class="ob-doc-count">{{ (w.lines ?? []).length }}</span>
            </div>
            <div class="ob-doc-scroll px-2">
              <ob-stock-lines [lines]="w.lines ?? []" testId="write-off-lines" />
            </div>
          </section>
          <section class="ob-doc-panel">
            <div class="ob-doc-panel-head"><h4 class="ob-section-title">Thông tin</h4></div>
            <div class="ob-doc-panel-body">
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
            </div>
          </section>
        </div>
      } @else if (detail.loadError(); as error) {
        <ob-error-state
          [compact]="true"
          title="Không tải được phiếu xuất huỷ"
          [message]="error"
          (retry)="retry()"
        />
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
  protected readonly initials = initials;

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected retry(): void {
    const id = this.detail.selectedId();
    if (id) {
      void this.detail.show(id);
    }
  }
}
