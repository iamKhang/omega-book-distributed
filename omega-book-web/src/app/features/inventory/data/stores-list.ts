import { signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type { StoreDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';

/**
 * Danh sách cửa hàng của chuỗi (`/api/stock/stores`) cho bộ lọc, tên cửa hàng trong bảng và chọn
 * cửa hàng nhận chuyển kho. Tải một lần khi màn hình mở; lỗi chỉ báo, không chặn màn hình.
 */
export class StoresList {
  readonly stores = signal<readonly StoreDto[]>([]);
  private loaded: Promise<readonly StoreDto[]> | null = null;

  constructor(
    private readonly api: StockControllerService,
    private readonly notifier: Notifier,
    private readonly names: Map<string, string> = new Map(),
  ) {}

  /** Tải (một lần); trả về danh sách hoặc ném lỗi. */
  load(): Promise<readonly StoreDto[]> {
    if (!this.loaded) {
      this.loaded = firstValueFrom(this.api.stockStores({ context: silentErrors() })).then(
        (stores) => {
          this.stores.set(stores);
          return stores;
        },
        (error) => {
          this.loaded = null;
          throw error;
        },
      );
    }
    return this.loaded;
  }

  /** Như {@link load} nhưng chỉ báo lỗi ("Không tải được danh sách cửa hàng: ..."). */
  async loadQuietly(): Promise<void> {
    try {
      await this.load();
    } catch (error) {
      this.notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
    }
  }

  /** Tên cửa hàng theo mã (chưa tải thì là mã). */
  name(storeId: string | null | undefined): string {
    if (!storeId) {
      return '';
    }
    return (
      this.stores().find((s) => s.storeId === storeId)?.name ?? this.names.get(storeId) ?? storeId
    );
  }
}
