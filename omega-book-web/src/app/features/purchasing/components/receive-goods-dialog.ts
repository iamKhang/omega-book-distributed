import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { firstValueFrom } from 'rxjs';

import { GoodsReceiptControllerService } from '../../../core/api/endpoints/goods-receipt-controller/goods-receipt-controller.service';
import type { GoodsReceiptDto, PurchaseOrderDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { integer } from '../../../shared/utils/inputs';
import {
  ReceiptLine,
  acceptedQuantity,
  acceptedValue,
  fill,
  leftAfter,
  receiptLines,
  receiptRequest,
  rejectedQuantity,
  validateReceipt,
} from '../data/receipt-lines';

/**
 * Nhận hàng theo đơn đặt hàng (ReceiveGoodsDialog của máy quầy): mỗi dòng còn hàng chưa giao có số
 * nhận đạt (mặc định = số còn lại), hỏng/thiếu kèm ghi chú; "Lập phiếu nhập kho" cộng kho, tính lại
 * giá vốn và ghi nợ nhà cung cấp.
 */
@Component({
  selector: 'ob-receive-goods-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, InputTextModule],
  template: `
    <p-dialog
      [header]="'Nhận hàng theo đơn ' + (order()?.purchaseOrderId ?? '')"
      [visible]="!!order()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(72rem, 98vw)' }"
    >
      @if (order(); as o) {
        <div class="flex flex-col gap-3" data-testid="receive-dialog">
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Nhà cung cấp {{ o.supplierName }} · {{ o.storeName }}. Số nhận đạt mặc định bằng số còn
            lại; sửa ô có nền màu nếu giao thiếu, hàng hỏng ghi ở cột Hỏng/thiếu kèm ghi chú.
          </p>
          <div class="grid gap-3 md:grid-cols-2">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="receipt-document">Số hoá đơn/phiếu giao của NCC</label>
              <input
                pInputText
                id="receipt-document"
                autocomplete="off"
                placeholder="Số hoá đơn hoặc phiếu giao hàng"
                [value]="document()"
                (input)="document.set($any($event.target).value)"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="receipt-note">Ghi chú</label>
              <input
                pInputText
                id="receipt-note"
                autocomplete="off"
                placeholder="Ghi chú chung của lần nhận"
                [value]="note()"
                (input)="note.set($any($event.target).value)"
              />
            </div>
          </div>
          <div class="flex flex-wrap gap-2">
            <p-button
              label="Nhận đủ tất cả"
              icon="pi pi-check-square"
              severity="secondary"
              [outlined]="true"
              (onClick)="fillAll(true)"
            />
            <p-button
              label="Xoá số nhận"
              icon="pi pi-eraser"
              severity="secondary"
              [outlined]="true"
              (onClick)="fillAll(false)"
            />
          </div>
          <div class="ob-line-table-wrap">
            <table class="ob-line-table" data-testid="receive-lines">
              <thead>
                <tr>
                  <th scope="col">Mã sản phẩm</th>
                  <th scope="col">Tên sản phẩm</th>
                  <th scope="col" class="ob-num">Đặt</th>
                  <th scope="col" class="ob-num">Đã nhận</th>
                  <th scope="col" class="ob-num">Còn lại</th>
                  <th scope="col" class="ob-num">Giá nhập</th>
                  <th scope="col" class="ob-num">Nhận đạt</th>
                  <th scope="col" class="ob-num">Hỏng/thiếu</th>
                  <th scope="col" class="ob-num">Còn sau lần này</th>
                  <th scope="col">Ghi chú</th>
                </tr>
              </thead>
              <tbody>
                @for (line of lines(); track line.order.productId; let i = $index) {
                  <tr
                    [class.ob-line-error]="errorIndex() === i"
                    [attr.data-testid]="'receive-' + line.order.productId"
                  >
                    <td class="whitespace-nowrap">{{ line.order.productId }}</td>
                    <td>{{ line.order.productName }}</td>
                    <td class="ob-num">{{ number(line.order.quantity) }}</td>
                    <td class="ob-num">{{ number(line.order.receivedQuantity) }}</td>
                    <td class="ob-num">{{ number(line.order.remainingQuantity) }}</td>
                    <td class="ob-num">{{ money(line.order.unitCost) }}</td>
                    <td class="ob-num">
                      <input
                        pInputText
                        class="ob-cell-input ob-cell-edit w-20"
                        inputmode="numeric"
                        autocomplete="off"
                        [attr.aria-label]="'Nhận đạt ' + line.order.productId"
                        [value]="line.accepted ?? ''"
                        (input)="setAccepted(i, $event)"
                      />
                    </td>
                    <td class="ob-num">
                      <input
                        pInputText
                        class="ob-cell-input ob-cell-edit w-20"
                        inputmode="numeric"
                        autocomplete="off"
                        [attr.aria-label]="'Hỏng/thiếu ' + line.order.productId"
                        [value]="line.rejected ?? ''"
                        (input)="setRejected(i, $event)"
                      />
                    </td>
                    <td class="ob-num">{{ left(line) === 0 ? 'Đủ' : number(left(line)) }}</td>
                    <td>
                      <input
                        pInputText
                        class="ob-cell-input w-40"
                        autocomplete="off"
                        [attr.aria-label]="'Ghi chú ' + line.order.productId"
                        [value]="line.note"
                        (input)="setNote(i, $event)"
                      />
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <div class="ob-stat-row">
            <div class="ob-stat">
              <span class="ob-stat-value ob-money" data-testid="receive-value">{{
                money(value())
              }}</span>
              <span class="ob-stat-label">Trị giá nhập, ghi nợ nhà cung cấp</span>
            </div>
            <div class="ob-stat">
              <span class="ob-stat-value">{{ number(accepted()) }} cái</span>
              <span class="ob-stat-label">Nhận đạt (vào kho bán được)</span>
            </div>
            <div class="ob-stat">
              <span class="ob-stat-value" [class.ob-danger]="rejected() > 0"
                >{{ number(rejected()) }} cái</span
              >
              <span class="ob-stat-label">Hỏng/thiếu (không nhập kho)</span>
            </div>
          </div>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="receive-error">{{ message }}</p>
          }
        </div>
      }
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="cancelled.emit()"
        />
        <p-button
          label="Lập phiếu nhập kho"
          icon="pi pi-download"
          data-testid="receive-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class ReceiveGoodsDialog {
  readonly order = input<PurchaseOrderDto | null>(null);
  readonly received = output<GoodsReceiptDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(GoodsReceiptControllerService);

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly left = leftAfter;
  protected readonly lines = signal<ReceiptLine[]>([]);
  protected readonly document = signal('');
  protected readonly note = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly errorIndex = signal(-1);
  protected readonly saving = signal(false);
  protected readonly value = computed(() => acceptedValue(this.lines()));
  protected readonly accepted = computed(() => acceptedQuantity(this.lines()));
  protected readonly rejected = computed(() => rejectedQuantity(this.lines()));

  constructor() {
    effect(() => {
      const order = this.order();
      untracked(() => {
        this.lines.set(order ? receiptLines(order) : []);
        this.document.set('');
        this.note.set('');
        this.error.set(null);
        this.errorIndex.set(-1);
        this.saving.set(false);
      });
    });
  }

  protected fillAll(all: boolean): void {
    this.lines.update((lines) => fill(lines, all));
  }

  private number$(event: Event): number | null {
    const text = (event.target as HTMLInputElement).value;
    if (text.trim() === '') {
      return null;
    }
    // ô sai định dạng tính như số âm để báo lỗi khi lập phiếu
    return integer(text) ?? -1;
  }

  protected setAccepted(index: number, event: Event): void {
    const accepted = this.number$(event);
    this.patch(index, { accepted });
  }

  protected setRejected(index: number, event: Event): void {
    const rejected = this.number$(event);
    this.patch(index, { rejected });
  }

  protected setNote(index: number, event: Event): void {
    this.patch(index, { note: (event.target as HTMLInputElement).value });
  }

  private patch(index: number, change: Partial<ReceiptLine>): void {
    this.lines.update((lines) => lines.map((l, i) => (i === index ? { ...l, ...change } : l)));
  }

  protected async submit(): Promise<void> {
    const order = this.order();
    if (!order?.purchaseOrderId || this.saving()) {
      return;
    }
    const problem = validateReceipt(this.lines());
    if (problem) {
      this.error.set(problem.message);
      this.errorIndex.set(problem.index);
      return;
    }
    this.error.set(null);
    this.errorIndex.set(-1);
    this.saving.set(true);
    try {
      const receipt = await firstValueFrom(
        this.api.goodsReceiptReceive(
          receiptRequest(order.purchaseOrderId, this.lines(), this.document(), this.note()),
          { context: silentErrors() },
        ),
      );
      this.received.emit(receipt);
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
