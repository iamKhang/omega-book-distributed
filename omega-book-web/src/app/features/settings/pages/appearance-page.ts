import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { Notifier } from '../../../core/errors/notifier';
import {
  EDITABLE_TOKENS,
  MODE_NAMES,
  PRESETS,
  ThemeMode,
  ThemePreset,
  ThemeToken,
  colorOf,
  contrastWarnings,
  sameOverrides,
  withColor,
} from '../../../core/layout/theme-colors';
import { ThemeService } from '../../../core/layout/theme.service';
import { PageHeader } from '../../../shared/ui/page-header';
import { ask } from '../../../shared/utils/ask';

/** Bốn ô mẫu của mỗi mẫu màu (như máy quầy). */
const SWATCH_TOKENS: readonly ThemeToken[] = [
  'app-background',
  'sidebar-background',
  'surface',
  'accent',
];

/**
 * Trang "Giao diện" (AppearancePage của máy quầy): chế độ sáng/tối, hiệu ứng chuyển động, mẫu màu
 * có sẵn, chọn từng màu chính của chế độ đang dùng, kiểm tra tương phản WCAG AA. Mọi thay đổi áp
 * ngay (xem trước); "Lưu" giữ lại cho lần sau trên trình duyệt này.
 */
@Component({
  selector: 'ob-appearance-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    CheckboxModule,
    ConfirmDialogModule,
    SelectButtonModule,
    TagModule,
    TooltipModule,
    PageHeader,
  ],
  providers: [ConfirmationService],
  templateUrl: './appearance-page.html',
})
export class AppearancePage {
  protected readonly theme = inject(ThemeService);
  private readonly notifier = inject(Notifier);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly modes = (['light', 'dark'] as const).map((value) => ({
    value,
    label: MODE_NAMES[value],
  }));
  protected readonly presets = PRESETS;
  protected readonly tokens = EDITABLE_TOKENS;

  protected readonly editing = computed(
    () =>
      `Đang chỉnh màu của chế độ ${MODE_NAMES[this.theme.mode()].toLowerCase()}. Chuyển chế độ ở trên để chỉnh màu của chế độ còn lại.`,
  );
  protected readonly warnings = computed(() =>
    contrastWarnings(this.theme.colors(), this.theme.mode()),
  );

  protected color(token: ThemeToken): string {
    return colorOf(this.theme.colors(), this.theme.mode(), token);
  }

  protected overridden(token: ThemeToken): boolean {
    return !!this.theme.colors()[this.theme.mode()][token];
  }

  protected swatches(preset: ThemePreset): string[] {
    const mode: ThemeMode = preset.mode ?? 'light';
    return SWATCH_TOKENS.map((token) => colorOf(preset.colors, mode, token));
  }

  /** Mẫu đang dùng (màu đang xem trùng màu của mẫu). */
  protected isCurrent(preset: ThemePreset): boolean {
    return sameOverrides(this.theme.colors(), preset.colors);
  }

  protected setMode(mode: ThemeMode | null): void {
    if (mode) {
      this.theme.setMode(mode);
    }
  }

  protected pick(token: ThemeToken, color: string): void {
    this.theme.preview(withColor(this.theme.colors(), this.theme.mode(), token, color));
  }

  protected useDefault(token: ThemeToken): void {
    this.theme.preview(withColor(this.theme.colors(), this.theme.mode(), token, null));
  }

  /** Áp một mẫu (xem trước). Mẫu "Tối sâu" chuyển luôn sang chế độ tối. */
  protected applyPreset(preset: ThemePreset): void {
    this.theme.preview(preset.colors);
    if (preset.mode) {
      this.theme.setMode(preset.mode);
    }
    this.notifier.info(`Đã áp mẫu "${preset.name}". Nhấn Lưu để giữ.`);
  }

  protected async reset(): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: 'Khôi phục màu mặc định',
      message:
        'Bỏ mọi màu tự chọn của cả chế độ sáng và tối?\n\nMàu mặc định được áp ngay; nhấn Lưu để xoá hẳn màu tự chọn đã lưu.',
      acceptLabel: 'Khôi phục',
    });
    if (ok) {
      this.theme.preview({ light: {}, dark: {} });
    }
  }

  protected save(): void {
    if (this.theme.save()) {
      this.notifier.success('Đã lưu giao diện');
    } else {
      this.notifier.error(
        'Không lưu được giao diện',
        'Trình duyệt không cho lưu dữ liệu trên máy này',
      );
    }
  }
}
