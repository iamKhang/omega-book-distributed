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
import { RadioButtonModule } from 'primeng/radiobutton';
import { firstValueFrom } from 'rxjs';

import { VoucherBatchControllerService } from '../../../core/api/endpoints/voucher-batch-controller/voucher-batch-controller.service';
import type {
  CancelCodesRequest,
  VoucherBatchDetailDto,
  VoucherCodeDto,
  VoucherCodesResult,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { ask } from '../../../shared/utils/ask';
import { saveBlob } from '../../../shared/utils/files';
import { splitServerErrors } from '../../../shared/utils/field-errors';
import {
  Parsed,
  TEMPLATE_FILE,
  codesOf,
  parsedOk,
  readCodes,
  serverProblems,
  templateBytes,
} from '../data/voucher-template';
import { exampleCode, quantityOf, quantityProblem, rangeProblem } from '../data/voucher-rules';

/** File nhập mã lớn nhất (10.000 mã chỉ vài trăm KB). */
const MAX_FILE_BYTES = 10 * 1024 * 1024;

/** Hộp thoại sinh mã cho đợt (CodeDialogs.generate của máy quầy). */
@Component({
  selector: 'ob-generate-codes-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule],
  template: `
    <p-dialog
      [header]="'Sinh mã cho đợt ' + (batch()?.batch?.batchId ?? '')"
      [visible]="!!batch()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(32rem, 95vw)' }"
    >
      @if (batch(); as b) {
        <form
          class="flex flex-col gap-2"
          data-testid="generate-dialog"
          (submit)="$event.preventDefault(); submit()"
        >
          <label class="ob-label" for="generate-quantity">Số mã cần sinh *</label>
          <input
            pInputText
            id="generate-quantity"
            autocomplete="off"
            inputmode="numeric"
            [ngModel]="quantity()"
            name="quantity"
            (ngModelChange)="quantity.set($event); error.set(null)"
          />
          <small class="ob-muted">Từ 1 đến 10.000 mã mỗi lần</small>
          <small class="ob-field-error" role="alert" data-testid="generate-error">{{
            error()
          }}</small>
          <p class="ob-note">
            Mã sinh ngẫu nhiên, có kí tự kiểm tra ở cuối để bắt lỗi gõ nhầm. Ví dụ:
            {{ example(b.batch?.prefix) }}
          </p>
        </form>
      }
      <ng-template #footer>
        <p-button
          label="Quay lại"
          severity="secondary"
          [text]="true"
          (onClick)="cancelled.emit()"
        />
        <p-button
          label="Sinh mã"
          icon="pi pi-plus"
          data-testid="generate-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class GenerateCodesDialog {
  readonly batch = input<VoucherBatchDetailDto | null>(null);
  readonly done = output<VoucherCodesResult>();
  readonly cancelled = output<void>();

  private readonly api = inject(VoucherBatchControllerService);
  protected readonly example = exampleCode;
  protected readonly quantity = signal('100');
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);

  constructor() {
    effect(() => {
      if (this.batch()) {
        untracked(() => {
          this.quantity.set('100');
          this.error.set(null);
          this.saving.set(false);
          setTimeout(() =>
            (document.getElementById('generate-quantity') as HTMLInputElement)?.select(),
          );
        });
      }
    });
  }

  protected async submit(): Promise<void> {
    const id = this.batch()?.batch?.batchId;
    if (!id || this.saving()) {
      return;
    }
    const problem = quantityProblem(this.quantity());
    if (problem) {
      this.error.set(problem);
      return;
    }
    this.saving.set(true);
    try {
      this.done.emit(
        await firstValueFrom(
          this.api.voucherBatchGenerate(
            id,
            { quantity: quantityOf(this.quantity()) },
            { context: silentErrors() },
          ),
        ),
      );
    } catch (error) {
      const split = splitServerErrors(error, ['quantity']);
      this.error.set(split.fields['quantity'] ?? split.general);
    } finally {
      this.saving.set(false);
    }
  }
}

/** Nhập mã của đối tác từ file Excel mẫu (CodeDialogs.importCodes của máy quầy). */
@Component({
  selector: 'ob-import-codes-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule],
  template: `
    <p-dialog
      [header]="'Nhập mã vào đợt ' + (batch()?.batch?.batchId ?? '')"
      [visible]="!!batch()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(36rem, 95vw)' }"
    >
      @if (batch()) {
        <div class="flex flex-col gap-3" data-testid="import-dialog">
          <p class="ob-callout text-sm">
            <i class="pi pi-info-circle" aria-hidden="true"></i>
            <span>
              Nhập mã của đối tác từ file Excel mẫu (một cột "Mã", mỗi dòng một mã, tối đa 10.000
              mã). Có một mã sai thì không mã nào được nhập.
            </span>
          </p>
          <div class="flex flex-wrap gap-2">
            <p-button
              label="Chọn file…"
              icon="pi pi-folder-open"
              severity="secondary"
              [outlined]="true"
              data-testid="import-choose"
              [loading]="reading()"
              (onClick)="picker.click()"
            />
            <p-button
              label="Tải file mẫu"
              icon="pi pi-download"
              severity="secondary"
              [text]="true"
              data-testid="import-template"
              (onClick)="saveTemplate()"
            />
            <input
              #picker
              type="file"
              class="hidden"
              accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
              data-testid="import-file"
              aria-label="File Excel chứa mã voucher"
              (change)="chosen(picker)"
            />
          </div>
          <span class="ob-muted text-sm" data-testid="import-file-name">{{
            fileName() ? 'File: ' + fileName() : 'Chưa chọn file'
          }}</span>
          @if (summary(); as text) {
            <p
              class="text-sm"
              [class.ob-danger]="problems().length > 0 || !ok()"
              data-testid="import-summary"
            >
              {{ text }}
            </p>
          }
          @if (problems().length > 0) {
            <ul
              class="ob-card max-h-56 list-disc overflow-auto py-2 pr-2 pl-7 text-sm"
              data-testid="import-problems"
            >
              @for (line of problems(); track $index) {
                <li>{{ line }}</li>
              }
            </ul>
          }
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="import-error">{{ message }}</p>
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
          label="Nhập mã"
          icon="pi pi-upload"
          data-testid="import-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class ImportCodesDialog {
  readonly batch = input<VoucherBatchDetailDto | null>(null);
  readonly done = output<VoucherCodesResult>();
  readonly cancelled = output<void>();

  private readonly api = inject(VoucherBatchControllerService);
  private readonly notifier = inject(Notifier);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly fileName = signal<string | null>(null);
  protected readonly parsed = signal<Parsed | null>(null);
  protected readonly summary = signal<string | null>(null);
  protected readonly problems = signal<readonly string[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly reading = signal(false);
  protected readonly saving = signal(false);
  protected readonly ok = computed(() => {
    const parsed = this.parsed();
    return !!parsed && parsedOk(parsed);
  });

  constructor() {
    effect(() => {
      if (this.batch()) {
        untracked(() => {
          this.fileName.set(null);
          this.parsed.set(null);
          this.summary.set(null);
          this.problems.set([]);
          this.error.set(null);
          this.reading.set(false);
          this.saving.set(false);
        });
      }
    });
  }

  protected saveTemplate(): void {
    saveBlob(
      new Blob([templateBytes() as BlobPart], {
        type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      }),
      TEMPLATE_FILE,
    );
    this.notifier.success(`Đã lưu file mẫu ${TEMPLATE_FILE}`);
  }

  protected async chosen(picker: HTMLInputElement): Promise<void> {
    const file = picker.files?.[0];
    picker.value = '';
    if (!file) {
      return;
    }
    this.error.set(null);
    this.fileName.set(file.name);
    if (file.size > MAX_FILE_BYTES) {
      this.parsed.set(null);
      this.summary.set('Không đọc được file: file lớn hơn 10 MB');
      this.problems.set([]);
      return;
    }
    this.reading.set(true);
    try {
      const result = await readCodes(new Uint8Array(await file.arrayBuffer()));
      this.parsed.set(result);
      if (parsedOk(result)) {
        this.summary.set(`${formatNumber(result.lines.length)} mã hợp lệ, sẵn sàng nhập`);
        this.problems.set([]);
      } else {
        this.summary.set('File có lỗi, chưa nhập mã nào. Sửa các dòng sau rồi chọn lại file:');
        this.problems.set(result.problems);
      }
    } catch (error) {
      this.parsed.set(null);
      this.summary.set('Không đọc được file: ' + toProblem(error).message);
      this.problems.set([]);
    } finally {
      this.reading.set(false);
    }
  }

  protected async submit(): Promise<void> {
    const id = this.batch()?.batch?.batchId;
    const parsed = this.parsed();
    if (!id || this.saving()) {
      return;
    }
    if (!parsed || !this.fileName()) {
      this.error.set('Hãy chọn file Excel chứa mã cần nhập');
      return;
    }
    if (!parsedOk(parsed)) {
      this.error.set('File có lỗi, sửa các dòng trong danh sách rồi chọn lại file');
      return;
    }
    this.error.set(null);
    const yes = await ask(this.confirmation, {
      header: 'Nhập mã voucher',
      message: `Nhập ${formatNumber(parsed.lines.length)} mã từ file ${this.fileName()} vào đợt ${id}?`,
      acceptLabel: 'Nhập mã',
    });
    if (!yes) {
      return;
    }
    this.saving.set(true);
    try {
      this.done.emit(
        await firstValueFrom(
          this.api.voucherBatchImportCodes(
            id,
            { codes: codesOf(parsed) },
            { context: silentErrors() },
          ),
        ),
      );
    } catch (error) {
      const problem = toProblem(error);
      const lines = serverProblems(parsed, problem.fieldErrors);
      if (lines.length > 0) {
        this.summary.set('Server không nhận file, các dòng lỗi:');
        this.problems.set(lines);
      }
      this.error.set(problem.message);
    } finally {
      this.saving.set(false);
    }
  }
}

/** Huỷ các mã đang chọn hoặc một khoảng mã, cần lí do (CodeDialogs.cancel của máy quầy). */
@Component({
  selector: 'ob-cancel-codes-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, RadioButtonModule],
  template: `
    <p-dialog
      [header]="'Huỷ mã của đợt ' + (batch()?.batch?.batchId ?? '')"
      [visible]="!!batch()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(36rem, 95vw)' }"
    >
      @if (batch()) {
        <div class="flex flex-col gap-3" data-testid="cancel-codes-dialog">
          <p class="ob-callout ob-callout-warn text-sm">
            <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
            <span>
              Chỉ huỷ mã chưa phát hành hoặc đã phát hành mà chưa dùng. Mã đã huỷ không khôi phục
              được.
            </span>
          </p>
          <span class="flex items-center gap-2">
            <p-radiobutton
              name="cancel-mode"
              value="selected"
              inputId="cancel-selected"
              [disabled]="selected().length === 0"
              [ngModel]="mode()"
              (ngModelChange)="mode.set($event)"
            />
            <label for="cancel-selected"
              >Các mã đang chọn trong bảng ({{ selected().length }} mã)</label
            >
          </span>
          <span class="flex items-center gap-2">
            <p-radiobutton
              name="cancel-mode"
              value="range"
              inputId="cancel-range"
              [ngModel]="mode()"
              (ngModelChange)="mode.set($event)"
            />
            <label for="cancel-range"
              >Khoảng mã theo thứ tự tạo (ví dụ khi mất một xấp phiếu)</label
            >
          </span>
          <div class="grid gap-3 sm:grid-cols-2">
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="cancel-from">Từ mã</label>
              <input
                pInputText
                id="cancel-from"
                autocomplete="off"
                placeholder="Mã đầu (in trên phiếu)"
                [disabled]="mode() !== 'range'"
                [ngModel]="from()"
                (ngModelChange)="from.set($event)"
              />
              <small class="ob-field-error" role="alert">{{ errors()['fromCode'] }}</small>
            </div>
            <div class="flex flex-col gap-1">
              <label class="ob-label" for="cancel-to">Đến mã</label>
              <input
                pInputText
                id="cancel-to"
                autocomplete="off"
                placeholder="Mã cuối"
                [disabled]="mode() !== 'range'"
                [ngModel]="to()"
                (ngModelChange)="to.set($event)"
              />
              <small class="ob-field-error" role="alert">{{ errors()['toCode'] }}</small>
            </div>
          </div>
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="cancel-reason">Lí do huỷ *</label>
            <input
              pInputText
              id="cancel-reason"
              autocomplete="off"
              placeholder="Ví dụ: Mất xấp phiếu số 3"
              [ngModel]="reason()"
              (ngModelChange)="reason.set($event)"
            />
            <small class="ob-field-error" role="alert">{{ errors()['reason'] }}</small>
          </div>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert">{{ message }}</p>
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
          label="Huỷ mã"
          icon="pi pi-times"
          severity="danger"
          data-testid="cancel-codes-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class CancelCodesDialog {
  readonly batch = input<VoucherBatchDetailDto | null>(null);
  readonly selected = input<readonly VoucherCodeDto[]>([]);
  readonly done = output<VoucherCodesResult>();
  readonly cancelled = output<void>();

  private readonly api = inject(VoucherBatchControllerService);
  private readonly confirmation = inject(ConfirmationService);

  protected readonly mode = signal<'selected' | 'range'>('range');
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly reason = signal('');
  protected readonly errors = signal<Record<string, string>>({});
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);

  constructor() {
    effect(() => {
      if (this.batch()) {
        untracked(() => {
          const chosen = this.selected();
          this.mode.set(chosen.length > 0 ? 'selected' : 'range');
          const range = prefillRange(chosen);
          this.from.set(range.from);
          this.to.set(range.to);
          this.reason.set('');
          this.errors.set({});
          this.error.set(null);
          this.saving.set(false);
        });
      }
    });
  }

  protected async submit(): Promise<void> {
    const id = this.batch()?.batch?.batchId;
    if (!id || this.saving()) {
      return;
    }
    this.errors.set({});
    this.error.set(null);
    const why = this.reason().trim();
    if (why === '') {
      this.errors.set({ reason: 'Vui lòng nhập lí do huỷ' });
      return;
    }
    let request: CancelCodesRequest;
    let question: string;
    if (this.mode() === 'selected') {
      const chosen = this.selected();
      request = { codeIds: chosen.map((c) => c.codeId), reason: why };
      question = `Huỷ ${chosen.length} mã đang chọn?`;
    } else {
      const a = this.from().trim();
      const b = this.to().trim();
      const problem = rangeProblem(a, b);
      if (problem) {
        this.errors.set(a === '' || a.includes('*') ? { fromCode: problem } : { toCode: problem });
        return;
      }
      request = { fromCode: a, toCode: b, reason: why };
      question = `Huỷ các mã từ ${a} đến ${b}?`;
    }
    const yes = await ask(this.confirmation, {
      header: 'Huỷ mã',
      message: question + '\n\nKhông khôi phục được.',
      acceptLabel: 'Huỷ mã',
      danger: true,
    });
    if (!yes) {
      return;
    }
    this.saving.set(true);
    try {
      this.done.emit(
        await firstValueFrom(this.api.voucherBatchCancel(id, request, { context: silentErrors() })),
      );
    } catch (error) {
      const split = splitServerErrors(error, ['fromCode', 'toCode', 'reason']);
      this.errors.set(split.fields);
      this.error.set(split.general);
    } finally {
      this.saving.set(false);
    }
  }
}

/** Mã đầu, mã cuối của khoảng lấy từ các mã đang chọn nếu thấy được mã đầy đủ. */
export function prefillRange(selected: readonly VoucherCodeDto[]): { from: string; to: string } {
  if (selected.length === 0 || selected[0].masked) {
    return { from: '', to: '' };
  }
  return {
    from: selected[0].code ?? '',
    to: selected[selected.length - 1].code ?? '',
  };
}

/** "Đã huỷ 3 mã (bỏ qua 1 mã đã dùng hoặc đã huỷ)". */
export function cancelledText(result: VoucherCodesResult): string {
  return (
    `Đã huỷ ${result.affected} mã` +
    (result.skipped > 0 ? ` (bỏ qua ${result.skipped} mã đã dùng hoặc đã huỷ)` : '')
  );
}

/** "Đã phát hành 3 mã (bỏ qua 1 mã không còn chưa phát hành)". */
export function issuedText(result: VoucherCodesResult): string {
  return (
    `Đã phát hành ${result.affected} mã` +
    (result.skipped > 0 ? ` (bỏ qua ${result.skipped} mã không còn chưa phát hành)` : '')
  );
}
