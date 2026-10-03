import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { TagModule } from 'primeng/tag';

import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { LoadingState } from '../../../shared/ui/states';
import { methodName } from '../../../shared/utils/payment-methods';
import {
  customerText,
  decidedText,
  statusLabel,
  statusTone,
  typeLabel,
  typeTone,
} from '../../../shared/utils/return-labels';
import type { ReportDocumentDto } from '../../../core/api/model';
import { DOCUMENT_COLUMNS, ReportDocumentsStore } from '../data/report-documents.store';
import { ReportTable } from './report-table';

/**
 * Cửa sổ chứng từ của một khoảng ngày (DocumentsDialog của máy quầy): danh sách hoá đơn và đơn đổi
 * trả đã duyệt bên trái, chi tiết chứng từ đang chọn bên phải, Xuất Excel danh sách đang hiện.
 * Esc hoặc "Đóng" để đóng.
 */
@Component({
  selector: 'ob-documents-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, TagModule, LoadingState, ReportTable],
  // p-dialog chỉ đóng bằng Esc khi nó nằm trên cùng; thông báo nổi (Đã xuất…) nằm trên nó
  host: { '(document:keydown.escape)': 'escape()' },
  template: `
    <p-dialog
      [visible]="store.open()"
      (visibleChange)="$event ? null : store.close()"
      [header]="store.title()"
      [modal]="true"
      [closeOnEscape]="true"
      [draggable]="false"
      styleClass="w-[96vw] max-w-[88rem]"
    >
      <div class="flex flex-col gap-3" data-testid="documents-dialog">
        <p
          class="text-sm"
          [class.ob-danger]="store.statusError()"
          [class.ob-muted]="!store.statusError()"
          role="status"
          data-testid="documents-status"
        >
          {{ store.status() }}
        </p>
        <div class="grid gap-4 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
          <div class="min-w-0">
            @if (store.loading()) {
              <ob-loading-state text="Đang tải chứng từ..." />
            } @else {
              <ob-report-table
                [columns]="columns"
                [rows]="store.rows()"
                [profit]="store.profit()"
                [sort]="store.sort()"
                [openable]="true"
                maxHeight="60vh"
                label="Chứng từ"
                testId="documents-table"
                placeholder="Không có chứng từ nào trong khoảng ngày này"
                (sortChange)="store.setSort($event)"
                (open)="select($event)"
              />
            }
          </div>
          <section class="ob-card min-w-0 p-3" aria-live="polite" data-testid="document-detail">
            @if (store.detailLoading()) {
              <ob-loading-state
                [text]="'Đang tải ' + kindOf() + ' ' + (store.selected()?.documentId ?? '') + '...'"
              />
            } @else if (store.detailError(); as error) {
              <div class="ob-state" role="alert">
                <strong>Không xem được chi tiết chứng từ</strong>
                <span class="ob-muted">{{ error }}</span>
              </div>
            } @else if (store.bill(); as bill) {
              <div class="flex flex-col gap-3">
                <div class="flex flex-wrap items-center gap-2">
                  <h3 class="text-lg font-semibold">Hoá đơn {{ bill.orderId }}</h3>
                  <p-tag [value]="method(bill.paymentMethod)" severity="info" />
                </div>
                <p class="ob-muted text-sm">{{ date(bill.orderAt, 'datetime') }}</p>
                <div class="ob-money">
                  <span class="ob-money-label">Tổng tiền</span>
                  <span class="ob-money-value">{{ money(bill.totalDue) }}</span>
                </div>
                <dl class="ob-detail-grid">
                  <div>
                    <dt>Cửa hàng</dt>
                    <dd>{{ bill.storeName }}</dd>
                  </div>
                  <div>
                    <dt>Nhân viên</dt>
                    <dd>{{ bill.employeeName }}</dd>
                  </div>
                  <div class="ob-wide">
                    <dt>Khách hàng</dt>
                    <dd>{{ customer(bill.customer) || 'Khách lẻ' }}</dd>
                  </div>
                  <div>
                    <dt>Tạm tính</dt>
                    <dd>{{ money(bill.subTotal) }}</dd>
                  </div>
                  <div>
                    <dt>Giảm giá hoá đơn</dt>
                    <dd>{{ money(bill.orderDiscount) }}</dd>
                  </div>
                  <div>
                    <dt>Voucher</dt>
                    <dd>{{ bill.voucherCode || 'Không' }}</dd>
                  </div>
                  <div>
                    <dt>Giảm voucher</dt>
                    <dd>{{ money(bill.voucherDiscount) }}</dd>
                  </div>
                </dl>
                <section>
                  <h4 class="ob-section-title">Sản phẩm</h4>
                  <table class="ob-mini-table" aria-label="Sản phẩm">
                    <thead>
                      <tr>
                        <th>Sản phẩm</th>
                        <th class="ob-num">SL</th>
                        <th class="ob-num">Đơn giá</th>
                        <th class="ob-num">VAT</th>
                        <th class="ob-num">Giảm giá</th>
                        <th class="ob-num">Thành tiền</th>
                        <th>Khuyến mãi</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (line of bill.lines ?? []; track $index) {
                        <tr>
                          <td>
                            {{ line.productName }}
                            <span class="ob-mini-sub">{{ line.productId }}</span>
                          </td>
                          <td class="ob-num">{{ count(line.quantity) }}</td>
                          <td class="ob-num">{{ money(line.unitPrice) }}</td>
                          <td class="ob-num">{{ count(line.vat) }}%</td>
                          <td class="ob-num">{{ money(line.discountAmount) }}</td>
                          <td class="ob-num">{{ money(line.lineTotal) }}</td>
                          <td>{{ line.promotionName }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </section>
              </div>
            } @else if (store.returnOrder(); as order) {
              <div class="flex flex-col gap-3">
                <div class="flex flex-wrap items-center gap-2">
                  <h3 class="text-lg font-semibold">Đơn đổi trả {{ order.returnOrderId }}</h3>
                  <p-tag [value]="typeLabel(order.type)" [severity]="typeTone(order.type)" />
                  <p-tag
                    [value]="statusLabel(order.status)"
                    [severity]="statusTone(order.status)"
                  />
                </div>
                <p class="ob-muted text-sm">
                  Hoá đơn gốc {{ order.orderId }} · {{ date(order.createdAt, 'datetime') }}
                </p>
                <dl class="ob-detail-grid">
                  <div>
                    <dt>Người lập</dt>
                    <dd>{{ order.employeeName }}</dd>
                  </div>
                  <div>
                    <dt>Duyệt</dt>
                    <dd>{{ decided(order) }}</dd>
                  </div>
                  <div class="ob-wide">
                    <dt>Khách hàng</dt>
                    <dd>{{ customer(order.customer) || 'Khách lẻ' }}</dd>
                  </div>
                  <div>
                    <dt>Giá trị hàng trả</dt>
                    <dd>{{ money(order.returnValue) }}</dd>
                  </div>
                  <div>
                    <dt>Giá trị hàng giao</dt>
                    <dd>{{ money(order.exchangeValue) }}</dd>
                  </div>
                  <div class="ob-wide">
                    <dt>Lý do</dt>
                    <dd>{{ order.reason }}</dd>
                  </div>
                </dl>
                <section>
                  <h4 class="ob-section-title">Hàng khách trả</h4>
                  <table class="ob-mini-table" aria-label="Hàng khách trả">
                    <thead>
                      <tr>
                        <th>Sản phẩm</th>
                        <th class="ob-num">SL trả</th>
                        <th class="ob-num">Giá trị</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (line of order.lines ?? []; track $index) {
                        <tr>
                          <td>
                            {{ line.productName }}
                            <span class="ob-mini-sub">{{ line.productId }}</span>
                          </td>
                          <td class="ob-num">{{ count(line.quantity) }}</td>
                          <td class="ob-num">{{ money(line.amount) }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </section>
                @if ((order.exchangeItems ?? []).length > 0) {
                  <section>
                    <h4 class="ob-section-title">Hàng giao khi đổi</h4>
                    <table class="ob-mini-table" aria-label="Hàng giao khi đổi">
                      <thead>
                        <tr>
                          <th>Sản phẩm</th>
                          <th class="ob-num">SL giao</th>
                          <th class="ob-num">Đơn giá</th>
                          <th class="ob-num">Thành tiền</th>
                        </tr>
                      </thead>
                      <tbody>
                        @for (line of order.exchangeItems ?? []; track $index) {
                          <tr>
                            <td>
                              {{ line.productName }}
                              <span class="ob-mini-sub">{{ line.productId }}</span>
                            </td>
                            <td class="ob-num">{{ count(line.quantity) }}</td>
                            <td class="ob-num">{{ money(line.unitPrice - line.unitDiscount) }}</td>
                            <td class="ob-num">{{ money(line.lineTotal) }}</td>
                          </tr>
                        }
                      </tbody>
                    </table>
                  </section>
                }
              </div>
            } @else {
              <div class="ob-state">
                <i class="pi pi-file text-3xl" aria-hidden="true"></i>
                <strong>Chưa chọn chứng từ</strong>
                <span class="ob-muted"
                  >Chọn một hoá đơn hoặc đơn đổi trả trong danh sách để xem chi tiết</span
                >
              </div>
            }
          </section>
        </div>
      </div>
      <ng-template #footer>
        <p-button
          label="Xuất Excel"
          icon="pi pi-file-excel"
          severity="secondary"
          [outlined]="true"
          [disabled]="!store.result() || store.loading()"
          [loading]="store.exporting()"
          data-testid="documents-export"
          (onClick)="store.export()"
        />
        <p-button label="Đóng" (onClick)="store.close()" data-testid="documents-close" />
      </ng-template>
    </p-dialog>
  `,
})
export class DocumentsDialog {
  protected readonly store = inject(ReportDocumentsStore);
  protected readonly columns = DOCUMENT_COLUMNS;
  protected readonly money = formatMoney;
  protected readonly count = formatNumber;
  protected readonly date = formatDate;
  protected readonly method = methodName;
  protected readonly customer = customerText;
  protected readonly decided = decidedText;
  protected readonly typeLabel = typeLabel;
  protected readonly typeTone = typeTone;
  protected readonly statusLabel = statusLabel;
  protected readonly statusTone = statusTone;

  protected escape(): void {
    if (this.store.open()) {
      this.store.close();
    }
  }

  protected kindOf(): string {
    return this.store.selected()?.returnOrder ? 'đơn đổi trả' : 'hoá đơn';
  }

  protected select(document: ReportDocumentDto): void {
    void this.store.select(document);
  }
}
