import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  effect,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { TextareaModule } from 'primeng/textarea';

/** Một câu hỏi ghi chú: tiêu đề, khung tóm tắt, nhãn ô, nút đồng ý. */
export interface NoteQuestion {
  readonly header: string;
  /** Khung tóm tắt phía trên ô (nhiều dòng, `\n`). */
  readonly summary?: string | null;
  readonly label: string;
  readonly placeholder?: string;
  readonly acceptLabel: string;
  /** Câu báo khi để trống. */
  readonly required: string;
  readonly initial?: string;
  readonly maxLength?: number;
  readonly danger?: boolean;
}

/**
 * Hộp thoại ghi một đoạn chữ bắt buộc (giải trình, xác nhận chênh lệch, lí do hoàn tiền, cách đã xử
 * lí giao dịch): như các hộp thoại ghi chú của màn hình quỹ, đối soát ở máy quầy.
 */
@Component({
  selector: 'ob-note-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, TextareaModule],
  template: `
    <p-dialog
      [header]="question()?.header ?? ''"
      [visible]="!!question()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [style]="{ width: 'min(32rem, 95vw)' }"
      [draggable]="false"
    >
      @if (question(); as q) {
        <div class="flex flex-col gap-2" data-testid="note-dialog">
          @if (q.summary) {
            <p class="ob-callout text-sm whitespace-pre-line" data-testid="note-summary">
              {{ q.summary }}
            </p>
          }
          <label for="note-text" class="ob-label">{{ q.label }}</label>
          <textarea
            #text
            pTextarea
            id="note-text"
            rows="3"
            data-testid="note-text"
            [attr.maxlength]="q.maxLength ?? 500"
            [placeholder]="q.placeholder ?? ''"
            [value]="note()"
            (input)="note.set($any($event.target).value); error.set(null)"
          ></textarea>
          @if (error(); as message) {
            <small class="ob-field-error" role="alert">{{ message }}</small>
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
          [label]="question()?.acceptLabel ?? 'Lưu'"
          [severity]="question()?.danger ? 'danger' : undefined"
          data-testid="note-ok"
          [loading]="busy()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class NoteDialog {
  readonly question = input<NoteQuestion | null>(null);
  readonly busy = input(false);
  readonly confirmed = output<string>();
  readonly cancelled = output<void>();

  protected readonly note = signal('');
  protected readonly error = signal<string | null>(null);
  private readonly text = viewChild<ElementRef<HTMLTextAreaElement>>('text');

  constructor() {
    effect(() => {
      const q = this.question();
      if (q) {
        this.note.set(q.initial ?? '');
        this.error.set(null);
        setTimeout(() => this.text()?.nativeElement.focus());
      }
    });
  }

  protected submit(): void {
    const note = this.note().trim();
    if (note === '') {
      this.error.set(this.question()?.required ?? 'Vui lòng nhập nội dung');
      this.text()?.nativeElement.focus();
      return;
    }
    this.confirmed.emit(note);
  }
}
