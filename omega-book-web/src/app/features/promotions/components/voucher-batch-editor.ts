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
import { VoucherBatchControllerService } from '../../../core/api/endpoints/voucher-batch-controller/voucher-batch-controller.service';
import type {
  CustomerRank,
  DiscountType,
  StoreDto,
  VoucherBatchDetailDto,
  VoucherBatchDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { CUSTOMER_RANKS } from '../../../shared/utils/catalog-labels';
import { plain } from '../../../shared/utils/inputs';
import { StoreScope } from '../../../shared/utils/store-scope';
import { prefixProblem } from '../../../shared/utils/voucher-codes';
import { splitServerErrors } from '../../../shared/utils/field-errors';
import { DISCOUNT_TYPES } from '../data/promo-labels';
import type { FieldErrors } from '../data/promotion-rules';
import { number, plusDays, todayIso } from '../data/promotion-text';
import { StoreChoice, chosenNames, defaultChoice } from '../data/store-choice';
import {
  VoucherInput,
  batchDraft,
  batchRequest,
  exampleCode,
  limited as isLimited,
  prefixHint,
  validateBatch,
} from '../data/voucher-rules';
import { previewDetails, previewHeadline } from '../data/voucher-text';
import { StorePicker } from './store-picker';

/** Mở hộp thoại soạn đợt: đợt đang sửa (`null`: tạo mới), cửa hàng chọn được. */
export interface VoucherEditing {
  readonly detail: VoucherBatchDetailDto | null;
  readonly stores: readonly StoreDto[];
}

const FIELDS = [
  'name',
  'description',
  'prefix',
  'discountType',
  'discount',
  'maxDiscount',
  'minSubtotal',
  'startDate',
  'endDate',
  'validDays',
  'storeIds',
];

/**
 * Soạn đợt voucher (VoucherBatchEditor của máy quầy): thông tin, tiền tố mã, mức giảm, điều kiện,
 * thời hạn, nơi áp dụng; bên phải là phiếu voucher xem trước. Đợt đã kích hoạt chỉ sửa được tên,
 * mô tả và ngày kết thúc; đợt đã có mã không đổi được tiền tố.
 */
@Component({
  selector: 'ob-voucher-batch-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    CheckboxModule,
    DialogModule,
    InputTextModule,
    SelectModule,
    TextareaModule,
    StorePicker,
  ],
  template: `
    <p-dialog
      [header]="title()"
      [visible]="!!editing()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(64rem, 98vw)' }"
    >
      @if (editing()) {
        <div
          class="grid gap-6 lg:grid-cols-[minmax(0,34rem)_minmax(0,1fr)]"
          data-testid="voucher-editor"
        >
          <div class="ob-form min-w-0">
            @if (limited()) {
              <p class="ob-callout ob-callout-warn text-sm" data-testid="voucher-limited">
                <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
                <span>
                  Đợt đã kích hoạt: chỉ sửa được tên, mô tả và ngày kết thúc. Muốn đổi mức giảm,
                  điều kiện, cửa hàng... hãy dừng đợt rồi tạo đợt mới.
                </span>
              </p>
            }
            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Thông tin</h3>
              <div class="flex flex-col gap-1">
                <label class="ob-label" for="voucher-name">Tên đợt *</label>
                <input
                  pInputText
                  id="voucher-name"
                  autocomplete="off"
                  maxlength="200"
                  placeholder="Ví dụ: Tết 2026 tặng khách thân thiết"
                  [ngModel]="name()"
                  (ngModelChange)="name.set($event)"
                />
                <small class="ob-field-error" role="alert">{{ errors()['name'] }}</small>
              </div>
              <div class="flex flex-col gap-1">
                <label class="ob-label" for="voucher-description">Mô tả</label>
                <textarea
                  pTextarea
                  id="voucher-description"
                  rows="2"
                  [ngModel]="description()"
                  (ngModelChange)="description.set($event)"
                ></textarea>
                <small class="ob-muted">In lên phiếu voucher</small>
                <small class="ob-field-error" role="alert">{{ errors()['description'] }}</small>
              </div>
            </section>

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Mã voucher</h3>
              <label class="ob-label" for="voucher-prefix">Tiền tố của mã</label>
              <input
                pInputText
                id="voucher-prefix"
                autocomplete="off"
                maxlength="12"
                class="uppercase"
                placeholder="Ví dụ: TET26"
                [disabled]="limited() || prefixFrozen()"
                [ngModel]="prefix()"
                (ngModelChange)="prefix.set($event)"
              />
              <small class="ob-muted">Tối đa 6 kí tự; để trống: mã chỉ có phần ngẫu nhiên</small>
              <small
                [class]="prefixBad() ? 'ob-field-error' : 'ob-note'"
                data-testid="voucher-prefix-hint"
                >{{ prefixLine() }}</small
              >
              <small class="ob-field-error" role="alert">{{ errors()['prefix'] }}</small>
            </section>

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Mức giảm</h3>
              <div class="grid gap-3 sm:grid-cols-2">
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-type">Cách giảm</label>
                  <p-select
                    inputId="voucher-type"
                    ariaLabel="Cách giảm"
                    [options]="types"
                    optionLabel="label"
                    optionValue="value"
                    [disabled]="limited()"
                    [ngModel]="type()"
                    (ngModelChange)="setType($event)"
                  />
                  <small class="ob-field-error" role="alert">{{ errors()['discountType'] }}</small>
                </div>
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-discount">Mức giảm *</label>
                  <input
                    pInputText
                    id="voucher-discount"
                    autocomplete="off"
                    inputmode="decimal"
                    [placeholder]="type() === 'PERCENT' ? '10' : '50.000'"
                    [disabled]="limited()"
                    [ngModel]="discount()"
                    (ngModelChange)="discount.set($event)"
                  />
                  <small class="ob-muted">{{
                    type() === 'PERCENT' ? '% tiền hàng được giảm' : 'đồng trên hoá đơn'
                  }}</small>
                  <small class="ob-field-error" role="alert">{{ errors()['discount'] }}</small>
                </div>
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-max">Giảm tối đa</label>
                  <input
                    pInputText
                    id="voucher-max"
                    autocomplete="off"
                    inputmode="numeric"
                    [disabled]="limited() || type() !== 'PERCENT'"
                    [ngModel]="maxDiscount()"
                    (ngModelChange)="maxDiscount.set($event)"
                  />
                  <small class="ob-muted">Chỉ với giảm %; để trống: không giới hạn</small>
                  <small class="ob-field-error" role="alert">{{ errors()['maxDiscount'] }}</small>
                </div>
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-min">Đơn tối thiểu</label>
                  <input
                    pInputText
                    id="voucher-min"
                    autocomplete="off"
                    inputmode="numeric"
                    [disabled]="limited()"
                    [ngModel]="minSubtotal()"
                    (ngModelChange)="minSubtotal.set($event)"
                  />
                  <small class="ob-field-error" role="alert">{{ errors()['minSubtotal'] }}</small>
                </div>
              </div>
            </section>

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Điều kiện</h3>
              <div class="grid gap-3 sm:grid-cols-2">
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-audience">Đối tượng</label>
                  <p-select
                    inputId="voucher-audience"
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
                  <label class="ob-label" for="voucher-rank">Hạng thành viên tối thiểu</label>
                  <p-select
                    inputId="voucher-rank"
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
                  inputId="voucher-combine"
                  [disabled]="limited()"
                  [ngModel]="combine()"
                  (ngModelChange)="combine.set($event)"
                />
                <label for="voucher-combine"
                  >Dùng cùng khuyến mãi hoá đơn (voucher tính sau, trên phần còn lại)</label
                >
              </span>
              <span class="flex items-center gap-2">
                <p-checkbox
                  [binary]="true"
                  inputId="voucher-exclude"
                  [disabled]="limited()"
                  [ngModel]="exclude()"
                  (ngModelChange)="exclude.set($event)"
                />
                <label for="voucher-exclude">Không áp dụng cho hàng đang giảm giá</label>
              </span>
              <span class="flex items-center gap-2">
                <p-checkbox
                  [binary]="true"
                  inputId="voucher-bound"
                  [disabled]="limited()"
                  [ngModel]="bound()"
                  (ngModelChange)="bound.set($event)"
                />
                <label for="voucher-bound"
                  >Mã gắn tên: phát hành cho từng thành viên, chỉ người đó dùng được</label
                >
              </span>
              <p class="ob-note">
                Tắt "Dùng cùng" (mặc định): voucher thay khuyến mãi hoá đơn, hoá đơn dùng mã thì
                không có khuyến mãi hoá đơn.
              </p>
            </section>

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Thời hạn</h3>
              <div class="grid gap-3 sm:grid-cols-3">
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-start">Từ ngày</label>
                  <input
                    pInputText
                    id="voucher-start"
                    type="date"
                    [disabled]="limited()"
                    [ngModel]="start()"
                    (ngModelChange)="start.set($event || null)"
                  />
                  <small class="ob-field-error" role="alert">{{ errors()['startDate'] }}</small>
                </div>
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-end">Đến ngày</label>
                  <input
                    pInputText
                    id="voucher-end"
                    type="date"
                    [ngModel]="end()"
                    (ngModelChange)="end.set($event || null)"
                  />
                  <small class="ob-field-error" role="alert">{{ errors()['endDate'] }}</small>
                </div>
                <div class="flex flex-col gap-1">
                  <label class="ob-label" for="voucher-days">Số ngày dùng</label>
                  <input
                    pInputText
                    id="voucher-days"
                    autocomplete="off"
                    inputmode="numeric"
                    placeholder="Ví dụ: 30"
                    [disabled]="limited()"
                    [ngModel]="validDays()"
                    (ngModelChange)="validDays.set($event)"
                  />
                  <small class="ob-muted">Kể từ ngày phát hành</small>
                  <small class="ob-field-error" role="alert">{{ errors()['validDays'] }}</small>
                </div>
              </div>
              <p class="ob-note">
                Để trống số ngày dùng: mã dùng tới ngày kết thúc của đợt. Có cả hai thì lấy hạn sớm
                hơn.
              </p>
            </section>

            <section class="ob-form-section min-w-0">
              <h3 class="ob-form-section-title">Nơi áp dụng</h3>
              <ob-store-picker
                [stores]="editing()!.stores"
                permission="VOUCHER_MANAGE"
                [value]="stores()"
                [locked]="limited()"
                [error]="errors()['storeIds'] ?? null"
                (changed)="stores.set($event)"
              />
            </section>
          </div>

          <div class="ob-editor-side flex min-w-0 flex-col gap-4">
            <div class="ob-ticket" data-testid="voucher-preview">
              <div class="ob-ticket-head">
                <span class="ob-section-title mb-0">
                  <i class="pi pi-ticket mr-1" aria-hidden="true"></i>Phiếu voucher
                </span>
                <strong class="ob-ticket-code" data-testid="voucher-sample">{{
                  preview().code
                }}</strong>
              </div>
              <div class="ob-ticket-body">
                <strong class="text-base" data-testid="voucher-preview-headline">{{
                  preview().headline
                }}</strong>
                <ul class="ob-muted flex list-disc flex-col gap-1 pl-5 text-sm">
                  @for (line of preview().lines; track $index) {
                    <li>{{ line }}</li>
                  }
                </ul>
              </div>
            </div>
            <p class="ob-note">
              Sau khi lưu nháp: sinh hoặc nhập mã, rồi kích hoạt đợt để phát hành mã cho khách.
            </p>
          </div>
        </div>
        @if (formError(); as message) {
          <p
            class="ob-callout ob-callout-danger mt-4 text-sm whitespace-pre-line"
            role="alert"
            data-testid="voucher-editor-error"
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
          data-testid="voucher-save"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
  styles: `
    .ob-ticket {
      position: relative;
      overflow: hidden;
      border: 1px solid var(--ob-accent-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface);
      box-shadow: var(--ob-shadow-sm);
    }
    .ob-ticket-head {
      display: flex;
      flex-direction: column;
      gap: 0.4rem;
      padding: 1rem 1.25rem;
      background: var(--ob-accent-soft);
    }
    .ob-ticket-code {
      color: var(--ob-accent);
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: var(--ob-text-xl);
      letter-spacing: 0.08em;
      overflow-wrap: anywhere;
    }
    .ob-ticket-body {
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
      padding: 1rem 1.25rem;
      border-top: 2px dashed var(--ob-accent-border);
    }
    @media (min-width: 1024px) {
      .ob-editor-side {
        padding-left: 1.5rem;
        border-left: 1px solid var(--ob-border);
      }
    }
  `,
})
export class VoucherBatchEditor {
  readonly editing = input<VoucherEditing | null>(null);
  readonly saved = output<{ detail: VoucherBatchDetailDto; created: boolean }>();
  readonly cancelled = output<void>();

  private readonly api = inject(VoucherBatchControllerService);
  private readonly access = inject(AccessService);
  private readonly scope = inject(StoreScope);

  protected readonly ranks = CUSTOMER_RANKS;
  protected readonly types = DISCOUNT_TYPES.filter((t) => t.value !== 'FIXED_PRICE');
  protected readonly audiences = [
    { label: 'Mọi khách (kể cả khách lẻ)', value: false },
    { label: 'Chỉ thành viên', value: true },
  ];

  protected readonly name = signal('');
  protected readonly description = signal('');
  protected readonly prefix = signal('');
  protected readonly type = signal<DiscountType>('PRICE');
  protected readonly discount = signal('');
  protected readonly maxDiscount = signal('');
  protected readonly minSubtotal = signal('0');
  protected readonly membersOnly = signal(false);
  protected readonly rank = signal<CustomerRank>('NOTHING');
  protected readonly combine = signal(false);
  protected readonly exclude = signal(false);
  protected readonly bound = signal(false);
  protected readonly start = signal<string | null>(null);
  protected readonly end = signal<string | null>(null);
  protected readonly validDays = signal('');
  protected readonly stores = signal<StoreChoice>({ allStores: true, storeIds: [] });
  protected readonly errors = signal<FieldErrors>({});
  protected readonly formError = signal<string | null>(null);
  protected readonly saving = signal(false);

  private readonly batch = computed<VoucherBatchDto | null>(
    () => this.editing()?.detail?.batch ?? null,
  );
  protected readonly limited = computed(() =>
    isLimited(this.batch(), this.editing()?.detail?.status),
  );
  protected readonly prefixFrozen = computed(
    () => (this.editing()?.detail?.counts?.total ?? 0) > 0,
  );
  protected readonly title = computed(() => {
    const detail = this.editing()?.detail;
    return detail ? 'Sửa đợt ' + detail.batch?.batchId : 'Thêm đợt phát hành voucher';
  });
  protected readonly prefixBad = computed(
    () => !this.prefixFrozen() && prefixProblem(this.prefix()) !== null,
  );
  protected readonly prefixLine = computed(
    () =>
      prefixHint(this.prefix()) +
      (this.prefixFrozen() ? ' (đợt đã có mã, không đổi được tiền tố)' : ''),
  );
  protected readonly preview = computed(() => {
    const e = this.editing();
    if (!e) {
      return { code: '', headline: '', lines: [] as string[] };
    }
    const existing = this.batch();
    const draft: VoucherBatchDto =
      existing && this.limited()
        ? { ...existing, name: this.name(), endDate: this.end() ?? undefined }
        : batchDraft(this.input());
    const choice = this.stores();
    return {
      code: prefixProblem(draft.prefix) === null ? exampleCode(draft.prefix) : '—',
      headline: previewHeadline(draft, choice.allStores, chosenNames(choice, e.stores)),
      lines: previewDetails(draft),
    };
  });

  constructor() {
    effect(() => {
      const e = this.editing();
      if (e) {
        untracked(() => this.fill(e));
      }
    });
  }

  private fill(e: VoucherEditing): void {
    this.errors.set({});
    this.formError.set(null);
    this.saving.set(false);
    const detail = e.detail;
    const b = detail?.batch;
    if (!detail || !b) {
      const today = todayIso();
      this.name.set('');
      this.description.set('');
      this.prefix.set('');
      this.type.set('PRICE');
      this.discount.set('');
      this.maxDiscount.set('');
      this.minSubtotal.set('0');
      this.membersOnly.set(false);
      this.rank.set('NOTHING');
      this.combine.set(false);
      this.exclude.set(false);
      this.bound.set(false);
      this.start.set(today);
      this.end.set(plusDays(today, 30));
      this.validDays.set('');
      this.stores.set(
        defaultChoice(e.stores, (id) => this.access.canAt('VOUCHER_MANAGE', id), this.scope.home()),
      );
      return;
    }
    this.name.set(b.name ?? '');
    this.description.set(detail.description ?? '');
    this.prefix.set(b.prefix ?? '');
    this.type.set(b.discountType ?? 'PRICE');
    this.discount.set(b.discountType === 'PERCENT' ? number(b.discount) : plain(b.discount));
    this.maxDiscount.set(plain(b.maxDiscount));
    this.minSubtotal.set(plain(b.minSubtotal));
    this.membersOnly.set(b.membersOnly);
    this.rank.set(b.minimumRank ?? 'NOTHING');
    this.combine.set(b.combineWithOrderPromotion);
    this.exclude.set(b.excludeDiscountedItems);
    this.bound.set(b.customerBound);
    this.start.set(b.startDate ?? null);
    this.end.set(b.endDate ?? null);
    this.validDays.set(
      b.validDays === null || b.validDays === undefined ? '' : String(b.validDays),
    );
    this.stores.set({
      allStores: detail.allStores,
      storeIds: detail.allStores ? [] : (detail.stores ?? []).map((s) => s.storeId!),
    });
  }

  private input(): VoucherInput {
    const choice = this.stores();
    return {
      name: this.name(),
      description: this.description(),
      prefix: this.prefix(),
      type: this.type(),
      discount: this.discount(),
      maxDiscount: this.type() === 'PERCENT' ? this.maxDiscount() : '',
      minSubtotal: this.minSubtotal(),
      membersOnly: this.membersOnly(),
      minimumRank: this.membersOnly() ? this.rank() : null,
      combineWithOrderPromotion: this.combine(),
      excludeDiscountedItems: this.exclude(),
      customerBound: this.bound(),
      start: this.start(),
      end: this.end(),
      validDays: this.validDays(),
      allStores: choice.allStores,
      storeIds: choice.allStores ? [] : choice.storeIds,
    };
  }

  protected setType(type: DiscountType): void {
    this.type.set(type);
    if (type !== 'PERCENT') {
      this.maxDiscount.set('');
    }
  }

  protected async submit(): Promise<void> {
    const e = this.editing();
    if (!e || this.saving()) {
      return;
    }
    const input = this.input();
    const existing = this.batch();
    const status = e.detail?.status;
    const errors = validateBatch(input, existing, status, this.prefixFrozen(), todayIso());
    this.errors.set(errors);
    this.formError.set(null);
    if (Object.keys(errors).length > 0) {
      return;
    }
    const keepStores = (e.detail?.stores ?? []).map((s) => s.storeId!);
    const request = batchRequest(
      input,
      existing,
      status,
      this.prefixFrozen(),
      e.detail?.allStores ? [] : keepStores,
    );
    const id = existing?.batchId;
    this.saving.set(true);
    try {
      const options = { context: silentErrors() };
      const detail = await firstValueFrom(
        id
          ? this.api.voucherBatchUpdate(id, request, options)
          : this.api.voucherBatchCreate(request, options),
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
