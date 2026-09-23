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

import { TransferControllerService } from '../../../core/api/endpoints/transfer-controller/transfer-controller.service';
import type { TransferDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { integer } from '../../../shared/utils/inputs';
import {
  TransferReceiptLine,
  receiptLinesOf,
  receivedTotal,
  sentTotal,
  shortageOf,
  shortageTotal,
  transferReceiptRequest,
  validateTransferReceipt,
} from '../data/transfer-receipt';

/** Xác nhận nhận hàng chuyển kho (TransfersView.receive của máy quầy). */
@Component({
  selector: 'ob-transfer-receive-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, InputTextModule],
  template: `
    <p-dialog
      [header]="'Nhận hàng chuyển kho ' + (transfer()?.transferId ?? '')"
      [visible]="!!transfer()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(52rem, 98vw)' }"
    >
      @if (transfer(); as t) {
        <div class="flex flex-col gap-3" data-testid="transfer-receive-dialog">
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Từ {{ t.fromStoreName }}. Số thực nhận mặc định bằng số chuyển; nhận thiếu thì sửa ô có
            nền màu và ghi chú lí do.
          </p>
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="transfer-receive-note">Ghi chú</label>
            <input
              pInputText
              id="transfer-receive-note"
              autocomplete="off"
              placeholder="Ghi chú chung khi nhận"
              [value]="note()"
              (input)="note.set($any($event.target).value)"
            />
          </div>
          <div class="ob-line-table-wrap">
            <table class="ob-line-table" data-testid="transfer-receive-lines">
              <thead>
                <tr>
                  <th scope="col">Mã sản phẩm</th>
                  <th scope="col">Tên sản phẩm</th>
                  <th scope="col" class="ob-num">Chuyển</th>
                  <th scope="col" class="ob-num">Thực nhận</th>
                  <th scope="col" class="ob-num">Thiếu</th>
                  <th scope="col">Ghi chú</th>
                </tr>
              </thead>
              <tbody>
                @for (l of lines(); track l.line.productId; let i = $index) {
                  <tr [class.ob-line-error]="errorIndex() === i">
                    <td class="whitespace-nowrap">{{ l.line.productId }}</td>
                    <td>{{ l.line.productName }}</td>
                    <td class="ob-num">{{ number(l.line.quantity) }}</td>
                    <td class="ob-num">
                      <input
                        pInputText
                        class="ob-cell-input ob-cell-edit w-20"
                        inputmode="numeric"
                        autocomplete="off"
                        [attr.aria-label]="'Thực nhận ' + l.line.productId"
                        [value]="l.received ?? ''"
                        (input)="setReceived(i, $event)"
                      />
                    </td>
                    <td class="ob-num" [class.ob-danger]="short(l) > 0">
                      {{ short(l) > 0 ? number(short(l)) : '' }}
                    </td>
                    <td>
                      <input
                        pInputText
                        class="ob-cell-input w-48"
                        autocomplete="off"
                        [attr.aria-label]="'Ghi chú ' + l.line.productId"
                        [value]="l.note"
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
              <span class="ob-stat-value">{{ number(receivedSum()) }}/{{ number(sent()) }}</span>
              <span class="ob-stat-label">Thực nhận/chuyển</span>
            </div>
            <div class="ob-stat">
              <span class="ob-stat-value" [class.ob-danger]="shortage() > 0">{{
                number(shortage())
              }}</span>
              <span class="ob-stat-label">Thiếu (không nhập kho)</span>
            </div>
          </div>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="transfer-receive-error">
              {{ message }}
            </p>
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
          label="Xác nhận nhận hàng"
          icon="pi pi-check"
          data-testid="transfer-receive-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class TransferReceiveDialog {
  readonly transfer = input<TransferDto | null>(null);
  readonly received = output<TransferDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(TransferControllerService);
  protected readonly number = formatNumber;
  protected readonly short = shortageOf;
  protected readonly lines = signal<TransferReceiptLine[]>([]);
  protected readonly note = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly errorIndex = signal(-1);
  protected readonly saving = signal(false);
  protected readonly receivedSum = computed(() => receivedTotal(this.lines()));
  protected readonly sent = computed(() => sentTotal(this.lines()));
  protected readonly shortage = computed(() => shortageTotal(this.lines()));

  constructor() {
    effect(() => {
      const transfer = this.transfer();
      untracked(() => {
        this.lines.set(transfer ? receiptLinesOf(transfer) : []);
        this.note.set('');
        this.error.set(null);
        this.errorIndex.set(-1);
        this.saving.set(false);
      });
    });
  }

  protected setReceived(index: number, event: Event): void {
    const text = (event.target as HTMLInputElement).value;
    const received = text.trim() === '' ? null : (integer(text) ?? -1);
    this.lines.update((lines) => lines.map((l, i) => (i === index ? { ...l, received } : l)));
  }

  protected setNote(index: number, event: Event): void {
    const note = (event.target as HTMLInputElement).value;
    this.lines.update((lines) => lines.map((l, i) => (i === index ? { ...l, note } : l)));
  }

  protected async submit(): Promise<void> {
    const transfer = this.transfer();
    if (!transfer?.transferId || this.saving()) {
      return;
    }
    const problem = validateTransferReceipt(this.lines());
    if (problem) {
      this.error.set(problem.message);
      this.errorIndex.set(problem.index);
      return;
    }
    this.error.set(null);
    this.errorIndex.set(-1);
    this.saving.set(true);
    try {
      const done = await firstValueFrom(
        this.api.transferReceive(
          transfer.transferId,
          transferReceiptRequest(this.lines(), this.note()),
          { context: silentErrors() },
        ),
      );
      this.received.emit(done);
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
