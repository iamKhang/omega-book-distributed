import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TagModule } from 'primeng/tag';

import type { BillDto } from '../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../pipes/format';
import {
  billDiscountCaption,
  billTotals,
  lineNote,
  methodTone,
  points,
  promotionText,
  voucherText,
} from '../utils/bill-text';
import { methodName } from '../utils/payment-methods';
import { customerText } from '../utils/return-labels';
import { DetailHeader } from './detail-header';
import { Breakdown, MoneyBox } from './money-box';

/**
 * Thân ngăn kéo chi tiết một hoá đơn đã thanh toán (Quản lí đơn bán, Lịch sử mua hàng của khách):
 * đầu chứng từ, số tiền khách trả, bảng sản phẩm và tổng tiền, thông tin thanh toán. Nút (in lại, tạo
 * đổi trả) đặt ở chân ngăn kéo của trang. `data-testid`: `bill-detail`, `bill-total`, `bill-lines`.
 */
@Component({
  selector: 'ob-bill-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TagModule, DetailHeader, MoneyBox, Breakdown],
  template: `
    @let doc = bill();
    <div class="ob-doc" data-testid="bill-detail">
      <div class="ob-doc-hero">
        <ob-detail-header
          icon="pi-receipt"
          [title]="doc.orderId ?? ''"
          [subtitle]="'Thanh toán ' + date(doc.orderAt, 'datetime')"
        >
          <ng-container badges>
            @if (doc.paymentMethod) {
              <p-tag
                [value]="methodName(doc.paymentMethod)"
                [severity]="methodTone(doc.paymentMethod)"
              />
            }
            @if (doc.voucherCode) {
              <p-tag [value]="'Voucher ' + doc.voucherCode" />
            }
            @if (returnCount() > 0) {
              <p-tag [value]="returnCount() + ' đơn đổi trả'" severity="warn" />
            }
          </ng-container>
        </ob-detail-header>
        <ul class="ob-doc-meta" aria-label="Tóm tắt hoá đơn">
          @if (doc.storeName) {
            <li><i class="pi pi-building" aria-hidden="true"></i>{{ doc.storeName }}</li>
          }
          @if (customerText(doc.customer); as customer) {
            <li>
              <i class="pi pi-user" aria-hidden="true"></i><strong>{{ customer }}</strong>
            </li>
          }
          <li><i class="pi pi-id-card" aria-hidden="true"></i>{{ doc.employeeName }}</li>
        </ul>
        <ob-money-box
          testId="bill-total"
          label="Khách đã trả"
          [value]="money(doc.totalDue)"
          [caption]="discountCaption(doc)"
        />
      </div>
      <section class="ob-doc-panel">
        <div class="ob-doc-panel-head">
          <h4 class="ob-section-title">Sản phẩm</h4>
          <span class="ob-count">{{ doc.lines?.length ?? 0 }}</span>
        </div>
        <div class="ob-doc-scroll">
          <table class="ob-mini-table" data-testid="bill-lines">
            <thead>
              <tr>
                <th scope="col">Sản phẩm</th>
                <th scope="col" class="ob-num">SL</th>
                <th scope="col" class="ob-num">Đơn giá</th>
                <th scope="col" class="ob-num">Giảm giá</th>
                <th scope="col" class="ob-num">Thành tiền</th>
              </tr>
            </thead>
            <tbody>
              @for (line of doc.lines ?? []; track $index) {
                <tr>
                  <td>
                    {{ line.productName }}
                    <span class="ob-mini-sub">
                      {{ line.productId }}{{ lineNote(line) ? ' · ' + lineNote(line) : '' }}
                    </span>
                  </td>
                  <td class="ob-num">{{ number(line.quantity) }}</td>
                  <td class="ob-num">{{ money(line.unitPrice) }}</td>
                  <td class="ob-num">
                    {{ line.discountAmount > 0 ? '−' + money(line.discountAmount) : '' }}
                  </td>
                  <td class="ob-num">{{ money(line.lineTotal) }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="ob-doc-panel-foot">
          <h4 class="ob-sr-only">Tổng tiền</h4>
          <ob-breakdown [rows]="totals(doc)" />
        </div>
      </section>
      @if (hasNonReturnable(doc)) {
        <p class="ob-callout text-sm">
          <i class="pi pi-info-circle" aria-hidden="true"></i>
          Hàng khuyến mãi "không đổi trả" chỉ được đổi hàng lỗi lấy đúng sản phẩm đó, cùng số lượng.
        </p>
      }
      <section class="ob-doc-panel">
        <div class="ob-doc-panel-head"><h4 class="ob-section-title">Thông tin</h4></div>
        <div class="ob-doc-panel-body">
          <dl class="ob-detail-grid">
            <div>
              <dt>Khách hàng</dt>
              <dd>{{ customerText(doc.customer) || '—' }}</dd>
            </div>
            <div>
              <dt>Nhân viên</dt>
              <dd>{{ doc.employeeName }}</dd>
            </div>
            <div>
              <dt>Cửa hàng</dt>
              <dd>{{ doc.storeName }}</dd>
            </div>
            <div>
              <dt>Thanh toán</dt>
              <dd>{{ methodName(doc.paymentMethod) }}</dd>
            </div>
            <div>
              <dt>Khuyến mãi</dt>
              <dd>{{ promotionText(doc) }}</dd>
            </div>
            <div>
              <dt>Voucher</dt>
              <dd>{{ voucherText(doc.voucherCode, doc.voucherDiscount) }}</dd>
            </div>
            <div>
              <dt>Điểm tích luỹ</dt>
              <dd>{{ points(doc.pointsEarned) }}</dd>
            </div>
            @if (doc.paymentMethod === 'CASH' && doc.moneyGiven > 0) {
              <div>
                <dt>Tiền khách đưa</dt>
                <dd>{{ money(doc.moneyGiven) }}</dd>
              </div>
              <div>
                <dt>Tiền thối</dt>
                <dd>{{ money(doc.change) }}</dd>
              </div>
            }
          </dl>
        </div>
      </section>
    </div>
  `,
})
export class BillDetail {
  readonly bill = input.required<BillDto>();
  /** Số đơn đổi trả đang chờ / đã xác nhận của hoá đơn (viên cam ở đầu). */
  readonly returnCount = input(0);

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly methodName = methodName;
  protected readonly methodTone = methodTone;
  protected readonly customerText = customerText;
  protected readonly promotionText = promotionText;
  protected readonly voucherText = voucherText;
  protected readonly points = points;
  protected readonly lineNote = lineNote;
  protected readonly totals = billTotals;
  protected readonly discountCaption = billDiscountCaption;

  protected hasNonReturnable(bill: BillDto): boolean {
    return (bill.lines ?? []).some((line) => !line.returnable);
  }
}
