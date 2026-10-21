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
import { CheckboxModule } from 'primeng/checkbox';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TextareaModule } from 'primeng/textarea';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import { PromotionControllerService } from '../../../core/api/endpoints/promotion-controller/promotion-controller.service';
import type {
  CustomerRank,
  DiscountType,
  ProductDto,
  PromotionDetailDto,
  PromotionKind,
  StoreDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { CUSTOMER_RANKS } from '../../../shared/utils/catalog-labels';
import { plain } from '../../../shared/utils/inputs';
import { StoreScope } from '../../../shared/utils/store-scope';
import { splitServerErrors } from '../../../shared/utils/field-errors';
import { DISCOUNT_TYPES, promotionFullyEditable } from '../data/promo-labels';
import {
  FieldErrors,
  PromotionInput,
  promotionDraft,
  promotionRequest,
  validatePromotion,
} from '../data/promotion-rules';
import { details, headline, number, plusDays, todayIso } from '../data/promotion-text';
import { StoreChoice, chosenNames, defaultChoice } from '../data/store-choice';
import { ProductFilterDialog } from './product-filter-dialog';
import { StorePicker } from './store-picker';

/** Mở hộp thoại soạn chương trình: loại, chương trình đang sửa (`null`: tạo mới), cửa hàng chọn được. */
export interface PromotionEditing {
  readonly kind: PromotionKind;
  readonly detail: PromotionDetailDto | null;
  readonly stores: readonly StoreDto[];
}

interface ProductRow {
  readonly productId: string;
  readonly name: string;
  readonly price: number;
}

const FIELDS = [
  'name',
  'description',
  'discountType',
  'discount',
  'maxDiscount',
  'minSubtotal',
  'startedDate',
  'endedDate',
  'storeIds',
  'productIds',
];

/**
 * Soạn chương trình khuyến mãi (PromotionEditor của máy quầy): thông tin, mức giảm, điều kiện
 * (hoá đơn) hoặc đổi trả (sản phẩm), thời gian, nơi áp dụng, danh sách sản phẩm; bên phải là câu
 * xem trước. Chương trình đang diễn ra chỉ sửa được tên, mô tả, ngày kết thúc (và cho đổi trả).
 */
@Component({
  selector: 'ob-promotion-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    CheckboxModule,
    DialogModule,
    InputTextModule,
    SelectModule,
    TextareaModule,
    ProductFilterDialog,
    StorePicker,
  ],
  template: `
    <p-dialog
      [header]="title()"
      [visible]="!!editing()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: product() ? 'min(72rem, 98vw)' : 'min(60rem, 98vw)' }"
    >
      @if (editing()) {
        <div
          class="grid gap-6 lg:grid-cols-[minmax(0,32rem)_minmax(0,1fr)]"
          data-testid="promo-editor"
        >
          <div class="ob-form min-w-0">
            @if (limited()) {
              <p class="ob-callout ob-callout-warn text-sm" data-testid="promo-limited">
                <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
                <span>
                  Chương trình đang diễn ra: chỉ sửa được tên, mô tả, ngày kết thúc{{
                    product() ? ', cho đổi trả' : ''
                  }}. Muốn đổi mức giảm, sản phẩm, cửa hàng... hãy dừng chương trình rồi tạo chương
                  trình mới.
                </span>
              </p>
            }
            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Thông tin</h3>
              <div class="flex flex-col gap-1">
                <label class="ob-label" for="promo-name">Tên chương trình *</label>
                <input
                  pInputText
                  id="promo-name"
                  autocomplete="off"
                  maxlength="200"
                  placeholder="Ví dụ: Tuần lễ sách thiếu nhi"
                  [ngModel]="name()"
                  (ngModelChange)="name.set($event)"
                />
                <small class="ob-field-error" role="alert">{{ errors()['name'] }}</small>
              </div>
              <div class="flex flex-col gap-1">
                <label class="ob-label" for="promo-description">Mô tả</label>
                <textarea
                  pTextarea
                  id="promo-description"
                  rows="2"
                  [ngModel]="description()"
                  (ngModelChange)="description.set($event)"
                ></textarea>
                <small class="ob-field-error" role="alert">{{ errors()['description'] }}</small>
              </div>
            </section>

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Mức giảm</h3>
              <div class="grid gap-3 sm:grid-cols-2">
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="promo-type">Cách giảm</label>
                  <p-select
                    inputId="promo-type"
                    ariaLabel="Cách giảm"
                    [options]="types()"
                    optionLabel="label"
                    optionValue="value"
                    [disabled]="limited()"
                    [ngModel]="type()"
                    (ngModelChange)="setType($event)"
                  />
                  <small class="ob-field-error" role="alert">{{ errors()['discountType'] }}</small>
                </div>
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="promo-discount">Mức giảm *</label>
                  <input
                    pInputText
                    id="promo-discount"
                    autocomplete="off"
                    inputmode="decimal"
                    [placeholder]="type() === 'PERCENT' ? '10' : '20.000'"
                    [disabled]="limited()"
                    [ngModel]="discount()"
                    (ngModelChange)="discount.set($event)"
                  />
                  <small class="ob-muted">{{ unit() }}</small>
                  <small class="ob-field-error" role="alert">{{ errors()['discount'] }}</small>
                </div>
              </div>
            </section>

            @if (product()) {
              <section class="ob-form-section min-w-0">
                <h3 class="ob-form-section-title">Đổi trả</h3>
                <span class="flex items-center gap-2">
                  <p-checkbox
                    [binary]="true"
                    inputId="promo-returns"
                    [ngModel]="allowReturns()"
                    (ngModelChange)="allowReturns.set($event)"
                  />
                  <label for="promo-returns">Cho đổi trả hàng mua theo chương trình này</label>
                </span>
                <p class="ob-note">
                  Mặc định hàng khuyến mãi không đổi trả (chỉ đổi hàng lỗi 1-1).
                </p>
              </section>
            } @else {
              <section class="ob-form-section min-w-0">
                <h3 class="ob-form-section-title">Điều kiện</h3>
                <div class="grid gap-3 sm:grid-cols-2">
                  <div class="flex flex-col gap-1">
                    <label class="ob-label" for="promo-max">Giảm tối đa</label>
                    <input
                      pInputText
                      id="promo-max"
                      autocomplete="off"
                      inputmode="numeric"
                      [disabled]="limited() || type() !== 'PERCENT'"
                      [ngModel]="maxDiscount()"
                      (ngModelChange)="maxDiscount.set($event)"
                    />
                    <small class="ob-muted">Để trống: không giới hạn</small>
                    <small class="ob-field-error" role="alert">{{ errors()['maxDiscount'] }}</small>
                  </div>
                  <div class="flex flex-col gap-1">
                    <label class="ob-label" for="promo-min">Đơn tối thiểu</label>
                    <input
                      pInputText
                      id="promo-min"
                      autocomplete="off"
                      inputmode="numeric"
                      [disabled]="limited()"
                      [ngModel]="minSubtotal()"
                      (ngModelChange)="minSubtotal.set($event)"
                    />
                    <small class="ob-muted">Tính trên tổng sau giảm giá sản phẩm</small>
                    <small class="ob-field-error" role="alert">{{ errors()['minSubtotal'] }}</small>
                  </div>
                  <div class="flex flex-col gap-1">
                    <label class="ob-label" for="promo-audience">Đối tượng</label>
                    <p-select
                      inputId="promo-audience"
                      ariaLabel="Đối tượng"
                      [options]="audiences"
                      optionLabel="label"
                      optionValue="value"
                      [disabled]="limited()"
                      [ngModel]="membersOnly()"
                      (ngModelChange)="membersOnly.set($event)"
                    />
                  </div>
                  <div class="flex flex-col gap-1">
                    <label class="ob-label" for="promo-rank">Hạng thành viên tối thiểu</label>
                    <p-select
                      inputId="promo-rank"
                      ariaLabel="Hạng thành viên tối thiểu"
                      [options]="ranks"
                      optionLabel="label"
                      optionValue="value"
                      [disabled]="limited() || !membersOnly()"
                      [ngModel]="rank()"
                      (ngModelChange)="rank.set($event)"
                    />
                  </div>
                </div>
                <span class="flex items-center gap-2">
                  <p-checkbox
                    [binary]="true"
                    inputId="promo-exclude"
                    [disabled]="limited()"
                    [ngModel]="exclude()"
                    (ngModelChange)="exclude.set($event)"
                  />
                  <label for="promo-exclude">Không áp dụng cho hàng đang giảm giá</label>
                </span>
                <p class="ob-note">
                  Bật thì hàng đang hưởng khuyến mãi sản phẩm không tính vào đơn tối thiểu và không
                  được giảm thêm.
                </p>
              </section>
            }

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Thời gian</h3>
              <div class="grid gap-3 sm:grid-cols-2">
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="promo-start">Từ ngày</label>
                  <input
                    pInputText
                    id="promo-start"
                    type="date"
                    [disabled]="limited()"
                    [ngModel]="start()"
                    (ngModelChange)="start.set($event || null)"
                  />
                  <small class="ob-field-error" role="alert">{{ errors()['startedDate'] }}</small>
                </div>
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="promo-end">Đến ngày</label>
                  <input
                    pInputText
                    id="promo-end"
                    type="date"
                    [ngModel]="end()"
                    (ngModelChange)="end.set($event || null)"
                  />
                  <small class="ob-muted">Tính cả hai ngày</small>
                  <small class="ob-field-error" role="alert">{{ errors()['endedDate'] }}</small>
                </div>
              </div>
            </section>

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Nơi áp dụng</h3>
              <ob-store-picker
                [stores]="editing()!.stores"
                permission="PROMOTION_MANAGE"
                [value]="stores()"
                [locked]="limited()"
                [error]="errors()['storeIds'] ?? null"
                (changed)="stores.set($event)"
              />
            </section>
          </div>

          <div class="ob-editor-side flex min-w-0 flex-col gap-4">
            <div class="ob-editor-preview" data-testid="promo-preview">
              <span class="ob-section-title mb-0">
                <i class="pi pi-eye mr-1" aria-hidden="true"></i>Xem trước
              </span>
              <strong class="text-base" data-testid="promo-preview-headline">{{
                preview().headline
              }}</strong>
              <ul class="ob-muted flex list-disc flex-col gap-1 pl-5 text-sm">
                @for (line of preview().lines; track $index) {
                  <li>{{ line }}</li>
                }
              </ul>
            </div>

            @if (product()) {
              <section class="ob-form-section min-w-0">
                <h3 class="ob-form-section-title">Sản phẩm áp dụng</h3>
                <div class="flex items-start gap-2">
                  <div class="flex flex-1 flex-col gap-1">
                    <label class="sr-only" for="promo-product-code">Thêm sản phẩm</label>
                    <input
                      pInputText
                      id="promo-product-code"
                      autocomplete="off"
                      placeholder="Mã sản phẩm, ISBN hoặc mã vạch rồi Enter"
                      [disabled]="limited() || adding()"
                      [ngModel]="productCode()"
                      (ngModelChange)="productCode.set($event); productError.set(null)"
                      (keydown.enter)="$event.preventDefault(); addByCode()"
                    />
                    <small class="ob-field-error" role="alert" data-testid="promo-product-error">{{
                      productError()
                    }}</small>
                  </div>
                  <p-button
                    label="Thêm"
                    icon="pi pi-plus"
                    severity="secondary"
                    [disabled]="limited()"
                    [loading]="adding()"
                    (onClick)="addByCode()"
                  />
                </div>
                <div class="flex flex-wrap items-center gap-2">
                  <p-button
                    label="Thêm theo bộ lọc…"
                    icon="pi pi-filter"
                    severity="secondary"
                    [outlined]="true"
                    size="small"
                    data-testid="promo-product-filter"
                    [disabled]="limited()"
                    (onClick)="filterOpen.set(true)"
                  />
                  <p-button
                    label="Bỏ dòng chọn"
                    icon="pi pi-minus"
                    severity="secondary"
                    [text]="true"
                    size="small"
                    [disabled]="limited() || selected().size === 0"
                    (onClick)="removeSelected()"
                  />
                  <p-button
                    label="Bỏ hết"
                    icon="pi pi-trash"
                    severity="secondary"
                    [text]="true"
                    size="small"
                    [disabled]="limited() || products().length === 0"
                    (onClick)="clearProducts()"
                  />
                  <span class="ob-muted ml-auto text-sm" data-testid="promo-product-count"
                    >{{ count(products().length) }} sản phẩm</span
                  >
                </div>
                <div class="ob-line-table-wrap max-h-72">
                  <table class="ob-line-table" aria-label="Sản phẩm áp dụng">
                    <thead>
                      <tr>
                        <th class="w-8"><span class="sr-only">Chọn</span></th>
                        <th>Mã sản phẩm</th>
                        <th>Tên sản phẩm</th>
                        <th class="text-right">Giá bán</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (row of products(); track row.productId) {
                        <tr
                          [class.ob-line-selected]="selected().has(row.productId)"
                          [attr.data-testid]="'promo-product-' + row.productId"
                        >
                          <td>
                            <input
                              type="checkbox"
                              [attr.aria-label]="'Chọn ' + row.productId"
                              [disabled]="limited()"
                              [checked]="selected().has(row.productId)"
                              (change)="toggle(row.productId)"
                              (keydown.delete)="$event.preventDefault(); removeSelected()"
                            />
                          </td>
                          <td class="whitespace-nowrap">{{ row.productId }}</td>
                          <td>{{ row.name }}</td>
                          <td class="text-right whitespace-nowrap">{{ money(row.price) }}</td>
                        </tr>
                      } @empty {
                        <tr>
                          <td colspan="4" class="ob-line-empty">Chưa có sản phẩm nào</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
                <small class="ob-field-error" role="alert">{{ errors()['productIds'] }}</small>
                <p class="ob-note">
                  Lưu thành danh sách cố định: sản phẩm tạo sau không tự vào chương trình.
                </p>
              </section>
            }
          </div>
        </div>
        @if (formError(); as message) {
          <p
            class="ob-callout ob-callout-danger mt-4 text-sm whitespace-pre-line"
            role="alert"
            data-testid="promo-editor-error"
          >
            {{ message }}
          </p>
        }
      }
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="cancelled.emit()"
        />
        <p-button
          [label]="editing()?.detail ? 'Lưu' : 'Lưu nháp'"
          icon="pi pi-save"
          data-testid="promo-save"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
    <ob-product-filter-dialog
      [visible]="filterOpen()"
      (found)="addFound($event)"
      (cancelled)="filterOpen.set(false)"
    />
  `,
  styles: `
    .ob-editor-preview {
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
      padding: 1rem 1.125rem;
      border: 1px solid var(--ob-accent-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-accent-softer);
    }
    @media (min-width: 1024px) {
      .ob-editor-side {
        padding-left: 1.5rem;
        border-left: 1px solid var(--ob-border);
      }
    }
  `,
})
export class PromotionEditor {
  readonly editing = input<PromotionEditing | null>(null);
  readonly saved = output<{ detail: PromotionDetailDto; created: boolean }>();
  readonly cancelled = output<void>();

  private readonly api = inject(PromotionControllerService);
  private readonly productsApi = inject(ProductControllerService);
  private readonly notifier = inject(Notifier);
  private readonly access = inject(AccessService);
  private readonly scope = inject(StoreScope);

  protected readonly money = formatMoney;
  protected readonly count = formatNumber;
  protected readonly ranks = CUSTOMER_RANKS;
  protected readonly audiences = [
    { label: 'Mọi khách (kể cả khách lẻ)', value: false },
    { label: 'Chỉ thành viên', value: true },
  ];

  protected readonly name = signal('');
  protected readonly description = signal('');
  protected readonly type = signal<DiscountType>('PERCENT');
  protected readonly discount = signal('');
  protected readonly maxDiscount = signal('');
  protected readonly minSubtotal = signal('');
  protected readonly membersOnly = signal(false);
  protected readonly rank = signal<CustomerRank>('NOTHING');
  protected readonly exclude = signal(false);
  protected readonly allowReturns = signal(false);
  protected readonly start = signal<string | null>(null);
  protected readonly end = signal<string | null>(null);
  protected readonly stores = signal<StoreChoice>({ allStores: true, storeIds: [] });
  protected readonly products = signal<readonly ProductRow[]>([]);
  protected readonly selected = signal<ReadonlySet<string>>(new Set());
  protected readonly productCode = signal('');
  protected readonly productError = signal<string | null>(null);
  protected readonly adding = signal(false);
  protected readonly filterOpen = signal(false);
  protected readonly errors = signal<FieldErrors>({});
  protected readonly formError = signal<string | null>(null);
  protected readonly saving = signal(false);

  protected readonly product = computed(() => this.editing()?.kind === 'PRODUCT');
  protected readonly limited = computed(() => {
    const detail = this.editing()?.detail;
    return !!detail && !promotionFullyEditable(detail.status);
  });
  protected readonly title = computed(() => {
    const e = this.editing();
    if (!e) {
      return '';
    }
    if (e.detail) {
      return 'Sửa chương trình ' + e.detail.promotion?.promotionId;
    }
    return e.kind === 'PRODUCT' ? 'Thêm khuyến mãi sản phẩm' : 'Thêm khuyến mãi hoá đơn';
  });
  protected readonly types = computed(() =>
    this.product() ? DISCOUNT_TYPES : DISCOUNT_TYPES.filter((t) => t.value !== 'FIXED_PRICE'),
  );
  protected readonly unit = computed(() => {
    switch (this.type()) {
      case 'PERCENT':
        return '% giá bán';
      case 'PRICE':
        return this.product() ? 'đồng trên mỗi sản phẩm' : 'đồng trên hoá đơn';
      default:
        return 'đồng: giá bán sau giảm; sản phẩm rẻ hơn giữ giá cũ';
    }
  });
  protected readonly preview = computed(() => {
    const e = this.editing();
    if (!e) {
      return { headline: '', lines: [] as string[] };
    }
    const draft = promotionDraft(this.input(), chosenNames(this.stores(), e.stores));
    return { headline: headline(draft), lines: details(draft) };
  });

  constructor() {
    effect(() => {
      const e = this.editing();
      if (e) {
        untracked(() => this.fill(e));
      }
    });
  }

  private fill(e: PromotionEditing): void {
    this.errors.set({});
    this.formError.set(null);
    this.saving.set(false);
    this.productCode.set('');
    this.productError.set(null);
    this.selected.set(new Set());
    this.filterOpen.set(false);
    const detail = e.detail;
    const p = detail?.promotion;
    if (!detail || !p) {
      const today = todayIso();
      this.name.set('');
      this.description.set('');
      this.type.set('PERCENT');
      this.discount.set('');
      this.maxDiscount.set('');
      this.minSubtotal.set('0');
      this.membersOnly.set(false);
      this.rank.set('NOTHING');
      this.exclude.set(false);
      this.allowReturns.set(false);
      this.start.set(today);
      this.end.set(plusDays(today, 7));
      this.stores.set(
        defaultChoice(
          e.stores,
          (id) => this.access.canAt('PROMOTION_MANAGE', id),
          this.scope.home(),
        ),
      );
      this.products.set([]);
      return;
    }
    this.name.set(p.name ?? '');
    this.description.set(detail.description ?? '');
    this.type.set(p.discountType ?? 'PERCENT');
    this.discount.set(p.discountType === 'PERCENT' ? number(p.discount) : plain(p.discount));
    this.maxDiscount.set(plain(p.maxDiscount));
    this.minSubtotal.set(plain(p.minSubtotal));
    this.membersOnly.set(p.membersOnly);
    this.rank.set(p.minimumRank ?? 'NOTHING');
    this.exclude.set(p.excludeDiscountedItems);
    this.allowReturns.set(p.allowReturns);
    this.start.set(p.startedDate ?? null);
    this.end.set(p.endedDate ?? null);
    this.stores.set({
      allStores: detail.allStores,
      storeIds: detail.allStores ? [] : (detail.stores ?? []).map((s) => s.storeId!),
    });
    this.products.set(
      (detail.products ?? []).map((row) => ({
        productId: row.productId ?? '',
        name: row.name ?? '',
        price: row.price,
      })),
    );
  }

  private input(): PromotionInput {
    const choice = this.stores();
    return {
      kind: this.editing()?.kind ?? 'PRODUCT',
      name: this.name(),
      description: this.description(),
      type: this.type(),
      discount: this.discount(),
      maxDiscount: this.type() === 'PERCENT' ? this.maxDiscount() : '',
      minSubtotal: this.minSubtotal(),
      membersOnly: this.membersOnly(),
      minimumRank: this.rank(),
      excludeDiscountedItems: this.exclude(),
      allowReturns: this.allowReturns(),
      start: this.start(),
      end: this.end(),
      allStores: choice.allStores,
      storeIds: choice.allStores ? [] : choice.storeIds,
      productIds: this.products().map((p) => p.productId),
    };
  }

  protected setType(type: DiscountType): void {
    this.type.set(type);
    if (type !== 'PERCENT') {
      this.maxDiscount.set('');
    }
  }

  protected toggle(productId: string): void {
    const next = new Set(this.selected());
    if (next.has(productId)) {
      next.delete(productId);
    } else {
      next.add(productId);
    }
    this.selected.set(next);
  }

  protected clearProducts(): void {
    this.products.set([]);
    this.selected.set(new Set());
  }

  protected removeSelected(): void {
    const selected = this.selected();
    if (selected.size === 0 || this.limited()) {
      return;
    }
    this.products.set(this.products().filter((row) => !selected.has(row.productId)));
    this.selected.set(new Set());
  }

  private contains(productId: string | null | undefined): boolean {
    const id = (productId ?? '').toLowerCase();
    return this.products().some((row) => row.productId.toLowerCase() === id);
  }

  protected async addByCode(): Promise<void> {
    const code = this.productCode().trim();
    if (code === '' || this.limited() || this.adding()) {
      return;
    }
    this.productError.set(null);
    if (this.contains(code)) {
      this.productError.set(`Sản phẩm ${code} đã có trong danh sách`);
      return;
    }
    this.adding.set(true);
    try {
      const product = await firstValueFrom(
        this.productsApi.productLookup({ code }, { context: silentErrors() }),
      );
      if (this.contains(product.productId)) {
        this.productError.set(`Sản phẩm ${product.productId} đã có trong danh sách`);
        return;
      }
      this.productCode.set('');
      this.add([product]);
    } catch (error) {
      this.productError.set(toProblem(error).message);
    } finally {
      this.adding.set(false);
      setTimeout(() => document.getElementById('promo-product-code')?.focus());
    }
  }

  protected addFound(found: readonly ProductDto[]): void {
    this.filterOpen.set(false);
    if (found.length === 0) {
      this.notifier.info('Không có sản phẩm nào khớp bộ lọc');
    } else {
      this.add(found);
    }
  }

  private add(found: readonly ProductDto[]): void {
    const rows: ProductRow[] = [];
    for (const product of found) {
      const id = product.productId;
      if (id && !this.contains(id) && !rows.some((r) => r.productId === id)) {
        rows.push({ productId: id, name: product.name ?? '', price: product.price });
      }
    }
    this.products.set([...this.products(), ...rows]);
    this.notifier.info(`Đã thêm ${rows.length} sản phẩm`);
  }

  protected async submit(): Promise<void> {
    const e = this.editing();
    if (!e || this.saving()) {
      return;
    }
    const input = this.input();
    const errors = validatePromotion(input);
    this.errors.set(errors);
    this.formError.set(null);
    if (Object.keys(errors).length > 0) {
      return;
    }
    const request = promotionRequest(input);
    const id = e.detail?.promotion?.promotionId;
    this.saving.set(true);
    try {
      const options = { context: silentErrors() };
      const detail = await firstValueFrom(
        id
          ? this.api.promotionUpdate(id, request, options)
          : this.api.promotionCreate(request, options),
      );
      this.saved.emit({ detail, created: !id });
    } catch (error) {
      const split = splitServerErrors(error, FIELDS);
      this.errors.set(split.fields);
      this.formError.set(split.general);
    } finally {
      this.saving.set(false);
    }
  }
}
