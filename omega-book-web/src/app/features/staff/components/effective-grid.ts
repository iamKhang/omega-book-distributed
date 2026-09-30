import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TooltipModule } from 'primeng/tooltip';

import {
  PERMISSION_GROUPS,
  PERMISSION_INFO,
  SCOPE_LABELS,
  scopeHint,
} from '../../../core/access/permission-catalog';
import { PERMISSION_SCOPES } from '../../../core/access/permission-scopes';
import type { AccessDto } from '../../../core/api/model';
import { effectiveRows } from '../data/access-math';

/**
 * Bảng quyền thực tế theo cửa hàng (EffectiveGrid của máy quầy): mỗi dòng một quyền, cột "Toàn
 * chuỗi" và từng cửa hàng; quyền toàn chuỗi chỉ đánh dấu cột Toàn chuỗi.
 */
@Component({
  selector: 'ob-effective-grid',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TooltipModule],
  template: `
    @if (groups().length === 0) {
      <p class="ob-muted text-sm">Chưa có quyền nào</p>
    } @else {
      <div class="overflow-x-auto">
        <table class="ob-mini-table" data-testid="effective-grid">
          <thead>
            <tr>
              <th scope="col">Quyền</th>
              <th scope="col" class="text-center">Toàn chuỗi</th>
              @for (s of stores(); track s.storeId) {
                <th scope="col" class="text-center">{{ s.name }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (group of groups(); track group.label) {
              <tr>
                <th scope="colgroup" class="pt-2 text-left" [attr.colspan]="stores().length + 2">
                  {{ group.label }}
                </th>
              </tr>
              @for (row of group.rows; track row.permission) {
                <tr [attr.data-testid]="'eff-' + row.permission">
                  <td>
                    {{ info[row.permission].name }}
                    <span class="ob-chip ob-chip-muted ml-1" [pTooltip]="hint(row.permission)">{{
                      scopeLabel(row.permission)
                    }}</span>
                  </td>
                  <td class="text-center" [attr.data-testid]="'eff-' + row.permission + '-chain'">
                    @if (row.chain) {
                      <i class="pi pi-check ob-tone-success" aria-label="Có"></i>
                    } @else {
                      <span class="ob-muted" aria-label="Không">·</span>
                    }
                  </td>
                  @for (on of row.stores; track $index) {
                    <td
                      class="text-center"
                      [attr.data-testid]="'eff-' + row.permission + '-' + stores()[$index].storeId"
                    >
                      @if (on) {
                        <i class="pi pi-check ob-tone-success" aria-label="Có"></i>
                      } @else {
                        <span class="ob-muted" aria-label="Không">·</span>
                      }
                    </td>
                  }
                </tr>
              }
            }
          </tbody>
        </table>
      </div>
    }
  `,
})
export class EffectiveGrid {
  readonly access = input.required<AccessDto>();
  readonly stores = input.required<readonly { storeId: string; name: string }[]>();
  readonly heldOnly = input(true);

  protected readonly info = PERMISSION_INFO;
  protected readonly hint = scopeHint;

  protected readonly groups = computed(() => {
    const rows = effectiveRows(
      this.access(),
      this.stores().map((s) => s.storeId),
      this.heldOnly(),
    );
    return PERMISSION_GROUPS.map((g) => ({
      label: g.label,
      rows: rows.filter((r) => PERMISSION_INFO[r.permission].group === g.group),
    })).filter((g) => g.rows.length > 0);
  });

  protected scopeLabel(permission: keyof typeof PERMISSION_SCOPES): string {
    return SCOPE_LABELS[PERMISSION_SCOPES[permission]];
  }
}
