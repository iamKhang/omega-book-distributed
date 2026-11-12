import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, firstValueFrom, tap } from 'rxjs';

import { DeviceControllerService } from '../api/endpoints/device-controller/device-controller.service';
import type { CurrentDeviceDto, DeviceDto, RegisterDeviceRequest } from '../api/model';
import { silentErrors } from '../errors/http-context';

/**
 * Quầy của trình duyệt này (kế hoạch mục 6.3). Mã máy nằm trong cookie HttpOnly do máy chủ đặt khi
 * quản lý đăng kí, JavaScript không đọc được; trang chỉ hỏi máy chủ "máy này là quầy nào".
 */
@Injectable({ providedIn: 'root' })
export class DeviceService {
  private readonly api = inject(DeviceControllerService);
  private readonly state = signal<CurrentDeviceDto | null>(null);
  private readonly failed = signal(false);

  readonly current = this.state.asReadonly();
  /** Không hỏi được máy chủ (mạng lỗi). */
  readonly unavailable = this.failed.asReadonly();
  readonly status = computed(() => this.state()?.status ?? null);
  readonly device = computed(() => this.state()?.device ?? null);
  readonly registered = computed(() => this.state()?.status === 'ACTIVE');

  async refresh(): Promise<void> {
    try {
      this.state.set(await firstValueFrom(this.api.deviceCurrent({ context: silentErrors() })));
      this.failed.set(false);
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        this.state.set(null);
        return;
      }
      this.failed.set(true);
    }
  }

  /** Đăng kí trình duyệt này làm quầy; máy chủ đặt cookie mã máy, rồi đọc lại trạng thái. */
  register(request: RegisterDeviceRequest): Observable<DeviceDto> {
    return this.api
      .deviceRegister(request, { context: silentErrors() })
      .pipe(tap(() => void this.refresh()));
  }

  clear(): void {
    this.state.set(null);
    this.failed.set(false);
  }
}

/** Mô tả ngắn cho chỉ báo trên thanh trên cùng. */
export function deviceLabel(current: CurrentDeviceDto | null): string {
  switch (current?.status) {
    case 'ACTIVE':
      return `${current.device?.registerName ?? 'Quầy'} · ${current.device?.storeId ?? ''}`;
    case 'REVOKED':
      return 'Máy đã bị thu hồi';
    case 'REGISTER_INACTIVE':
      return 'Quầy đã ngưng';
    case 'NOT_REGISTERED':
      return 'Máy chưa đăng kí quầy';
    default:
      return 'Đang kiểm tra máy...';
  }
}
