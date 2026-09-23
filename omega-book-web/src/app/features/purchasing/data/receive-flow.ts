import { signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { PurchaseOrderControllerService } from '../../../core/api/endpoints/purchase-order-controller/purchase-order-controller.service';
import type { PurchaseOrderDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { orderStatusLabel } from '../../../shared/utils/stock-text';

/**
 * Nhận hàng theo một đơn (ReceiveFlow của máy quầy): tải lại đơn mới nhất từ máy chủ (số đã nhận có
 * thể vừa đổi ở máy khác) rồi mở hộp thoại nhận hàng. Đơn vừa bị huỷ, đóng hoặc nhận đủ ở máy khác
 * thì báo, không mở bảng nhận trên số liệu cũ. Dùng chung cho Đơn đặt hàng và Phiếu nhập kho.
 */
export class ReceiveFlow {
  /** Đơn đang mở hộp thoại nhận hàng. */
  readonly order = signal<PurchaseOrderDto | null>(null);
  readonly opening = signal(false);

  constructor(
    private readonly api: PurchaseOrderControllerService,
    private readonly notifier: Notifier,
  ) {}

  async start(purchaseOrderId: string): Promise<void> {
    if (this.opening() || this.order()) {
      return;
    }
    this.opening.set(true);
    try {
      const order = await firstValueFrom(
        this.api.purchaseOrderGet(purchaseOrderId, { context: silentErrors() }),
      );
      if (order.status !== 'ORDERED' && order.status !== 'RECEIVING') {
        this.notifier.warn(
          `Đơn ${order.purchaseOrderId} không còn chờ giao (${orderStatusLabel(order.status)})`,
        );
        return;
      }
      if (!(order.lines ?? []).some((line) => line.remainingQuantity > 0)) {
        this.notifier.warn('Nhận hàng', `Đơn ${order.purchaseOrderId} đã nhận đủ hàng`);
        return;
      }
      this.order.set(order);
    } catch (error) {
      this.notifier.error('Không tải được đơn đặt hàng', toProblem(error).message);
    } finally {
      this.opening.set(false);
    }
  }

  close(): void {
    this.order.set(null);
  }
}
