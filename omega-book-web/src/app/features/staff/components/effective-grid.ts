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
      <div class="ob-eff-scroll">
        <table class="ob-eff" data-testid="effective-grid">
          <thead>
            <tr>
              <th scope="col" class="ob-eff-name">Quyền</th>
              <th scope="col" class="ob-eff-cell">Toàn chuỗi</th>
              @for (s of stores(); track s.storeId) {
                <th scope="col" class="ob-eff-cell">{{ s.name }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (group of groups(); track group.label) {
              <tr class="ob-eff-group">
                <th scope="colgroup" [attr.colspan]="stores().length + 2">
                  {{ group.label }}
                  <span class="ob-eff-group-count">{{ group.rows.length }}</span>
                </th>
              </tr>
              @for (row of group.rows; track row.permission) {
                <tr [attr.data-testid]="'eff-' + row.permission">
                  <td class="ob-eff-name">
                    <span class="ob-eff-perm">{{ info[row.permission].name }}</span>
                    <span class="ob-chip ob-chip-muted" [pTooltip]="hint(row.permission)">{{
                      scopeLabel(row.permission)
                    }}</span>
                  </td>
                  <td class="ob-eff-cell" [attr.data-testid]="'eff-' + row.permission + '-chain'">
                    @if (row.chain) {
                      <span class="ob-eff-on"><i class="pi pi-check" aria-label="Có"></i></span>
                    } @else {
                      <span class="ob-eff-off" aria-label="Không"></span>
                    }
                  </td>
                  @for (on of row.stores; track $index) {
                    <td
                      class="ob-eff-cell"
                      [attr.data-testid]="'eff-' + row.permission + '-' + stores()[$index].storeId"
                    >
                      @if (on) {
                        <span class="ob-eff-on"><i class="pi pi-check" aria-label="Có"></i></span>
                      } @else {
                        <span class="ob-eff-off" aria-label="Không"></span>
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
  styles: `
    .ob-eff-scroll {
      max-height: 60vh;
      overflow: auto;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
    }
    .ob-eff {
      width: 100%;
      border-collapse: separate;
      border-spacing: 0;
      font-size: var(--ob-text-sm);
    }
    .ob-eff th,
    .ob-eff td {
      padding: 0.45rem 0.75rem;
      border-bottom: 1px solid var(--ob-border);
      background: var(--ob-surface);
    }
    .ob-eff thead th {
      position: sticky;
      top: 0;
      z-index: 2;
      background: var(--ob-surface-muted);
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-xs);
      font-weight: 600;
      white-space: nowrap;
    }
    .ob-eff-name {
      position: sticky;
      left: 0;
      z-index: 1;
      min-width: 14rem;
      text-align: left;
    }
    .ob-eff thead .ob-eff-name {
      z-index: 3;
    }
    .ob-eff-cell {
      text-align: center;
    }
    .ob-eff-group th {
      padding-top: 0.7rem;
      background: color-mix(in srgb, var(--ob-surface-muted) 50%, var(--ob-surface));
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-2xs);
      font-weight: 650;
      letter-spacing: 0.05em;
      text-align: left;
      text-transform: uppercase;
    }
    .ob-eff-group-count {
      margin-left: 0.35rem;
      font-weight: 500;
      letter-spacing: 0;
    }
    .ob-eff tbody tr:not(.ob-eff-group):hover td {
      background: color-mix(in srgb, var(--ob-accent) 5%, var(--ob-surface));
    }
    .ob-eff-perm {
      margin-right: 0.4rem;
    }
    .ob-eff-on {
      display: inline-grid;
      place-items: center;
      width: 1.35rem;
      height: 1.35rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-success-soft);
      color: var(--ob-success);
      font-size: 0.65rem;
    }
    .ob-eff-off {
      display: inline-block;
      width: 0.4rem;
      height: 0.4rem;
      border-radius: var(--ob-radius-full);
      background: var(--ob-border-strong);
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
