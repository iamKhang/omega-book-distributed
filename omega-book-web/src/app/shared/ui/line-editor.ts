import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { IconFieldModule } from 'primeng/iconfield';
import { InputIconModule } from 'primeng/inputicon';
import { InputTextModule } from 'primeng/inputtext';
import { firstValueFrom } from 'rxjs';

import { ProductControllerService } from '../../core/api/endpoints/product-controller/product-controller.service';
import type { StockBucket } from '../../core/api/model';
import { silentErrors } from '../../core/errors/http-context';
import { Notifier } from '../../core/errors/notifier';
import { toProblem } from '../../core/errors/problem';
import { ScannerService } from '../../core/scanner/scanner.service';
import { formatMoney } from '../pipes/format';
import { decimal, integer, plain } from '../utils/inputs';
import { LineDraft, LineRow, effectiveCost, lineAmount } from '../utils/line-draft';
import { STOCK_BUCKETS } from '../utils/stock-text';

/**
 * Bảng các dòng sản phẩm của chứng từ đang lập (LineEditor của máy quầy: đơn đặt hàng, trả hàng nhà
 * cung cấp, chuyển kho, xuất huỷ). Gõ hoặc quét mã sản phẩm / ISBN / mã vạch rồi Enter để thêm
 * (súng quét dùng được cả khi con trỏ không ở ô mã); trùng mã thì cộng dồn số lượng; sửa số lượng,
 * loại hàng, chiết khấu, giá nhập ngay trên dòng; Delete bỏ dòng đang chọn.
 */
@Component({
  selector: 'ob-line-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, IconFieldModule, InputIconModule, InputTextModule],
  template: `
    <div class="flex flex-col gap-2" data-testid="line-editor">
      <div class="flex flex-wrap items-center gap-2">
        <p-iconfield class="w-80 max-w-full">
          <p-inputicon styleClass="pi pi-search" />
          <input
            #code
            pInputText
            class="w-full"
            [id]="inputId()"
            autocomplete="off"
            aria-label="Mã sản phẩm, ISBN hoặc mã vạch"
            placeholder="Mã sản phẩm, ISBN hoặc mã vạch, Enter để thêm"
            (keydown.enter)="$event.preventDefault(); addTyped()"
          />
        </p-iconfield>
        <p-button
          label="Thêm"
          icon="pi pi-plus"
          severity="secondary"
          [outlined]="true"
          [loading]="adding()"
          (onClick)="addTyped()"
        />
        <p-button
          label="Bỏ dòng"
          icon="pi pi-trash"
          severity="secondary"
          [outlined]="true"
          [disabled]="draft().selected() === null"
          (onClick)="draft().remove()"
        />
        <span class="grow"></span>
        <strong data-testid="line-total">{{ draft().totalText(purchaseCost()) }}</strong>
      </div>
      <div class="ob-line-table-wrap">
        <table class="ob-line-table" data-testid="line-table">
          <thead>
            <tr>
              <th scope="col">Mã sản phẩm</th>
              <th scope="col">Tên sản phẩm</th>
              @if (bucket()) {
                <th scope="col">Lấy từ</th>
              }
              <th scope="col" class="ob-num">Số lượng</th>
              @if (purchaseCost()) {
                <th scope="col" class="ob-num">Giá bìa/giá bán</th>
                <th scope="col" class="ob-num">Chiết khấu %</th>
                <th scope="col" class="ob-num">Giá nhập</th>
                <th scope="col" class="ob-num">Thành tiền</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (row of draft().rows(); track row.key) {
              <tr
                tabindex="0"
                [class.ob-line-selected]="draft().selected() === row.key"
                [attr.aria-selected]="draft().selected() === row.key"
                [attr.data-testid]="'line-' + row.productId"
                (focusin)="draft().selected.set(row.key)"
                (click)="draft().selected.set(row.key)"
                (keydown.delete)="onDelete($event, row)"
                (keydown.arrowdown)="move($event, 1)"
                (keydown.arrowup)="move($event, -1)"
              >
                <td class="whitespace-nowrap">{{ row.productId }}</td>
                <td>{{ row.name }}</td>
                @if (bucket()) {
                  <td>
                    <select
                      class="ob-native-select"
                      [attr.aria-label]="'Lấy từ ' + row.productId"
                      (change)="setBucket(row, $event)"
                    >
                      @for (b of buckets; track b.value) {
                        <option [value]="b.value" [selected]="b.value === row.bucket">
                          {{ b.label }}
                        </option>
                      }
                    </select>
                  </td>
                }
                <td class="ob-num">
                  <input
                    pInputText
                    class="ob-cell-input w-20"
                    inputmode="numeric"
                    autocomplete="off"
                    [attr.aria-label]="'Số lượng ' + row.productId"
                    [value]="row.quantity"
                    (change)="setQuantity(row, $event)"
                  />
                </td>
                @if (purchaseCost()) {
                  <td class="ob-num">{{ money(row.price) }}</td>
                  <td class="ob-num">
                    <input
                      pInputText
                      class="ob-cell-input w-20"
                      inputmode="decimal"
                      autocomplete="off"
                      [attr.aria-label]="'Chiết khấu ' + row.productId"
                      [value]="plain(row.discount)"
                      (change)="setDiscount(row, $event)"
                    />
                  </td>
                  <td class="ob-num">
                    <input
                      pInputText
                      class="ob-cell-input w-28"
                      inputmode="numeric"
                      autocomplete="off"
                      [attr.aria-label]="'Giá nhập ' + row.productId"
                      [value]="plain(cost(row))"
                      (change)="setUnitCost(row, $event)"
                    />
                  </td>
                  <td class="ob-num">{{ money(amount(row)) }}</td>
                }
              </tr>
            } @empty {
              <tr>
                <td [attr.colspan]="columns()" class="ob-line-empty">
                  <strong>Chưa có sản phẩm</strong>
                  <span class="ob-muted"
                    >Gõ hoặc quét mã sản phẩm ở ô phía trên rồi bấm Enter.</span
                  >
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `,
})
export class LineEditor {
  readonly draft = input.required<LineDraft>();
  /** Cột "Lấy từ" (hàng bán được / hàng lỗi): trả hàng NCC, xuất huỷ. */
  readonly bucket = input(false);
  /** Cột chiết khấu, giá nhập, thành tiền: đơn đặt hàng. */
  readonly purchaseCost = input(false);
  readonly inputId = input('line-product');

  private readonly products = inject(ProductControllerService);
  private readonly notifier = inject(Notifier);
  private readonly code = viewChild.required<ElementRef<HTMLInputElement>>('code');

  protected readonly buckets = STOCK_BUCKETS;
  protected readonly money = formatMoney;
  protected readonly plain = plain;
  protected readonly cost = effectiveCost;
  protected readonly amount = lineAmount;
  protected readonly adding = signal(false);
  /** Mã quét liên tiếp được tra lần lượt, đúng thứ tự quét. */
  private queue: Promise<void> = Promise.resolve();

  constructor() {
    inject(ScannerService).listen((code) => this.enqueue(code), inject(DestroyRef));
  }

  protected columns(): number {
    return 3 + (this.bucket() ? 1 : 0) + (this.purchaseCost() ? 4 : 0);
  }

  /** Đặt con trỏ vào ô mã sản phẩm. */
  focus(): void {
    this.code().nativeElement.focus();
  }

  protected addTyped(): void {
    const input = this.code().nativeElement;
    const code = input.value.trim();
    if (code === '') {
      input.focus();
      return;
    }
    this.enqueue(code, true);
  }

  private enqueue(code: string, typed = false): void {
    this.queue = this.queue.then(() => this.lookup(code, typed));
  }

  private async lookup(code: string, typed: boolean): Promise<void> {
    const input = this.code().nativeElement;
    this.adding.set(true);
    try {
      const product = await firstValueFrom(
        this.products.productLookup({ code }, { context: silentErrors() }),
      );
      this.draft().addProduct(product, 1);
      if (typed) {
        input.value = '';
      }
    } catch (error) {
      this.notifier.error(`Không thêm được ${code}`, toProblem(error).message);
      if (typed) {
        setTimeout(() => input.select());
      }
    } finally {
      this.adding.set(false);
      if (typed) {
        setTimeout(() => input.focus());
      }
    }
  }

  protected setQuantity(row: LineRow, event: Event): void {
    const target = event.target as HTMLInputElement;
    const value = target.value.trim() === '' ? 0 : integer(target.value);
    if (value === null) {
      target.value = String(row.quantity);
      return;
    }
    this.draft().setQuantity(row.key, value);
  }

  protected setBucket(row: LineRow, event: Event): void {
    this.draft().setBucket(row.key, (event.target as HTMLSelectElement).value as StockBucket);
  }

  protected setDiscount(row: LineRow, event: Event): void {
    const target = event.target as HTMLInputElement;
    const value = target.value.trim() === '' ? null : decimal(target.value);
    if (
      (value === null && target.value.trim() !== '') ||
      !this.draft().setDiscount(row.key, value)
    ) {
      target.value = plain(row.discount);
    }
  }

  protected setUnitCost(row: LineRow, event: Event): void {
    const target = event.target as HTMLInputElement;
    const text = target.value.replace(/[.\s\u00a0₫đ]/g, '');
    const value = text === '' ? null : decimal(text);
    if ((value === null && text !== '') || !this.draft().setUnitCost(row.key, value)) {
      target.value = plain(effectiveCost(row));
    }
  }

  protected onDelete(event: Event, row: LineRow): void {
    if (event.target === event.currentTarget) {
      event.preventDefault();
      const tr = event.currentTarget as HTMLElement;
      const next = (tr.nextElementSibling ?? tr.previousElementSibling) as HTMLElement | null;
      this.draft().remove(row.key);
      setTimeout(() => next?.focus());
    }
  }

  protected move(event: Event, step: number): void {
    if (event.target !== event.currentTarget) {
      return;
    }
    const tr = event.currentTarget as HTMLElement;
    const target = (
      step > 0 ? tr.nextElementSibling : tr.previousElementSibling
    ) as HTMLElement | null;
    if (target) {
      event.preventDefault();
      target.focus();
    }
  }
}
