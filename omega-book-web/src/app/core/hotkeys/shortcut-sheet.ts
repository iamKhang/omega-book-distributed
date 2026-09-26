import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { DialogModule } from 'primeng/dialog';

import { HOTKEYS, HotkeyDef, hotkeyLabel } from './hotkeys';
import { HotkeyService } from './hotkey.service';

interface Row {
  readonly keys: string;
  readonly label: string;
  readonly note: string | null;
}

/** Bảng phím tắt (F1 hoặc ?), dựng từ bảng HOTKEYS. */
@Component({
  selector: 'ob-shortcut-sheet',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DialogModule],
  template: `
    <p-dialog
      header="Phím tắt"
      [visible]="hotkeys.sheetVisible()"
      (visibleChange)="$event ? hotkeys.openSheet() : hotkeys.closeSheet()"
      [modal]="true"
      [dismissableMask]="true"
      [style]="{ width: 'min(56rem, 95vw)' }"
    >
      <div class="grid gap-6 md:grid-cols-2" data-testid="shortcut-sheet">
        @for (group of groups(); track group.title) {
          <section>
            <h2 class="mb-2 font-semibold">{{ group.title }}</h2>
            <ul class="space-y-1">
              @for (row of group.rows; track row.keys + row.label) {
                <li class="flex items-baseline gap-3">
                  <kbd class="ob-kbd">{{ row.keys }}</kbd>
                  <span class="grow">{{ row.label }}</span>
                  @if (row.note) {
                    <span class="ob-muted text-xs">{{ row.note }}</span>
                  }
                </li>
              }
            </ul>
          </section>
        }
      </div>
      <p class="ob-muted mt-4 text-xs">
        Trình duyệt giữ F5, F6, F7, F10 nên bản web dùng Alt+chữ thay cho các phím đó của máy quầy.
      </p>
    </p-dialog>
  `,
})
export class ShortcutSheet {
  protected readonly hotkeys = inject(HotkeyService);

  protected readonly groups = computed(() => {
    const groups = new Map<string, Row[]>();
    for (const def of HOTKEYS) {
      if (def.hidden || def.id === 'help.question' || def.id === 'sales.checkout.enter') {
        continue;
      }
      if (def.id.startsWith('payment.note.') || def.id.startsWith('payment.removeNote.')) {
        if (def.id === 'payment.note.0') {
          add(groups, def, 'Alt+1..9, Alt+0', 'Thêm một tờ 500.000 … 1.000, 500');
        } else if (def.id === 'payment.removeNote.0') {
          add(groups, def, 'Alt+Shift+1..9, Alt+Shift+0', 'Bớt một tờ của mệnh giá đó');
        }
        continue;
      }
      const keys =
        def.id === 'help'
          ? 'F1 hoặc ?'
          : def.id === 'sales.checkout'
            ? 'F9 (hoặc Ctrl+Enter)'
            : def.id === 'sales.cartUp'
              ? 'Ctrl+↑ / Ctrl+↓'
              : def.id === 'sales.increase'
                ? '+ / − (Num + / Num −)'
                : hotkeyLabel(def);
      add(groups, def, keys, def.label);
      if (def.id === 'list.refresh') {
        // Phím của bảng (không qua HotkeyService): dòng đang có con trỏ nhận Enter, ↑/↓
        add(
          groups,
          { ...def, fx: undefined },
          'Enter',
          'Mở chi tiết dòng đang chọn (↑/↓ chuyển dòng)',
        );
        add(groups, { ...def, fx: undefined }, 'Esc', 'Đóng chi tiết, hộp thoại');
        // Bảng dòng hàng của phiếu (nhập, chuyển, kiểm kê; W4): phím của ô, không qua HotkeyService
        const lines = { ...def, fx: undefined };
        add(groups, lines, 'Enter', 'Ô mã hàng của phiếu: thêm dòng theo mã, ISBN, mã vạch');
        add(groups, lines, 'Delete', 'Bỏ dòng hàng đang chọn của phiếu');
        add(groups, lines, 'Enter', 'Ô quét của phiếu kiểm kê: cộng 1 vào số đếm của mặt hàng');
      }
    }
    return [...groups.entries()].map(([title, rows]) => ({ title, rows }));
  });
}

function add(groups: Map<string, Row[]>, def: HotkeyDef, keys: string, label: string): void {
  const notes = [
    def.fx ? `máy quầy: ${def.fx}` : null,
    def.phase ? `từ ${def.phase}` : null,
  ].filter((note): note is string => note !== null);
  const rows = groups.get(def.group) ?? [];
  rows.push({ keys, label, note: notes.length > 0 ? notes.join(', ') : null });
  groups.set(def.group, rows);
}
