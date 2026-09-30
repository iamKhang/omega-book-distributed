import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { LoginSessionDto } from '../../../core/api/model';
import { formatDate } from '../../../shared/pipes/format';
import { DocFilters } from '../../../shared/ui/doc-filters';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { ask } from '../../../shared/utils/ask';
import { Choice } from '../../../shared/utils/catalog-labels';
import { DocFilterValue } from '../../../shared/utils/doc-query';
import { LoginSessionsStore, OPEN_ONLY, REMOTE_LOGOUT_HINT } from '../data/login-sessions.store';
import { clientText, endReasonLabel, sessionStatus } from '../data/staff-rules';

/** Phiên đăng nhập, đăng xuất từ xa (LoginSessionsView của máy quầy). */
@Component({
  selector: 'ob-login-sessions-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    ConfirmDialogModule,
    DrawerModule,
    TableModule,
    TagModule,
    TooltipModule,
    CanDirective,
    DocFilters,
    ListRow,
    ListView,
    PageHeader,
  ],
  providers: [LoginSessionsStore, ConfirmationService],
  templateUrl: './login-sessions-page.html',
})
export class LoginSessionsPage {
  protected readonly store = inject(LoginSessionsStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly list = this.store.list;
  protected readonly statuses: readonly Choice<string>[] = [
    { label: 'Đang đăng nhập', value: OPEN_ONLY },
  ];
  protected readonly date = formatDate;
  protected readonly clientText = clientText;
  protected readonly endReasonLabel = endReasonLabel;
  protected readonly sessionStatus = sessionStatus;
  protected readonly REMOTE_LOGOUT_HINT = REMOTE_LOGOUT_HINT;
  protected readonly selected = signal<LoginSessionDto | null>(null);
  protected readonly ending = signal(false);

  constructor() {
    void this.list.searchNow();
  }

  protected setFilters(patch: Partial<DocFilterValue>): void {
    void this.list.setFilters(patch);
  }

  protected async end(s: LoginSessionDto): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: 'Đăng xuất từ xa',
      message: `Đăng xuất phiên của ${s.employeeName} trên máy ${s.clientAddress ?? ''}? Nhân viên đó sẽ phải đăng nhập lại.`,
      acceptLabel: 'Đăng xuất',
      danger: true,
    });
    if (!ok) {
      return;
    }
    this.ending.set(true);
    const ended = await this.store.end(s);
    this.ending.set(false);
    if (ended) {
      this.selected.set(ended);
    }
  }
}
