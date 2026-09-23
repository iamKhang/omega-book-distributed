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

/** Câu hỏi lí do đang mở: tiêu đề và lời nhắn phía trên ô lí do. */
export interface ReasonQuestion {
  readonly header: string;
  readonly message: string;
}

/**
 * Hỏi lí do (Dialogs.askReason của máy quầy): huỷ, đóng đơn đặt hàng, huỷ phiếu chuyển. Lí do bắt
 * buộc; "Xác nhận" gửi lí do đã bỏ khoảng trắng hai đầu.
 */
@Component({
  selector: 'ob-reason-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, TextareaModule],
  template: `
    <p-dialog
      [header]="question()?.header ?? ''"
      [visible]="!!question()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [style]="{ width: 'min(30rem, 95vw)' }"
      [draggable]="false"
    >
      @if (question(); as q) {
        <div class="flex flex-col gap-2" data-testid="reason-dialog">
          <label for="reason-text">{{ q.message }}</label>
          <textarea
            #text
            pTextarea
            id="reason-text"
            rows="3"
            placeholder="Lí do"
            [value]="reason()"
            (input)="reason.set($any($event.target).value); error.set(null)"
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
          label="Xác nhận"
          data-testid="reason-ok"
          [loading]="busy()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class ReasonDialog {
  readonly question = input<ReasonQuestion | null>(null);
  readonly busy = input(false);
  readonly confirmed = output<string>();
  readonly cancelled = output<void>();

  protected readonly reason = signal('');
  protected readonly error = signal<string | null>(null);
  private readonly text = viewChild<ElementRef<HTMLTextAreaElement>>('text');

  constructor() {
    effect(() => {
      if (this.question()) {
        this.reason.set('');
        this.error.set(null);
        setTimeout(() => this.text()?.nativeElement.focus());
      }
    });
  }

  protected submit(): void {
    const reason = this.reason().trim();
    if (reason === '') {
      this.error.set('Vui lòng nhập lí do');
      this.text()?.nativeElement.focus();
      return;
    }
    this.confirmed.emit(reason);
  }
}
