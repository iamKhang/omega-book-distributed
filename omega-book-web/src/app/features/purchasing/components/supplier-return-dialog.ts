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
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { SupplierReturnControllerService } from '../../../core/api/endpoints/supplier-return-controller/supplier-return-controller.service';
import type { SupplierDto, SupplierReturnDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { LineEditor } from '../../../shared/ui/line-editor';
import { ask } from '../../../shared/utils/ask';
import { LineDraft, stockLines } from '../../../shared/utils/line-draft';

/**
 * Lập phiếu trả hàng nhà cung cấp (SupplierReturnsView.create của máy quầy): chọn nhà cung cấp, lí
 * do, các dòng hàng (lấy từ hàng bán được hoặc hàng lỗi). Hàng xuất kho ngay và trừ công nợ theo giá
 * nhập gần nhất.
 */
@Component({
  selector: 'ob-supplier-return-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, SelectModule, LineEditor],
  template: `
    <p-dialog
      header="Lập phiếu trả hàng nhà cung cấp"
      [visible]="!!suppliers()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(56rem, 98vw)' }"
    >
      @if (suppliers()) {
        <div class="flex flex-col gap-3" data-testid="supplier-return-dialog">
          <div class="grid gap-3 md:grid-cols-2">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="return-supplier">Nhà cung cấp</label>
              <p-select
                inputId="return-supplier"
                ariaLabel="Nhà cung cấp"
                [options]="options()"
                optionLabel="label"
                optionValue="value"
                placeholder="Chọn nhà cung cấp"
                [filter]="options().length > 8"
                [ngModel]="supplierId()"
                (ngModelChange)="supplierId.set($event); error.set(null)"
              />
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="return-reason">Lí do trả hàng</label>
              <input
                pInputText
                id="return-reason"
                autocomplete="off"
                placeholder="Ví dụ: sách in lỗi, hết thời vụ"
                [ngModel]="reason()"
                (ngModelChange)="reason.set($event); error.set(null)"
              />
            </div>
          </div>
          <ob-line-editor [draft]="draft" [bucket]="true" inputId="return-product" />
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Hàng được xuất kho ngay khi lập phiếu, giá trị tính theo giá nhập gần nhất từ nhà cung
            cấp và trừ vào công nợ. Cột "Lấy từ" chọn hàng bán được hoặc hàng lỗi.
          </p>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="supplier-return-error">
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
          label="Trả hàng"
          icon="pi pi-reply"
          data-testid="supplier-return-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class SupplierReturnDialog {
  readonly suppliers = input<readonly SupplierDto[] | null>(null);
  readonly created = output<SupplierReturnDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(SupplierReturnControllerService);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly draft = new LineDraft();
  protected readonly supplierId = signal<string | null>(null);
  protected readonly reason = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly options = computed(() =>
    (this.suppliers() ?? []).map((s) => ({
      label: `${s.supplierId} - ${s.name}`,
      value: s.supplierId ?? null,
    })),
  );

  constructor() {
    effect(() => {
      this.suppliers();
      untracked(() => {
        this.draft.clear();
        this.supplierId.set(null);
        this.reason.set('');
        this.error.set(null);
        this.saving.set(false);
      });
    });
  }

  protected async submit(): Promise<void> {
    if (this.saving()) {
      return;
    }
    const supplierId = this.supplierId();
    const reason = this.reason().trim();
    const problem = !supplierId
      ? 'Chưa chọn nhà cung cấp'
      : reason === ''
        ? 'Vui lòng nhập lí do trả hàng'
        : this.draft.validate();
    if (problem || !supplierId) {
      this.error.set(problem);
      return;
    }
    this.error.set(null);
    const yes = await ask(this.confirmation, {
      header: 'Trả hàng',
      message: 'Hàng sẽ được xuất kho ngay và trừ vào công nợ nhà cung cấp. Tiếp tục?',
      acceptLabel: 'Trả hàng',
    });
    if (!yes) {
      return;
    }
    this.saving.set(true);
    try {
      const created = await firstValueFrom(
        this.api.supplierReturnCreate(
          { supplierId, reason, lines: stockLines(this.draft.rows(), true) },
          { context: silentErrors() },
        ),
      );
      this.created.emit(created);
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
