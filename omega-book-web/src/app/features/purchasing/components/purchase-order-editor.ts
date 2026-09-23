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

import { PurchaseOrderControllerService } from '../../../core/api/endpoints/purchase-order-controller/purchase-order-controller.service';
import type { PurchaseOrderDto, SupplierDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatMoney } from '../../../shared/pipes/format';
import { LineEditor } from '../../../shared/ui/line-editor';
import { LineDraft } from '../../../shared/utils/line-draft';
import {
  applyDefault,
  countText,
  orderRequest,
  rowOf,
  rowsOf,
  supplierChanged,
  terms,
} from '../data/purchase-costs';
import type { OrderEditorData } from '../data/purchase-orders.store';

/**
 * Lập hoặc sửa đơn đặt hàng nháp (PurchaseOrderEditor của máy quầy, thay PurchaseOrderEditor của
 * Swing): chọn nhà cung cấp, thêm sản phẩm theo mã (hoặc quét) hay từ gợi ý hàng sắp hết, sửa số
 * lượng, chiết khấu, giá nhập; "Lưu nháp" gửi máy chủ (máy chủ tính lại giá).
 */
@Component({
  selector: 'ob-purchase-order-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, SelectModule, LineEditor],
  template: `
    <p-dialog
      [header]="title()"
      [visible]="!!data()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(64rem, 98vw)' }"
    >
      @if (data(); as d) {
        <div class="flex flex-col gap-3" data-testid="order-editor">
          <div class="grid gap-3 md:grid-cols-2">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="order-supplier">Nhà cung cấp</label>
              <p-select
                inputId="order-supplier"
                ariaLabel="Nhà cung cấp"
                [options]="supplierOptions()"
                optionLabel="label"
                optionValue="value"
                placeholder="Chọn nhà cung cấp"
                [filter]="supplierOptions().length > 8"
                [ngModel]="supplierId()"
                (ngModelChange)="chooseSupplier($event)"
              />
              <small class="ob-muted" data-testid="order-terms">{{ termsText() }}</small>
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="order-note">Ghi chú</label>
              <input
                pInputText
                id="order-note"
                autocomplete="off"
                placeholder="Ghi chú cho nhà cung cấp hoặc người nhận hàng"
                [ngModel]="note()"
                (ngModelChange)="note.set($event)"
              />
            </div>
          </div>
          <div class="flex flex-wrap items-center gap-2">
            <p-button
              label="Thêm hàng sắp hết (gợi ý)"
              icon="pi pi-lightbulb"
              severity="secondary"
              [outlined]="true"
              [loading]="suggesting()"
              (onClick)="suggest()"
            />
          </div>
          <ob-line-editor [draft]="draft" [purchaseCost]="true" inputId="order-product" />
          <div class="ob-stat-row">
            <div class="ob-stat">
              <span class="ob-stat-value" data-testid="order-editor-total">{{
                money(draft.total())
              }}</span>
              <span class="ob-stat-label">Tổng tiền dự kiến</span>
            </div>
            <div class="ob-stat">
              <span class="ob-stat-value">{{ count() }}</span>
              <span class="ob-stat-label">Số dòng, số lượng</span>
            </div>
          </div>
          <p class="ob-note text-sm">
            Sách: giá nhập theo chiết khấu % trên giá bìa (mặc định của nhà cung cấp). Văn phòng
            phẩm: giá nhập theo giá vốn hiện tại. Sửa chiết khấu hoặc giá nhập ngay trên dòng;
            server tính lại khi lưu.
          </p>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="order-editor-error">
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
          label="Lưu nháp"
          icon="pi pi-save"
          data-testid="order-save"
          [loading]="saving()"
          (onClick)="save()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class PurchaseOrderEditor {
  readonly data = input<OrderEditorData | null>(null);
  readonly saved = output<PurchaseOrderDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(PurchaseOrderControllerService);
  private readonly notifier = inject(Notifier);

  protected readonly money = formatMoney;
  protected readonly supplierId = signal<string | null>(null);
  protected readonly note = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly suggesting = signal(false);

  protected readonly supplier = computed<SupplierDto | null>(
    () => this.data()?.suppliers.find((s) => s.supplierId === this.supplierId()) ?? null,
  );
  protected readonly draft = new LineDraft({
    onAdded: (row) => applyDefault(row, this.supplier()),
  });
  protected readonly supplierOptions = computed(() =>
    (this.data()?.suppliers ?? []).map((s) => ({
      label: `${s.supplierId} - ${s.name}`,
      value: s.supplierId ?? null,
    })),
  );
  protected readonly termsText = computed(() => terms(this.supplier()));
  protected readonly count = computed(() => countText(this.draft.rows()));
  protected readonly title = computed(() => {
    const order = this.data()?.order;
    return order ? `Sửa đơn đặt hàng ${order.purchaseOrderId}` : 'Lập đơn đặt hàng';
  });

  constructor() {
    effect(() => {
      const data = this.data();
      untracked(() => this.reset(data));
    });
  }

  private reset(data: OrderEditorData | null): void {
    this.error.set(null);
    this.saving.set(false);
    if (!data) {
      return;
    }
    const order = data.order;
    this.supplierId.set(order?.supplierId ?? null);
    this.note.set(order?.note ?? '');
    if (order) {
      this.draft.setAll(rowsOf(order));
    } else {
      this.draft.clear();
    }
  }

  protected chooseSupplier(id: string | null): void {
    const previous = this.supplier();
    this.supplierId.set(id);
    const next = this.supplier();
    this.draft.updateAll((row) => supplierChanged(row, previous, next));
    this.error.set(null);
  }

  protected async suggest(): Promise<void> {
    if (this.suggesting()) {
      return;
    }
    this.suggesting.set(true);
    this.error.set(null);
    try {
      const suggestions = await firstValueFrom(
        this.api.purchaseOrderSuggestions({ context: silentErrors() }),
      );
      let added = 0;
      for (const suggestion of suggestions) {
        if (suggestion.productId && !this.draft.contains(suggestion.productId)) {
          this.draft.add(rowOf(suggestion));
          added++;
        }
      }
      if (added === 0) {
        this.error.set(
          suggestions.length === 0
            ? 'Không có sản phẩm nào dưới tồn tối thiểu'
            : 'Các sản phẩm gợi ý đã có trong đơn',
        );
      } else {
        this.notifier.info(`Đã thêm ${added} sản phẩm sắp hết hàng`);
      }
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.suggesting.set(false);
    }
  }

  protected async save(): Promise<void> {
    const data = this.data();
    if (!data || this.saving()) {
      return;
    }
    const supplierId = this.supplierId();
    if (!supplierId) {
      this.error.set('Chưa chọn nhà cung cấp');
      return;
    }
    const problem = this.draft.validate();
    if (problem) {
      this.error.set(problem);
      return;
    }
    this.error.set(null);
    this.saving.set(true);
    const request = orderRequest(supplierId, this.note(), this.draft.rows());
    const options = { context: silentErrors() };
    try {
      const order = await firstValueFrom(
        data.order?.purchaseOrderId
          ? this.api.purchaseOrderUpdate(data.order.purchaseOrderId, request, options)
          : this.api.purchaseOrderCreate(request, options),
      );
      this.saved.emit(order);
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
