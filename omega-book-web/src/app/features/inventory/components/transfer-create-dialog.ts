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
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { TransferControllerService } from '../../../core/api/endpoints/transfer-controller/transfer-controller.service';
import type { StoreDto, TransferDto, TransferRequest } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { LineEditor } from '../../../shared/ui/line-editor';
import { LineDraft, stockLines } from '../../../shared/utils/line-draft';

/**
 * Lập phiếu chuyển kho (TransfersView.create của máy quầy): từ cửa hàng mình đến một cửa hàng khác
 * đang hoạt động; hàng bán được xuất khỏi kho ngay khi lập phiếu.
 */
@Component({
  selector: 'ob-transfer-create-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, SelectModule, LineEditor],
  template: `
    <p-dialog
      header="Lập phiếu chuyển kho"
      [visible]="!!targets()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(52rem, 98vw)' }"
    >
      @if (targets()) {
        <div class="flex flex-col gap-3" data-testid="transfer-dialog">
          <div class="grid gap-3 md:grid-cols-3">
            <div class="flex flex-col gap-1">
              <span class="ob-label">Từ cửa hàng</span>
              <span class="py-2" data-testid="transfer-from">{{ fromName() }}</span>
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="transfer-to">Đến cửa hàng</label>
              <p-select
                inputId="transfer-to"
                ariaLabel="Đến cửa hàng"
                [options]="options()"
                optionLabel="label"
                optionValue="value"
                placeholder="Chọn cửa hàng nhận"
                [ngModel]="toStoreId()"
                (ngModelChange)="toStoreId.set($event); error.set(null)"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="transfer-note">Ghi chú</label>
              <input
                pInputText
                id="transfer-note"
                autocomplete="off"
                placeholder="Ghi chú cho cửa hàng nhận"
                [ngModel]="note()"
                (ngModelChange)="note.set($event)"
              />
            </div>
          </div>
          <ob-line-editor [draft]="draft" inputId="transfer-product" />
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Hàng bán được được xuất khỏi kho ngay khi lập phiếu; cửa hàng nhận xác nhận số thực nhận
            để nhập kho.
          </p>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="transfer-error">{{ message }}</p>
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
          label="Xuất chuyển"
          icon="pi pi-send"
          data-testid="transfer-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class TransferCreateDialog {
  readonly targets = input<readonly StoreDto[] | null>(null);
  readonly fromName = input('');
  readonly created = output<TransferDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(TransferControllerService);
  protected readonly draft = new LineDraft();
  protected readonly toStoreId = signal<string | null>(null);
  protected readonly note = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly options = computed(() =>
    (this.targets() ?? []).map((s) => ({
      label: s.name ?? s.storeId ?? '',
      value: s.storeId ?? null,
    })),
  );

  constructor() {
    effect(() => {
      this.targets();
      untracked(() => {
        this.draft.clear();
        this.toStoreId.set(null);
        this.note.set('');
        this.error.set(null);
        this.saving.set(false);
      });
    });
  }

  protected async submit(): Promise<void> {
    if (this.saving()) {
      return;
    }
    const toStoreId = this.toStoreId();
    const problem = !toStoreId ? 'Chưa chọn cửa hàng nhận' : this.draft.validate();
    if (problem || !toStoreId) {
      this.error.set(problem);
      return;
    }
    this.error.set(null);
    const request: TransferRequest = { toStoreId, lines: stockLines(this.draft.rows(), false) };
    const note = this.note().trim();
    if (note) request.note = note;
    this.saving.set(true);
    try {
      this.created.emit(
        await firstValueFrom(this.api.transferCreate(request, { context: silentErrors() })),
      );
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
