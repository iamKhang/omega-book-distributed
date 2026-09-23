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
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { firstValueFrom } from 'rxjs';

import { WriteOffControllerService } from '../../../core/api/endpoints/write-off-controller/write-off-controller.service';
import type { WriteOffDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { toProblem } from '../../../core/errors/problem';
import { LineEditor } from '../../../shared/ui/line-editor';
import { ask } from '../../../shared/utils/ask';
import { LineDraft, stockLines } from '../../../shared/utils/line-draft';

/** Lập phiếu xuất huỷ (WriteOffsView.create của máy quầy): mặc định lấy từ hàng lỗi. */
@Component({
  selector: 'ob-write-off-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, InputTextModule, LineEditor],
  template: `
    <p-dialog
      header="Lập phiếu xuất huỷ"
      [visible]="visible()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(52rem, 98vw)' }"
    >
      @if (visible()) {
        <div class="flex flex-col gap-3" data-testid="write-off-dialog">
          <div class="flex flex-col gap-1">
            <label class="ob-label" for="write-off-reason">Lí do xuất huỷ</label>
            <input
              pInputText
              id="write-off-reason"
              autocomplete="off"
              placeholder="Ví dụ: sách rách, ướt không bán được"
              [value]="reason()"
              (input)="reason.set($any($event.target).value); error.set(null)"
            />
          </div>
          <ob-line-editor [draft]="draft" [bucket]="true" inputId="write-off-product" />
          <p class="ob-callout ob-callout-warn text-sm">
            <i class="pi pi-exclamation-triangle" aria-hidden="true"></i>
            Hàng bị trừ khỏi kho ngay và không khôi phục được. Mặc định lấy từ hàng lỗi; đổi cột
            "Lấy từ" nếu huỷ hàng bán được.
          </p>
          @if (error(); as message) {
            <p class="ob-field-error" role="alert" data-testid="write-off-error">{{ message }}</p>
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
          label="Xuất huỷ"
          icon="pi pi-trash"
          severity="danger"
          data-testid="write-off-submit"
          [loading]="saving()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class WriteOffDialog {
  readonly visible = input(false);
  readonly created = output<WriteOffDto>();
  readonly cancelled = output<void>();

  private readonly api = inject(WriteOffControllerService);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly draft = new LineDraft({ defaultBucket: 'DAMAGED' });
  protected readonly reason = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);

  constructor() {
    effect(() => {
      if (this.visible()) {
        untracked(() => {
          this.draft.clear();
          this.reason.set('');
          this.error.set(null);
          this.saving.set(false);
        });
      }
    });
  }

  protected async submit(): Promise<void> {
    if (this.saving()) {
      return;
    }
    const reason = this.reason().trim();
    const problem = reason === '' ? 'Vui lòng nhập lí do xuất huỷ' : this.draft.validate();
    if (problem) {
      this.error.set(problem);
      return;
    }
    this.error.set(null);
    const yes = await ask(this.confirmation, {
      header: 'Xuất huỷ',
      message: 'Hàng sẽ bị trừ khỏi kho và không khôi phục được. Tiếp tục?',
      acceptLabel: 'Xuất huỷ',
      danger: true,
    });
    if (!yes) {
      return;
    }
    this.saving.set(true);
    try {
      this.created.emit(
        await firstValueFrom(
          this.api.writeOffCreate(
            { reason, lines: stockLines(this.draft.rows(), true) },
            { context: silentErrors() },
          ),
        ),
      );
    } catch (error) {
      this.error.set(toProblem(error).message);
    } finally {
      this.saving.set(false);
    }
  }
}
