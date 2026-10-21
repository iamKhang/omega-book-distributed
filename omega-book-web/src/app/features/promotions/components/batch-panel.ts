import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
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
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';
import { firstValueFrom } from 'rxjs';

import { VoucherBatchControllerService } from '../../../core/api/endpoints/voucher-batch-controller/voucher-batch-controller.service';
import type {
  VoucherBatchCodesParams,
  VoucherBatchDetailDto,
  VoucherCodeDto,
  VoucherCodeStatus,
  VoucherCodesResult,
  VoucherEventDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { ask } from '../../../shared/utils/ask';
import { labelOf } from '../../../shared/utils/catalog-labels';
import { fileNameOf, saveResponse } from '../../../shared/utils/files';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { normalizeVoucher } from '../../../shared/utils/voucher-codes';
import {
  CODE_SOURCES,
  CODE_STATUSES,
  batchStatusLabel,
  batchTone,
  codeStatusLabel,
  codeTone,
} from '../data/promo-labels';
import {
  codeValidity,
  countsText,
  previewDetails,
  previewHeadline,
  printable,
  progressParts,
  sheetPages,
  validity,
  voucherAudience,
  voucherDiscount,
} from '../data/voucher-text';
import {
  CancelCodesDialog,
  GenerateCodesDialog,
  ImportCodesDialog,
  cancelledText,
  issuedText,
} from './code-dialogs';
import { batchEvent } from '../data/voucher-events';
import { DetailHeader } from '../../../shared/ui/detail-header';
import { EventList } from '../../../shared/ui/event-list';
import { IssuePanel, NO_EXPORT, NO_MANAGE } from './issue-panel';

const CODE_PAGE_SIZE = 100;
const HISTORY_PAGE_SIZE = 20;

/** Dòng nhắc quyền dưới các nút của thẻ Mã. */
export function codeHint(manage: boolean, exportable: boolean): string | null {
  if (manage && exportable) {
    return null;
  }
  if (!manage && !exportable) {
    return `${NO_MANAGE}; xuất, in mã: ${NO_EXPORT.toLocaleLowerCase('vi')}`;
  }
  return !manage
    ? 'Sinh, nhập, huỷ mã: ' + NO_MANAGE.toLocaleLowerCase('vi')
    : 'Xuất Excel, in phiếu: ' + NO_EXPORT.toLocaleLowerCase('vi');
}

/**
 * Chi tiết một đợt voucher (BatchPanel của máy quầy): phần đầu (mức giảm, số mã, tiến độ), thẻ Mã
 * (sinh, nhập, phát hành, huỷ, xuất Excel, in phiếu), thẻ Phát hành, thẻ Điều kiện, thẻ Lịch sử.
 */
@Component({
  selector: 'ob-batch-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    InputTextModule,
    SelectModule,
    TableModule,
    TabsModule,
    TagModule,
    TooltipModule,
    CancelCodesDialog,
    DetailHeader,
    EventList,
    GenerateCodesDialog,
    ImportCodesDialog,
    IssuePanel,
  ],
  template: `
    @let d = detail();
    @let b = d.batch!;
    <div class="ob-detail-body" data-testid="batch-detail">
      <ob-detail-header
        [title]="b.name ?? ''"
        icon="pi-ticket"
        [subtitle]="
          (b.prefix ? 'tiền tố ' + b.prefix : 'không tiền tố') +
          ' · tạo ' +
          date(d.createdAt, 'datetime') +
          ' bởi ' +
          (d.createdByName ?? '')
        "
      >
        <ng-container badges>
          <p-tag
            data-testid="batch-status"
            [value]="statusLabel(d.status)"
            [severity]="statusTone(d.status)"
          />
          @if (b.customerBound) {
            <p-tag value="Mã gắn tên khách" />
          }
          <span class="ob-badge ob-badge-neutral ob-tabular" data-testid="batch-id">{{
            b.batchId
          }}</span>
        </ng-container>
      </ob-detail-header>

      <div class="ob-batch-summary">
        <span class="ob-batch-summary-icon" aria-hidden="true"><i class="pi pi-ticket"></i></span>
        <div class="flex min-w-0 flex-col gap-1">
          <span class="ob-section-title mb-0">Đợt này</span>
          <strong class="text-base" data-testid="batch-summary">{{ headline() }}</strong>
          @if (lines().length > 0) {
            <ul class="ob-batch-lines">
              @for (line of lines(); track $index) {
                <li>{{ line }}</li>
              }
            </ul>
          }
        </div>
      </div>

      <div class="ob-card ob-card-pad flex flex-col gap-4">
        <div class="ob-batch-stats" data-testid="batch-stats">
          <div class="ob-batch-stat ob-batch-stat-lead">
            <span class="ob-batch-stat-label">Mức giảm</span>
            <span class="ob-batch-stat-value ob-accent" data-testid="voucher-discount">{{
              discount()
            }}</span>
          </div>
          <div class="ob-batch-stat">
            <span class="ob-batch-stat-label">Tổng số mã</span>
            <span class="ob-batch-stat-value" data-testid="voucher-total">{{
              count(counts().total)
            }}</span>
          </div>
          <div class="ob-batch-stat">
            <span class="ob-batch-stat-label">
              <span class="ob-voucher-dot ob-voucher-unissued" aria-hidden="true"></span>
              Chưa phát hành
            </span>
            <span class="ob-batch-stat-value" data-testid="voucher-unissued">{{
              count(counts().unissued)
            }}</span>
          </div>
          <div class="ob-batch-stat">
            <span class="ob-batch-stat-label">
              <span class="ob-voucher-dot ob-voucher-issued" aria-hidden="true"></span>
              Đã phát hành
            </span>
            <span class="ob-batch-stat-value" data-testid="voucher-issued">{{
              count(counts().issued)
            }}</span>
          </div>
          <div class="ob-batch-stat">
            <span class="ob-batch-stat-label">
              <span class="ob-voucher-dot ob-voucher-used" aria-hidden="true"></span>
              Đã dùng
            </span>
            <span class="ob-batch-stat-value" data-testid="voucher-used">{{
              count(counts().used)
            }}</span>
          </div>
        </div>
        <div class="flex flex-col gap-2">
          <div
            class="ob-voucher-bar"
            role="img"
            [attr.aria-label]="countsLine()"
            data-testid="voucher-progress"
          >
            @for (part of bar(); track part.key) {
              <span
                [class]="'ob-voucher-seg ob-voucher-' + part.key"
                [style.width.%]="part.percent"
              ></span>
            }
          </div>
          <div class="ob-muted flex flex-wrap gap-x-4 gap-y-1 text-xs">
            @for (part of parts(); track part.key) {
              <span class="flex items-center gap-1.5">
                <span [class]="'ob-voucher-dot ob-voucher-' + part.key" aria-hidden="true"></span>
                {{ part.label }} <span class="ob-tabular">{{ count(part.count) }}</span>
              </span>
            }
          </div>
        </div>
      </div>
      @if (d.stoppedAt) {
        <p class="ob-callout ob-callout-warn text-sm" data-testid="batch-stopped">
          <i class="pi pi-times-circle ob-danger" aria-hidden="true"></i>
          <span
            >Đã dừng lúc {{ date(d.stoppedAt, 'datetime') }} bởi {{ d.stoppedByName
            }}{{ d.stopReason ? '. Lí do: ' + d.stopReason : '' }}</span
          >
        </p>
      }

      <p-tabs [value]="tab()" (valueChange)="tab.set($any($event))">
        <p-tablist>
          <p-tab value="codes" data-testid="tab-codes">Mã</p-tab>
          <p-tab value="issue" data-testid="tab-issue">Phát hành</p-tab>
          <p-tab value="terms" data-testid="tab-terms">{{
            (d.warnings ?? []).length > 0
              ? 'Điều kiện (' + (d.warnings ?? []).length + ')'
              : 'Điều kiện'
          }}</p-tab>
          <p-tab value="history" data-testid="tab-history">Lịch sử</p-tab>
        </p-tablist>
        <p-tabpanels>
          <p-tabpanel value="codes">
            <div class="flex flex-col gap-3">
              <div class="ob-batch-toolbar">
                <span pTooltip="Sinh mã ngẫu nhiên (tối đa 10.000 mã mỗi lần)">
                  <p-button
                    label="Sinh mã"
                    icon="pi pi-plus"
                    size="small"
                    data-testid="codes-generate"
                    [disabled]="busy() || !addCodes()"
                    (onClick)="generating.set(true)"
                  />
                </span>
                <span pTooltip="Tải file Excel mẫu hoặc nhập danh sách mã của đối tác">
                  <p-button
                    label="Nhập mã"
                    icon="pi pi-upload"
                    size="small"
                    severity="secondary"
                    [outlined]="true"
                    data-testid="codes-import"
                    [disabled]="busy() || !addCodes()"
                    (onClick)="importing.set(true)"
                  />
                </span>
                <span pTooltip="Phát hành các mã đang chọn hoặc một khoảng mã (thẻ Phát hành)">
                  <p-button
                    label="Phát hành…"
                    icon="pi pi-send"
                    size="small"
                    severity="secondary"
                    [outlined]="true"
                    data-testid="codes-issue"
                    [disabled]="busy() || !d.manageable || d.status !== 'ACTIVE'"
                    (onClick)="openIssue()"
                  />
                </span>
                <p-button
                  label="Huỷ mã"
                  icon="pi pi-times"
                  size="small"
                  severity="danger"
                  [outlined]="true"
                  data-testid="codes-cancel"
                  [disabled]="busy() || !d.manageable"
                  (onClick)="cancelling.set(true)"
                />
                <span class="grow"></span>
                <p-button
                  label="Xuất Excel"
                  icon="pi pi-file-excel"
                  size="small"
                  severity="secondary"
                  [outlined]="true"
                  data-testid="codes-export"
                  [disabled]="busy() || !d.exportable"
                  [loading]="exporting()"
                  (onClick)="exportExcel()"
                />
                <span
                  pTooltip="In phiếu A4 có mã vạch: các mã đang chọn, hoặc mọi mã chưa dùng của đợt"
                >
                  <p-button
                    label="In phiếu"
                    icon="pi pi-print"
                    size="small"
                    severity="secondary"
                    [outlined]="true"
                    data-testid="codes-print"
                    [disabled]="busy() || !d.exportable"
                    [loading]="printing()"
                    (onClick)="print()"
                  />
                </span>
              </div>
              @if (hint(); as text) {
                <p class="ob-callout text-sm" data-testid="codes-hint">
                  <i class="pi pi-info-circle" aria-hidden="true"></i><span>{{ text }}</span>
                </p>
              }
              <div class="flex flex-wrap items-center gap-2">
                <p-select
                  inputId="codes-status"
                  ariaLabel="Trạng thái mã"
                  [options]="codeStatusOptions"
                  optionLabel="label"
                  optionValue="value"
                  [ngModel]="codes.filters().status"
                  (ngModelChange)="setStatus($event)"
                />
                <input
                  pInputText
                  type="search"
                  id="codes-search"
                  aria-label="Tìm mã"
                  placeholder="Một phần của mã rồi Enter"
                  autocomplete="off"
                  [ngModel]="search()"
                  (ngModelChange)="search.set($event)"
                  (keydown.enter)="searchCodes()"
                />
                <span class="grow"></span>
                <span class="ob-muted text-sm" data-testid="codes-page">{{ pageText() }}</span>
                <p-button
                  icon="pi pi-chevron-left"
                  severity="secondary"
                  [text]="true"
                  ariaLabel="Trang trước"
                  [disabled]="!codes.hasPrevious()"
                  (onClick)="codes.previous(); clearSelection()"
                />
                <p-button
                  icon="pi pi-chevron-right"
                  severity="secondary"
                  [text]="true"
                  ariaLabel="Trang sau"
                  [disabled]="!codes.hasNext()"
                  (onClick)="codes.next(); clearSelection()"
                />
              </div>
              @if (codes.error(); as error) {
                <p class="ob-callout ob-callout-danger text-sm" role="alert">
                  <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
                  <span>Không tải được danh sách mã: {{ error }}</span>
                </p>
              }
              <p-table
                [value]="codes.items()"
                dataKey="codeId"
                size="small"
                styleClass="ob-batch-codes"
                [scrollable]="true"
                scrollHeight="24rem"
                [loading]="codes.loading()"
              >
                <ng-template #header>
                  <tr>
                    <th class="w-8">
                      <input
                        type="checkbox"
                        aria-label="Chọn mọi mã của trang"
                        [checked]="allSelected()"
                        [disabled]="codes.items().length === 0"
                        (change)="selectAll($any($event.target).checked)"
                      />
                    </th>
                    <th>Mã</th>
                    <th>Trạng thái</th>
                    <th>Nguồn</th>
                    <th>Hạn dùng</th>
                    <th>Khách hàng</th>
                    <th>Phát hành lúc</th>
                    <th>Người phát hành</th>
                    <th>Ghi chú</th>
                    <th>Dùng lúc</th>
                    <th>Hoá đơn</th>
                    <th>Cửa hàng dùng</th>
                    <th>Huỷ lúc</th>
                    <th>Lí do huỷ</th>
                  </tr>
                </ng-template>
                <ng-template #body let-c>
                  <tr
                    [attr.data-testid]="'code-row-' + c.codeId"
                    [class.ob-line-selected]="isSelected(c)"
                  >
                    <td>
                      <input
                        type="checkbox"
                        [attr.aria-label]="'Chọn mã ' + c.code"
                        [checked]="isSelected(c)"
                        (change)="toggle(c)"
                      />
                    </td>
                    <td class="ob-code whitespace-nowrap" data-testid="code-value">
                      {{ c.code }}
                    </td>
                    <td>
                      <p-tag [value]="codeStatusLabel(c.status)" [severity]="codeTone(c.status)" />
                    </td>
                    <td class="whitespace-nowrap">{{ sourceLabel(c.source) }}</td>
                    <td class="whitespace-nowrap">{{ codeValidity(c) }}</td>
                    <td>{{ c.customerId ? c.customerId + ' - ' + (c.customerName ?? '') : '' }}</td>
                    <td class="whitespace-nowrap">{{ date(c.issuedAt, 'datetime') }}</td>
                    <td>{{ c.issuedByName }}</td>
                    <td>{{ c.issueNote }}</td>
                    <td class="whitespace-nowrap">{{ date(c.usedAt, 'datetime') }}</td>
                    <td class="whitespace-nowrap">{{ c.usedOrderId }}</td>
                    <td>{{ c.usedStoreName }}</td>
                    <td class="whitespace-nowrap">{{ date(c.cancelledAt, 'datetime') }}</td>
                    <td>{{ c.cancelReason }}</td>
                  </tr>
                </ng-template>
                <ng-template #emptymessage>
                  <tr>
                    <td colspan="14" class="ob-muted py-6 text-center">
                      <i class="pi pi-ticket mr-2" aria-hidden="true"></i>Chưa có mã nào
                    </td>
                  </tr>
                </ng-template>
              </p-table>
            </div>
          </p-tabpanel>
          <p-tabpanel value="issue">
            <ob-issue-panel
              [detail]="d"
              [selected]="selectedCodes()"
              [busy]="busy()"
              [prefill]="prefill()"
              (issued)="issued($event)"
            />
          </p-tabpanel>
          <p-tabpanel value="terms">
            <div class="flex flex-col gap-4" data-testid="batch-terms">
              <section>
                <h4 class="ob-section-title">Điều kiện in trên phiếu</h4>
                <ol class="ob-batch-terms">
                  @for (line of d.terms ?? []; track $index) {
                    <li>{{ line }}</li>
                  }
                </ol>
              </section>
              @if ((d.warnings ?? []).length > 0) {
                <section>
                  <h4 class="ob-section-title">Cảnh báo (không chặn)</h4>
                  <div class="flex flex-col gap-2">
                    @for (warning of d.warnings ?? []; track $index) {
                      <p class="ob-callout ob-callout-warn text-sm">
                        <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
                        <span>{{ warning.message }}</span>
                      </p>
                    }
                  </div>
                </section>
              }
              <section>
                <h4 class="ob-section-title">Thông tin</h4>
                <dl class="ob-detail-grid">
                  <div>
                    <dt>Đơn tối thiểu</dt>
                    <dd>{{ money(b.minSubtotal) }}</dd>
                  </div>
                  <div>
                    <dt>Đối tượng</dt>
                    <dd>{{ audience(b) }}</dd>
                  </div>
                  <div>
                    <dt>Hạn dùng</dt>
                    <dd>{{ validity(b) }}</dd>
                  </div>
                  <div>
                    <dt>Áp dụng tại</dt>
                    <dd>{{ where() }}</dd>
                  </div>
                  <div>
                    <dt>Khuyến mãi hoá đơn</dt>
                    <dd>
                      {{
                        b.combineWithOrderPromotion
                          ? 'Dùng cùng (voucher tính sau)'
                          : 'Không dùng cùng (voucher thay khuyến mãi hoá đơn)'
                      }}
                    </dd>
                  </div>
                  <div>
                    <dt>Hàng đang giảm giá</dt>
                    <dd>
                      {{ b.excludeDiscountedItems ? 'Không được giảm thêm' : 'Vẫn được giảm' }}
                    </dd>
                  </div>
                  <div>
                    <dt>Tiền tố</dt>
                    <dd>{{ b.prefix || '(không có)' }}</dd>
                  </div>
                  <div>
                    <dt>Số mã</dt>
                    <dd>{{ countsLine() }}</dd>
                  </div>
                  <div class="ob-wide">
                    <dt>Mô tả</dt>
                    <dd>{{ d.description || '—' }}</dd>
                  </div>
                </dl>
              </section>
            </div>
          </p-tabpanel>
          <p-tabpanel value="history">
            <div class="flex flex-col gap-3">
              <div class="flex flex-wrap items-center gap-2">
                <p class="ob-note grow">Thao tác trên đợt; lịch sử từng mã xem bằng "Tra mã"</p>
                <span class="ob-muted text-sm">{{ historyPage() }}</span>
                <p-button
                  icon="pi pi-chevron-left"
                  severity="secondary"
                  [text]="true"
                  ariaLabel="Trang trước"
                  [disabled]="!events.hasPrevious()"
                  (onClick)="events.previous()"
                />
                <p-button
                  icon="pi pi-chevron-right"
                  severity="secondary"
                  [text]="true"
                  ariaLabel="Trang sau"
                  [disabled]="!events.hasNext()"
                  (onClick)="events.next()"
                />
              </div>
              @if (events.error(); as error) {
                <p class="ob-callout ob-callout-danger text-sm" role="alert">
                  <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
                  <span>Không tải được lịch sử đợt: {{ error }}</span>
                </p>
              }
              <ob-event-list [events]="history()" testId="voucher-events" />
            </div>
          </p-tabpanel>
        </p-tabpanels>
      </p-tabs>
    </div>

    <ob-generate-codes-dialog
      [batch]="generating() ? d : null"
      (done)="generated($event)"
      (cancelled)="generating.set(false)"
    />
    <ob-import-codes-dialog
      [batch]="importing() ? d : null"
      (done)="imported($event)"
      (cancelled)="importing.set(false)"
    />
    <ob-cancel-codes-dialog
      [batch]="cancelling() ? d : null"
      [selected]="selectedCodes()"
      (done)="cancelledCodes($event)"
      (cancelled)="cancelling.set(false)"
    />
  `,
  styles: `
    .ob-batch-summary {
      display: flex;
      gap: 0.875rem;
      padding: 1rem 1.125rem;
      border: 1px solid var(--ob-accent-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-accent-softer);
    }
    .ob-batch-summary-icon {
      display: inline-grid;
      flex: none;
      place-items: center;
      width: 2.25rem;
      height: 2.25rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-accent-soft);
      color: var(--ob-accent);
    }
    .ob-batch-lines {
      display: flex;
      flex-direction: column;
      gap: 0.2rem;
      margin: 0.25rem 0 0;
      padding-left: 1.1rem;
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-sm);
      list-style: disc;
    }
    .ob-batch-stats {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(8.5rem, 1fr));
      gap: 1rem;
    }
    .ob-batch-stat {
      display: flex;
      flex-direction: column;
      gap: 0.2rem;
      min-width: 0;
    }
    .ob-batch-stat + .ob-batch-stat {
      padding-left: 1rem;
      border-left: 1px solid var(--ob-border);
    }
    .ob-batch-stat-label {
      display: flex;
      align-items: center;
      gap: 0.4rem;
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-xs);
    }
    .ob-batch-stat-value {
      font-size: var(--ob-text-xl);
      font-weight: 700;
      font-variant-numeric: tabular-nums;
      line-height: 1.2;
    }
    .ob-batch-toolbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.5rem;
      padding: 0.625rem 0.75rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface-muted);
    }
    .ob-code {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: var(--ob-text-sm);
      font-weight: 500;
      letter-spacing: 0.02em;
    }
    .ob-batch-terms {
      display: flex;
      flex-direction: column;
      gap: 0.4rem;
      margin: 0;
      padding-left: 1.25rem;
      font-size: var(--ob-text-sm);
      list-style: decimal;
    }
  `,
})
export class BatchPanel {
  readonly detail = input.required<VoucherBatchDetailDto>();
  /** Đợt đổi (sinh, nhập, phát hành, huỷ mã): trang đọc lại đợt và danh sách. */
  readonly changed = output<string>();

  private readonly api = inject(VoucherBatchControllerService);
  private readonly notifier = inject(Notifier);
  private readonly printer = inject(PdfPrinter);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly date = formatDate;
  protected readonly count = formatNumber;
  protected readonly money = formatMoney;
  protected readonly statusLabel = batchStatusLabel;
  protected readonly statusTone = batchTone;
  protected readonly codeStatusLabel = codeStatusLabel;
  protected readonly codeTone = codeTone;
  protected readonly codeValidity = codeValidity;
  protected readonly validity = validity;
  protected readonly audience = voucherAudience;
  protected readonly sourceLabel = (s: VoucherCodeDto['source']) => labelOf(CODE_SOURCES, s);
  protected readonly codeStatusOptions = [
    { label: 'Mọi trạng thái', value: null },
    ...CODE_STATUSES.map((s) => ({ label: s.label, value: s.value })),
  ];

  protected readonly tab = signal<'codes' | 'issue' | 'terms' | 'history'>('codes');
  protected readonly search = signal('');
  protected readonly selected = signal<ReadonlyMap<number, VoucherCodeDto>>(new Map());
  protected readonly prefill = signal(0);
  protected readonly generating = signal(false);
  protected readonly importing = signal(false);
  protected readonly cancelling = signal(false);
  protected readonly exporting = signal(false);
  protected readonly printing = signal(false);
  protected readonly busy = computed(() => this.exporting() || this.printing());

  private batchId: string | null = null;

  readonly codes = new PagedList<VoucherCodeDto, { status: VoucherCodeStatus | null }>(
    async (query, page, size) => {
      const params: VoucherBatchCodesParams = { page, size };
      if (query.filters.status) params.status = query.filters.status;
      if (query.text) params.q = normalizeVoucher(query.text);
      return toPage(
        await firstValueFrom(
          this.api.voucherBatchCodes(this.batchId!, params, { context: silentErrors() }),
        ),
      );
    },
    { status: null },
    CODE_PAGE_SIZE,
  );
  readonly events = new PagedList<VoucherEventDto, object>(
    async (_query, page, size) =>
      toPage(
        await firstValueFrom(
          this.api.voucherBatchEvents(this.batchId!, { page, size }, { context: silentErrors() }),
        ),
      ),
    {},
    HISTORY_PAGE_SIZE,
  );

  protected readonly counts = computed(
    () =>
      this.detail().counts ?? {
        total: 0,
        unissued: 0,
        issued: 0,
        used: 0,
        expired: 0,
        cancelled: 0,
      },
  );
  protected readonly storeNames = computed(() =>
    (this.detail().stores ?? []).map((s) => s.name ?? s.storeId ?? ''),
  );
  protected readonly headline = computed(() =>
    previewHeadline(this.detail().batch!, this.detail().allStores, this.storeNames()),
  );
  protected readonly lines = computed(() => previewDetails(this.detail().batch!));
  protected readonly discount = computed(() => voucherDiscount(this.detail().batch!));
  protected readonly where = computed(() =>
    this.detail().allStores ? 'Toàn chuỗi' : this.storeNames().join(', '),
  );
  protected readonly countsLine = computed(() => countsText(this.detail().counts));
  protected readonly parts = computed(() => progressParts(this.detail().counts));
  protected readonly bar = computed(() => this.parts().filter((p) => p.key !== 'unissued'));
  protected readonly addCodes = computed(() => {
    const d = this.detail();
    return d.manageable && (d.status === 'DRAFT' || d.status === 'ACTIVE');
  });
  protected readonly hint = computed(() =>
    codeHint(this.detail().manageable, this.detail().exportable),
  );
  protected readonly selectedCodes = computed(() => [...this.selected().values()]);
  protected readonly allSelected = computed(() => {
    const items = this.codes.items();
    return items.length > 0 && items.every((c) => this.selected().has(c.codeId));
  });
  protected readonly pageText = computed(() => {
    const r = this.codes.result();
    if (!r || r.totalPages === 0) {
      return '0 mã';
    }
    return `Trang ${r.page + 1}/${r.totalPages} · ${formatNumber(r.totalElements)} mã`;
  });
  protected readonly historyPage = computed(() => {
    const r = this.events.result();
    return !r || r.totalPages === 0 ? '' : `Trang ${r.page + 1}/${r.totalPages}`;
  });
  protected readonly history = computed(() => this.events.items().map(batchEvent));

  constructor() {
    // Đợt vừa được máy chủ trả về: tải lại mã và lịch sử (giữ bộ lọc, trang, thẻ đang xem)
    effect(() => {
      const d = this.detail();
      untracked(() => {
        const id = d.batch?.batchId ?? null;
        const same = id === this.batchId;
        this.batchId = id;
        if (!id) {
          return;
        }
        if (same) {
          void this.codes.reload();
          void this.events.reload();
        } else {
          this.tab.set('codes');
          this.search.set('');
          this.selected.set(new Map());
          this.codes.text.set('');
          void this.codes.setFilters({ status: null });
          void this.events.searchNow();
        }
      });
    });
    inject(DestroyRef).onDestroy(() => {
      this.codes.dispose();
      this.events.dispose();
    });
  }

  protected setStatus(status: VoucherCodeStatus | null): void {
    this.clearSelection();
    void this.codes.setFilters({ status });
  }

  protected searchCodes(): void {
    this.clearSelection();
    void this.codes.searchFor(this.search().trim());
  }

  protected isSelected(code: VoucherCodeDto): boolean {
    return this.selected().has(code.codeId);
  }

  protected toggle(code: VoucherCodeDto): void {
    const next = new Map(this.selected());
    if (next.has(code.codeId)) {
      next.delete(code.codeId);
    } else {
      next.set(code.codeId, code);
    }
    this.selected.set(next);
  }

  protected selectAll(checked: boolean): void {
    const next = new Map<number, VoucherCodeDto>();
    if (checked) {
      for (const code of this.codes.items()) {
        next.set(code.codeId, code);
      }
    }
    this.selected.set(next);
  }

  protected clearSelection(): void {
    this.selected.set(new Map());
  }

  protected openIssue(): void {
    this.prefill.update((n) => n + 1);
    this.tab.set('issue');
  }

  private done(message: string): void {
    this.notifier.success(message);
    this.clearSelection();
    this.changed.emit(this.batchId!);
  }

  protected generated(result: VoucherCodesResult): void {
    this.generating.set(false);
    this.done(`Đã sinh ${formatNumber(result.affected)} mã cho đợt ${this.batchId}`);
  }

  protected imported(result: VoucherCodesResult): void {
    this.importing.set(false);
    this.done(`Đã nhập ${formatNumber(result.affected)} mã vào đợt ${this.batchId}`);
  }

  protected cancelledCodes(result: VoucherCodesResult): void {
    this.cancelling.set(false);
    this.done(cancelledText(result));
  }

  protected issued(result: VoucherCodesResult): void {
    this.done(issuedText(result));
  }

  /** Danh sách mã đầy đủ ra Excel (máy chủ dựng file, cùng mẫu với máy quầy). */
  protected async exportExcel(): Promise<void> {
    const id = this.batchId;
    if (!id || this.busy()) {
      return;
    }
    this.exporting.set(true);
    try {
      const response = await this.printer.fetch(
        `/api/voucher-batches/${encodeURIComponent(id)}/codes/export/xlsx`,
      );
      const fallback = `Voucher_${id}.xlsx`;
      saveResponse(response, fallback);
      const file = fileNameOf(response.headers.get('Content-Disposition'), fallback);
      this.notifier.success(`Đã xuất ${formatNumber(this.counts().total)} mã ra ${file}`);
      void this.events.reload();
    } catch (error) {
      if (!(error instanceof HttpErrorResponse)) {
        this.notifier.error('Không xuất được danh sách mã', describe(toProblem(error)));
      }
    } finally {
      this.exporting.set(false);
    }
  }

  /** In phiếu A4 (8 phiếu một trang): các mã đang chọn còn dùng được, hoặc mọi mã chưa dùng. */
  protected async print(): Promise<void> {
    const id = this.batchId;
    if (!id || this.busy()) {
      return;
    }
    const selectedIds = new Set(this.selected().keys());
    this.printing.set(true);
    try {
      let codes: VoucherCodeDto[];
      try {
        codes =
          (await firstValueFrom(this.api.voucherBatchExport(id, { context: silentErrors() })))
            .codes ?? [];
      } catch (error) {
        this.notifier.error('Không tải được danh sách mã', toProblem(error).message);
        return;
      }
      const chosen = printable(codes, selectedIds);
      if (chosen.length === 0) {
        this.notifier.info(
          selectedIds.size === 0
            ? 'Đợt không có mã chưa dùng để in'
            : 'Các mã đang chọn đã dùng, hết hạn hoặc đã huỷ',
        );
        return;
      }
      const scope = selectedIds.size === 0 ? 'mọi mã chưa dùng của đợt' : 'các mã đang chọn';
      const yes = await ask(this.confirmation, {
        header: 'In phiếu voucher',
        message: `In ${formatNumber(chosen.length)} phiếu (${scope}), ${sheetPages(chosen.length)} trang A4?`,
        acceptLabel: 'In phiếu',
      });
      if (!yes) {
        return;
      }
      await this.printer.print(`/api/voucher-batches/${encodeURIComponent(id)}/codes/sheet`, {
        codeIds: selectedIds.size === 0 ? [] : chosen.map((c) => c.codeId),
      });
      this.notifier.success(`Đã tạo ${formatNumber(chosen.length)} phiếu voucher để in`);
      void this.events.reload();
    } catch (error) {
      if (!(error instanceof HttpErrorResponse)) {
        this.notifier.error('Không tạo được file phiếu', describe(toProblem(error)));
      }
    } finally {
      this.printing.set(false);
    }
  }
}
