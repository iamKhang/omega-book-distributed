import {
  ChangeDetectionStrategy,
  Component,
  effect,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';

import type { StockLevelDto } from '../../../core/api/model';
import { minError } from '../data/stock-levels.store';

/** Đặt tồn tối thiểu của một sản phẩm ở cửa hàng mình (StockLevelsView.setMin của máy quầy). */
@Component({
  selector: 'ob-min-quantity-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, DialogModule, InputTextModule],
  template: `
    <p-dialog
      header="Đặt tồn tối thiểu"
      [visible]="!!level()"
      (visibleChange)="$event ? null : cancelled.emit()"
      [modal]="true"
      [draggable]="false"
      [style]="{ width: 'min(28rem, 95vw)' }"
    >
      @if (level(); as l) {
        <form
          class="flex flex-col gap-2"
          (submit)="$event.preventDefault(); submit()"
          data-testid="min-dialog"
        >
          <p class="ob-muted text-sm">{{ l.productId }} - {{ l.productName }}</p>
          <label class="ob-label" for="min-quantity">Tồn tối thiểu</label>
          <input
            pInputText
            id="min-quantity"
            inputmode="numeric"
            autocomplete="off"
            [value]="text()"
            (input)="text.set($any($event.target).value); error.set(null)"
          />
          @if (error(); as message) {
            <small class="ob-field-error" role="alert">{{ message }}</small>
          }
          <small class="ob-note">
            0: không theo dõi. Khi tồn bán được cộng hàng đang về không quá mức này, sản phẩm xuất
            hiện trong gợi ý đặt hàng
          </small>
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
          label="Lưu"
          icon="pi pi-save"
          data-testid="min-save"
          [loading]="busy()"
          (onClick)="submit()"
        />
      </ng-template>
    </p-dialog>
  `,
})
export class MinQuantityDialog {
  readonly level = input<StockLevelDto | null>(null);
  readonly busy = input(false);
  readonly saved = output<number>();
  readonly cancelled = output<void>();

  protected readonly text = signal('');
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect(() => {
      const level = this.level();
      untracked(() => {
        this.text.set(level ? String(level.minQuantity) : '');
        this.error.set(null);
        setTimeout(() =>
          (document.getElementById('min-quantity') as HTMLInputElement | null)?.select(),
        );
      });
    });
  }

  protected submit(): void {
    const problem = minError(this.text());
    if (problem) {
      this.error.set(problem);
      return;
    }
    this.saved.emit(Number(this.text().trim()));
  }
}
