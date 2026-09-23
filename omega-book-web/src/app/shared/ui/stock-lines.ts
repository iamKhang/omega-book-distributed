import { ChangeDetectionStrategy, Component, input } from '@angular/core';

import type { StockLineDto } from '../../core/api/model';
import { formatMoney, formatNumber } from '../pipes/format';
import { bucketLabel } from '../utils/stock-text';

/** Bảng dòng hàng của phiếu trả hàng nhà cung cấp, xuất huỷ (StockParts.lineTable của máy quầy). */
@Component({
  selector: 'ob-stock-lines',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <table class="ob-mini-table" [attr.data-testid]="testId()">
      <thead>
        <tr>
          <th scope="col">Mã sản phẩm</th>
          <th scope="col">Tên sản phẩm</th>
          <th scope="col">Lấy từ</th>
          <th scope="col" class="ob-num">Số lượng</th>
          <th scope="col" class="ob-num">Đơn giá</th>
          <th scope="col" class="ob-num">Thành tiền</th>
        </tr>
      </thead>
      <tbody>
        @for (line of lines(); track $index) {
          <tr>
            <td class="whitespace-nowrap">{{ line.productId }}</td>
            <td>{{ line.productName }}</td>
            <td>{{ bucket(line.bucket) }}</td>
            <td class="ob-num">{{ number(line.quantity) }}</td>
            <td class="ob-num">{{ money(line.unitCost) }}</td>
            <td class="ob-num">{{ money(line.lineTotal) }}</td>
          </tr>
        }
      </tbody>
    </table>
  `,
})
export class StockLines {
  readonly lines = input.required<readonly StockLineDto[]>();
  readonly testId = input('stock-lines');
  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly bucket = bucketLabel;
}
