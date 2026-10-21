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
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { firstValueFrom } from 'rxjs';

import { VoucherCodeControllerService } from '../../../core/api/endpoints/voucher-code-controller/voucher-code-controller.service';
import type { VoucherEntryLockDto, VoucherLookupDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { ask } from '../../../shared/utils/ask';
import { labelOf } from '../../../shared/utils/catalog-labels';
import { normalizeVoucher } from '../../../shared/utils/voucher-codes';
import {
  CODE_SOURCES,
  batchStatusLabel,
  batchTone,
  codeStatusLabel,
  codeTone,
} from '../data/promo-labels';
import { lookupEvents } from '../data/voucher-events';
import { lookupProblem } from '../data/voucher-rules';
import { codeValidity, lastAttempt, voucherHeadline } from '../data/voucher-text';
import { EventList } from '../../../shared/ui/event-list';

/** Tra một mã voucher: trạng thái, đợt, khách, dòng thời gian phát hành, dùng, khôi phục. */
@Component({
  selector: 'ob-voucher-lookup-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, TagModule, EventList],
  template: `
    <p-dialog
      header="Tra mã voucher"
      [visible]="visible()"
      (visibleChange)="$event ? null : closed.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(42rem, 95vw)' }"
    >
      <div class="flex flex-col gap-3" data-testid="lookup-dialog">
        <form class="flex gap-2" (submit)="$event.preventDefault(); lookup()">
          <label class="sr-only" for="lookup-code">Mã voucher</label>
          <input
            pInputText
            id="lookup-code"
            class="ob-lookup-input grow"
            autocomplete="off"
            placeholder="Nhập hoặc quét mã voucher"
            [ngModel]="text()"
            name="code"
            (ngModelChange)="text.set($event)"
          />
          <p-button type="submit" label="Tra" icon="pi pi-search" [loading]="loading()" />
        </form>
        @if (error(); as message) {
          <p class="ob-callout ob-callout-danger text-sm" role="alert">
            <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
            <span data-testid="lookup-error">{{ message }}</span>
          </p>
        }
        @if (found(); as f) {
          <div class="ob-lookup-ticket" data-testid="lookup-result">
            <div class="flex flex-wrap gap-2">
              <p-tag
                data-testid="lookup-status"
                [value]="codeStatusLabel(f.code?.status)"
                [severity]="codeTone(f.code?.status)"
              />
              <p-tag
                [value]="'Đợt ' + batchStatusLabel(f.batch?.status).toLocaleLowerCase('vi')"
                [severity]="batchTone(f.batch?.status)"
              />
            </div>
            <strong class="ob-lookup-code" data-testid="lookup-code-value">{{
              f.code?.code
            }}</strong>
            <span class="ob-muted text-sm">{{ headline() }}</span>
          </div>
          <section>
            <h4 class="ob-section-title">Thông tin</h4>
            <dl class="ob-detail-grid">
              <div>
                <dt>Đợt</dt>
                <dd>{{ f.batch?.batch?.batchId }} - {{ f.batch?.batch?.name }}</dd>
              </div>
              <div>
                <dt>Hạn dùng của mã</dt>
                <dd>{{ f.code ? validity(f.code) : '' }}</dd>
              </div>
              <div>
                <dt>Khách hàng</dt>
                <dd>
                  {{
                    f.code?.customerId
                      ? f.code?.customerId + ' - ' + (f.code?.customerName ?? '')
                      : 'Vô danh'
                  }}
                </dd>
              </div>
              <div>
                <dt>Nguồn</dt>
                <dd>{{ source(f) }}</dd>
              </div>
              <div>
                <dt>Phát hành</dt>
                <dd>
                  {{
                    f.code?.issuedAt
                      ? date(f.code?.issuedAt, 'datetime') + ' bởi ' + (f.code?.issuedByName ?? '')
                      : ''
                  }}
                </dd>
              </div>
              <div>
                <dt>Huỷ</dt>
                <dd>
                  {{
                    f.code?.cancelledAt
                      ? date(f.code?.cancelledAt, 'datetime') +
                        ' bởi ' +
                        (f.code?.cancelledByName ?? '')
                      : ''
                  }}
                </dd>
              </div>
              <div class="ob-wide">
                <dt>Lí do huỷ</dt>
                <dd>{{ f.code?.cancelReason }}</dd>
              </div>
            </dl>
          </section>
          @if (f.code?.masked) {
            <p class="ob-callout text-sm">
              <i class="pi pi-eye-slash" aria-hidden="true"></i>
              <span>Mã bị che vì bạn không có quyền xem toàn bộ mã.</span>
            </p>
          }
          <section>
            <h4 class="ob-section-title">Dòng thời gian</h4>
            <ob-event-list [events]="events()" testId="lookup-history" />
          </section>
        } @else if (!error()) {
          <div class="ob-state ob-state-sm">
            <span class="ob-state-icon" aria-hidden="true"><i class="pi pi-qrcode"></i></span>
            <p class="ob-state-detail">
              Mã in trên phiếu, có hoặc không có dấu gạch. Mã sinh tự động có kí tự kiểm tra ở cuối
              nên gõ nhầm một kí tự sẽ được báo ngay.
            </p>
          </div>
        }
      </div>
      <ng-template #footer>
        <p-button label="Đóng" severity="secondary" [text]="true" (onClick)="closed.emit()" />
      </ng-template>
    </p-dialog>
  `,
  styles: `
    .ob-lookup-input,
    .ob-lookup-code {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      letter-spacing: 0.04em;
    }
    .ob-lookup-ticket {
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
      padding: 1rem 1.25rem;
      border: 1px solid var(--ob-accent-border);
      border-left: 4px solid var(--ob-accent);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-accent-softer);
    }
    .ob-lookup-code {
      color: var(--ob-text-primary);
      font-size: var(--ob-text-2xl);
      font-weight: 700;
      overflow-wrap: anywhere;
    }
  `,
})
export class VoucherLookupDialog {
  readonly visible = input(false);
  readonly closed = output<void>();

  private readonly api = inject(VoucherCodeControllerService);

  protected readonly date = formatDate;
  protected readonly validity = codeValidity;
  protected readonly codeStatusLabel = codeStatusLabel;
  protected readonly codeTone = codeTone;
  protected readonly batchStatusLabel = batchStatusLabel;
  protected readonly batchTone = batchTone;

  protected readonly text = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly loading = signal(false);
  protected readonly found = signal<VoucherLookupDto | null>(null);
  private request = 0;

  protected readonly headline = computed(() => {
    const b = this.found()?.batch?.batch;
    if (!b) {
      return '';
    }
    return (
      voucherHeadline(b) +
      (b.minSubtotal > 0 ? ' cho đơn từ ' + formatMoney(b.minSubtotal) : ' cho mọi đơn')
    );
  });
  protected readonly events = computed(() => {
    const f = this.found();
    return f ? lookupEvents(f) : [];
  });

  constructor() {
    effect(() => {
      if (this.visible()) {
        untracked(() => {
          this.request++;
          this.text.set('');
          this.error.set(null);
          this.found.set(null);
          this.loading.set(false);
          setTimeout(() => document.getElementById('lookup-code')?.focus());
        });
      }
    });
  }

  protected source(f: VoucherLookupDto): string {
    return labelOf(CODE_SOURCES, f.code?.source);
  }

  protected async lookup(): Promise<void> {
    const text = this.text().trim();
    const problem = lookupProblem(text);
    if (problem) {
      this.error.set(problem);
      return;
    }
    this.error.set(null);
    const current = ++this.request;
    this.loading.set(true);
    try {
      const found = await firstValueFrom(
        this.api.voucherCodeLookup(normalizeVoucher(text), { context: silentErrors() }),
      );
      if (current === this.request) {
        this.found.set(found);
      }
    } catch (error) {
      if (current === this.request) {
        this.found.set(null);
        this.error.set(describe(toProblem(error)));
      }
    } finally {
      if (current === this.request) {
        this.loading.set(false);
      }
    }
  }
}

/** Mở khoá ô nhập voucher cho thu ngân nhập sai nhiều lần (UnlockDialog của máy quầy). */
@Component({
  selector: 'ob-voucher-unlock-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, TableModule],
  template: `
    <p-dialog
      header="Mở khoá nhập voucher"
      [visible]="visible()"
      (visibleChange)="$event ? null : closed.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(60rem, 98vw)' }"
    >
      <div class="flex flex-col gap-3" data-testid="unlock-dialog">
        <p class="ob-callout text-sm">
          <i class="pi pi-info-circle" aria-hidden="true"></i>
          <span>
            Thu ngân nhập sai mã voucher nhiều lần (mặc định 5 lần trong 10 phút) bị khoá ô voucher.
            Chọn nhân viên rồi bấm "Mở khoá" để xoá các lần nhập sai đang tính.
          </span>
        </p>
        <p-table
          [value]="locks()"
          dataKey="employeeId"
          selectionMode="single"
          [selection]="chosen()"
          (selectionChange)="chosen.set($event)"
          styleClass="text-sm"
          [scrollable]="true"
          scrollHeight="22rem"
          [loading]="loading()"
        >
          <ng-template #header>
            <tr>
              <th>Mã nhân viên</th>
              <th>Nhân viên</th>
              <th>Cửa hàng</th>
              <th class="text-right">Số lần sai</th>
              <th>Đang khoá</th>
              <th>Tự mở lúc</th>
              <th>Lần sai gần nhất</th>
            </tr>
          </ng-template>
          <ng-template #body let-lock>
            <tr [pSelectableRow]="lock" [attr.data-testid]="'lock-row-' + lock.employeeId">
              <td class="whitespace-nowrap">{{ lock.employeeId }}</td>
              <td>{{ lock.employeeName }}</td>
              <td class="whitespace-nowrap">{{ lock.storeId }}</td>
              <td class="text-right">{{ lock.failedAttempts }}</td>
              <td>{{ lock.locked ? 'Có' : 'Không' }}</td>
              <td class="whitespace-nowrap">{{ date(lock.lockedUntil, 'datetime') }}</td>
              <td>{{ last(lock) }}</td>
            </tr>
          </ng-template>
        </p-table>
        <span class="ob-muted text-sm" data-testid="unlock-status">{{ status() }}</span>
      </div>
      <ng-template #footer>
        <p-button label="Đóng" severity="secondary" [text]="true" (onClick)="closed.emit()" />
        <p-button
          label="Tải lại"
          icon="pi pi-refresh"
          severity="secondary"
          [outlined]="true"
          [disabled]="loading()"
          (onClick)="load()"
        />
        <p-button
          label="Mở khoá"
          icon="pi pi-lock-open"
          data-testid="unlock-submit"
          [disabled]="!chosen() || loading() || unlocking()"
          [loading]="unlocking()"
          (onClick)="unlock()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class VoucherUnlockDialog {
  readonly visible = input(false);
  readonly closed = output<void>();

  private readonly api = inject(VoucherCodeControllerService);
  private readonly notifier = inject(Notifier);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly date = formatDate;
  protected readonly last = lastAttempt;
  protected readonly locks = signal<VoucherEntryLockDto[]>([]);
  protected readonly loading = signal(false);
  protected readonly unlocking = signal(false);
  protected readonly loadError = signal<string | null>(null);
  protected readonly chosen = signal<VoucherEntryLockDto | null>(null);

  protected readonly status = computed(() => {
    if (this.loading()) {
      return 'Đang tải...';
    }
    const error = this.loadError();
    if (error) {
      return 'Không tải được: ' + error;
    }
    const n = this.locks().length;
    return n === 0 ? 'Không có nhân viên nào đang bị đếm lần nhập sai' : `${n} nhân viên`;
  });

  constructor() {
    effect(() => {
      if (this.visible()) {
        untracked(() => void this.load());
      }
    });
  }

  protected async load(): Promise<void> {
    this.loading.set(true);
    this.loadError.set(null);
    try {
      this.locks.set(
        await firstValueFrom(this.api.voucherCodeLocks(undefined, { context: silentErrors() })),
      );
      this.chosen.set(null);
    } catch (error) {
      this.locks.set([]);
      this.loadError.set(describe(toProblem(error)));
    } finally {
      this.loading.set(false);
    }
  }

  protected async unlock(): Promise<void> {
    const lock = this.chosen();
    if (!lock?.employeeId || this.unlocking()) {
      return;
    }
    const who = `${lock.employeeId} - ${lock.employeeName ?? ''}`;
    const yes = await ask(this.confirmation, {
      header: 'Mở khoá nhập voucher',
      message: `Mở khoá ô voucher cho ${who}?`,
      acceptLabel: 'Mở khoá',
    });
    if (!yes) {
      return;
    }
    this.unlocking.set(true);
    try {
      const result = await firstValueFrom(
        this.api.voucherCodeUnlock({ employeeId: lock.employeeId }, { context: silentErrors() }),
      );
      this.notifier.success(
        `Đã mở khoá ô voucher cho ${who} (xoá ${result.clearedAttempts} lần nhập sai)`,
      );
      await this.load();
    } catch (error) {
      this.notifier.error('Không mở khoá được', toProblem(error).message);
    } finally {
      this.unlocking.set(false);
    }
  }
}
