import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TooltipModule } from 'primeng/tooltip';

import { AccessService } from '../access/access.service';
import { DeviceService, deviceLabel } from './device.service';

/** Chỉ báo quầy của máy này trên thanh trên cùng; người có quyền DEVICE_MANAGE bấm để đăng kí. */
@Component({
  selector: 'ob-device-indicator',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, TooltipModule],
  template: `
    @if (canManage()) {
      <a
        [class]="tone()"
        routerLink="/admin/devices"
        data-testid="device-indicator"
        [pTooltip]="hint()"
        tooltipPosition="bottom"
      >
        <i class="pi pi-desktop" aria-hidden="true"></i>
        <span>{{ label() }}</span>
      </a>
    } @else {
      <span
        [class]="tone()"
        data-testid="device-indicator"
        [pTooltip]="hint()"
        tooltipPosition="bottom"
      >
        <i class="pi pi-desktop" aria-hidden="true"></i>
        <span>{{ label() }}</span>
      </span>
    }
  `,
})
export class DeviceIndicator {
  private readonly devices = inject(DeviceService);
  private readonly access = inject(AccessService);

  protected readonly canManage = computed(() => this.access.canAnywhere('DEVICE_MANAGE'));
  protected readonly label = computed(() =>
    this.devices.unavailable() ? 'Không rõ quầy' : deviceLabel(this.devices.current()),
  );
  protected readonly tone = computed(() => {
    switch (this.devices.status()) {
      case 'ACTIVE':
        return 'ob-chip ob-chip-success';
      case 'REVOKED':
      case 'REGISTER_INACTIVE':
        return 'ob-chip ob-chip-danger';
      default:
        return 'ob-chip ob-chip-muted';
    }
  });
  protected readonly hint = computed(() => {
    const device = this.devices.device();
    if (this.devices.status() === 'ACTIVE' && device) {
      return `Máy "${device.name}" là ${device.registerName} (${device.registerId}) của ${device.storeName}`;
    }
    return this.canManage()
      ? 'Bấm để đăng kí máy này làm quầy thu ngân'
      : 'Muốn mở ca trên máy này, nhờ quản lý đăng kí máy làm quầy thu ngân';
  });
}
