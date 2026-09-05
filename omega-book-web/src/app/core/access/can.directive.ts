import { Directive, TemplateRef, ViewContainerRef, effect, inject, input } from '@angular/core';

import type { Permission } from '../api/model';
import { AccessService } from './access.service';

/**
 * Hiện phần tử khi có quyền (một quyền hoặc một trong danh sách), ẩn khi không:
 * `<button *obCan="'SALE_CREATE'">`, `<a *obCan="['EMPLOYEE_VIEW', 'ACCESS_ASSIGN']; else none">`.
 * Có `obCanStore` thì kiểm quyền tại cửa hàng đó (canAt). Chỉ để ẩn hiện: máy chủ kiểm quyền thật.
 */
@Directive({ selector: '[obCan]' })
export class CanDirective {
  private readonly access = inject(AccessService);
  private readonly template = inject(TemplateRef<unknown>);
  private readonly container = inject(ViewContainerRef);

  readonly obCan = input.required<Permission | readonly Permission[]>();
  readonly obCanStore = input<string | null | undefined>(undefined);
  readonly obCanElse = input<TemplateRef<unknown> | null>(null);

  private shown: 'main' | 'else' | null = null;

  constructor() {
    effect(() => {
      const wanted = this.obCan();
      const list: readonly Permission[] = typeof wanted === 'string' ? [wanted] : wanted;
      const store = this.obCanStore();
      const allowed =
        store === undefined
          ? this.access.canAny(list)
          : list.some((permission) => this.access.canAt(permission, store));
      const next = allowed ? 'main' : this.obCanElse() ? 'else' : null;
      if (next === this.shown) {
        return;
      }
      this.container.clear();
      const elseTemplate = this.obCanElse();
      if (next === 'main') {
        this.container.createEmbeddedView(this.template);
      } else if (next === 'else' && elseTemplate) {
        this.container.createEmbeddedView(elseTemplate);
      }
      this.shown = next;
    });
  }
}
