import {
  ChangeDetectionStrategy,
  Component,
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
import { RadioButtonModule } from 'primeng/radiobutton';
import { SelectModule } from 'primeng/select';
import { TextareaModule } from 'primeng/textarea';
import { firstValueFrom } from 'rxjs';

import { StocktakeControllerService } from '../../../core/api/endpoints/stocktake-controller/stocktake-controller.service';
import type { ProductKind, StocktakeDto, StocktakeRequest } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { PRODUCT_KINDS } from '../../../shared/utils/catalog-labels';
import { parseIds } from '../data/count-sheet';

type Scope = 'ALL' | 'KIND' | 'LIST';

/**
 * Mở phiếu kiểm kê (StocktakesView.open của máy quầy): toàn bộ sản phẩm của cửa hàng, theo loại
 * hoặc theo danh sách mã. Phiếu chụp danh sách sản phẩm lúc mở.
 */
@Component({
  selector: 'ob-stocktake-open-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    DialogModule,
    InputTextModule,
    RadioButtonModule,
    SelectModule,
    TextareaModule,
  ],
  template: `
    <p-dialog
      header="Mở phiếu kiểm kê"
      [visible]="visible()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(36rem, 95vw)' }"
    >
      @if (visible()) {
        <div class="flex flex-col gap-3" data-testid="stocktake-open-dialog">
          <fieldset class="flex flex-col gap-2">
            <legend class="ob-label mb-1">Phạm vi kiểm kê</legend>
            <span class="flex items-center gap-2">
              <p-radiobutton
                name="scope"
                value="ALL"
                inputId="scope-all"
                [ngModel]="scope()"
                (ngModelChange)="pick($event)"
              />
              <label for="scope-all">Toàn bộ sản phẩm của cửa hàng</label>
            </span>
            <div class="flex flex-wrap items-center gap-2">
              <span class="flex items-center gap-2">
                <p-radiobutton
                  name="scope"
                  value="KIND"
                  inputId="scope-kind"
                  [ngModel]="scope()"
                  (ngModelChange)="pick($event)"
                />
                <label for="scope-kind">Theo loại</label>
              </span>
              <p-select
                appendTo="body"
                inputId="scope-kind-value"
                ariaLabel="Loại sản phẩm"
                [options]="kinds"
                optionLabel="label"
                optionValue="value"
                [disabled]="scope() !== 'KIND'"
                [ngModel]="kind()"
                (ngModelChange)="kind.set($event)"
              />
            </div>
            <span class="flex items-center gap-2">
              <p-radiobutton
                name="scope"
                value="LIST"
                inputId="scope-list"
                [ngModel]="scope()"
                (ngModelChange)="pick($event)"
              />
              <label for="scope-list">Theo danh sách mã sản phẩm</label>
            </span>
            <textarea
              pTextarea
              id="scope-ids"
              rows="3"
              aria-label="Danh sách mã sản phẩm"
              placeholder="Mã sản phẩm cách nhau bởi dấu phẩy, khoảng trắng hoặc xuống dòng"
              [disabled]="scope() !== 'LIST'"
              [value]="ids()"
              (input)="ids.set($any($event.target).value); error.set(null)"
            ></textarea>
          </fieldset>
          <div class="ob-field">
            <label class="ob-label" for="stocktake-note">Ghi chú</label>
            <input
              pInputText
              id="stocktake-note"
              autocomplete="off"
              placeholder="Ví dụ: kiểm kê cuối quý"
              [value]="note()"
              (input)="note.set($any($event.target).value)"
            />
          </div>
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            Phiếu chụp danh sách sản phẩm lúc mở; tồn hệ thống của từng dòng được chụp lúc lưu số
            đếm.
          </p>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="stocktake-open-error">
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
          label="Mở phiếu"
          icon="pi pi-folder-open"
          data-testid="stocktake-open-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class StocktakeOpenDialog {
  readonly visible = input(false);
  readonly opened = output<StocktakeDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(StocktakeControllerService);
  protected readonly kinds = PRODUCT_KINDS;
  protected readonly scope = signal<Scope>('ALL');
  protected readonly kind = signal<ProductKind>('BOOK');
  protected readonly ids = signal('');
  protected readonly note = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);

  constructor() {
    effect(() => {
      if (this.visible()) {
        untracked(() => {
          this.scope.set('ALL');
          this.kind.set('BOOK');
          this.ids.set('');
          this.note.set('');
          this.error.set(null);
          this.saving.set(false);
        });
      }
    });
  }

  protected pick(scope: Scope): void {
    this.scope.set(scope);
    this.error.set(null);
    if (scope === 'LIST') {
      setTimeout(() => document.getElementById('scope-ids')?.focus());
    }
  }

  protected async submit(): Promise<void> {
    if (this.saving()) {
      return;
    }
    const request: StocktakeRequest = {};
    if (this.scope() === 'KIND') {
      request.kind = this.kind();
    } else if (this.scope() === 'LIST') {
      const ids = parseIds(this.ids());
      if (ids.length === 0) {
        this.error.set('Nhập ít nhất một mã sản phẩm');
        return;
      }
      request.productIds = ids;
    }
    const note = this.note().trim();
    if (note) request.note = note;
    this.error.set(null);
    this.saving.set(true);
    try {
      this.opened.emit(
        await firstValueFrom(this.api.stocktakeOpen(request, { context: silentErrors() })),
      );
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
