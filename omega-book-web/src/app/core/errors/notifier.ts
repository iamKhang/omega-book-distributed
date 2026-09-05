import { Injectable, inject } from '@angular/core';
import { MessageService } from 'primeng/api';

import { Problem } from './problem';

/** Thông báo nổi (toast) dùng chung; một chỗ để đổi thời gian hiện, vị trí. */
@Injectable({ providedIn: 'root' })
export class Notifier {
  private readonly messages = inject(MessageService);

  problem(problem: Problem): void {
    this.messages.add({
      severity: problem.status === 403 ? 'warn' : 'error',
      summary: problem.title,
      detail: problem.message,
      life: 6000,
      key: 'app',
    });
  }

  error(summary: string, detail?: string): void {
    this.messages.add({ severity: 'error', summary, detail, life: 6000, key: 'app' });
  }

  warn(summary: string, detail?: string): void {
    this.messages.add({ severity: 'warn', summary, detail, life: 5000, key: 'app' });
  }

  success(summary: string, detail?: string): void {
    this.messages.add({ severity: 'success', summary, detail, life: 3000, key: 'app' });
  }

  info(summary: string, detail?: string): void {
    this.messages.add({ severity: 'info', summary, detail, life: 4000, key: 'app' });
  }
}
