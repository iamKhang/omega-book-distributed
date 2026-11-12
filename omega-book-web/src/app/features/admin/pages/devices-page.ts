import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  linkedSignal,
  signal,
} from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormField, form, maxLength } from '@angular/forms/signals';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { ToggleSwitchModule } from 'primeng/toggleswitch';
import { FormsModule } from '@angular/forms';
import { of } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { DeviceControllerService } from '../../../core/api/endpoints/device-controller/device-controller.service';
import { RegisterControllerService } from '../../../core/api/endpoints/register-controller/register-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type { DeviceDto, RegisterDto, StoreDto } from '../../../core/api/model';
import { DeviceService, deviceLabel } from '../../../core/device/device.service';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { ViDatePipe } from '../../../shared/pipes/vi-date.pipe';
import { EmptyState, ErrorState, LoadingState } from '../../../shared/ui/states';
import { Badge } from '../../../shared/ui/badge';
import { PageHeader } from '../../../shared/ui/page-header';
import { Section } from '../../../shared/ui/section';

interface RegisterForm {
  storeId: string;
  registerId: string;
  name: string;
}

/**
 * Máy quầy web (kế hoạch mục 6.3): quản lý đăng kí trình duyệt đang dùng làm một quầy thu ngân,
 * xem và thu hồi các máy đã đăng kí. Quyền DEVICE_MANAGE tại cửa hàng của quầy.
 */
@Component({
  selector: 'ob-devices-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormField,
    FormsModule,
    ButtonModule,
    ConfirmDialogModule,
    InputTextModule,
    MessageModule,
    SelectModule,
    TableModule,
    TagModule,
    ToggleSwitchModule,
    ViDatePipe,
    Badge,
    PageHeader,
    Section,
    LoadingState,
    EmptyState,
    ErrorState,
  ],
  providers: [ConfirmationService],
  templateUrl: './devices-page.html',
  styleUrl: './devices-page.css',
})
export class DevicesPage {
  private readonly access = inject(AccessService);
  private readonly devicesApi = inject(DeviceControllerService);
  private readonly registersApi = inject(RegisterControllerService);
  private readonly storesApi = inject(StockControllerService);
  private readonly confirm = inject(ConfirmationService);
  private readonly notifier = inject(Notifier);
  protected readonly device = inject(DeviceService);

  protected readonly thisDevice = computed(() => deviceLabel(this.device.current()));

  /** Cửa hàng người dùng đăng kí, xem máy được (quyền DEVICE_MANAGE tại đó). */
  protected readonly allStores = rxResource({
    stream: () => this.storesApi.stockStores({ context: silentErrors() }),
  });
  protected readonly stores = computed<StoreDto[]>(() =>
    (this.allStores.value() ?? []).filter(
      (store) => store.active !== false && this.access.canAt('DEVICE_MANAGE', store.storeId),
    ),
  );

  protected readonly model = signal<RegisterForm>({ storeId: '', registerId: '', name: '' });
  protected readonly registerForm = form(this.model, (path) => {
    maxLength(path.name, 100);
  });
  protected readonly registerError = signal<string | null>(null);
  protected readonly fieldErrors = signal<Record<string, string>>({});
  protected readonly saving = signal(false);

  protected readonly registers = rxResource({
    params: () => this.model().storeId,
    stream: ({ params: storeId }) =>
      storeId
        ? this.registersApi.registerList({ storeId }, { context: silentErrors() })
        : of([] as RegisterDto[]),
  });
  protected readonly activeRegisters = computed(() =>
    (this.registers.value() ?? []).filter((r) => r.active),
  );

  /** Bộ lọc danh sách: cửa hàng (rỗng: mọi cửa hàng quản lý), kể cả máy đã thu hồi. */
  protected readonly filterStore = linkedSignal<string>(() => '');
  protected readonly includeRevoked = signal(false);
  protected readonly list = rxResource({
    params: () => ({ storeId: this.filterStore(), includeRevoked: this.includeRevoked() }),
    stream: ({ params }) =>
      this.devicesApi.deviceList(
        { storeId: params.storeId || undefined, includeRevoked: params.includeRevoked },
        { context: silentErrors() },
      ),
  });
  protected readonly listError = computed(() => {
    const error = this.list.error();
    return error ? describe(toProblem(error)) : null;
  });

  constructor() {
    // Chọn sẵn cửa hàng gốc (hoặc cửa hàng duy nhất), quầy đầu tiên, tên máy gợi ý.
    effect(() => {
      const stores = this.stores();
      if (this.model().storeId || stores.length === 0) {
        return;
      }
      const home = this.access.access().homeStoreId;
      const preferred = stores.find((s) => s.storeId === home) ?? stores[0];
      this.model.update((m) => ({ ...m, storeId: preferred.storeId ?? '' }));
    });
    effect(() => {
      const registers = this.activeRegisters();
      const current = this.model();
      if (registers.length > 0 && !registers.some((r) => r.registerId === current.registerId)) {
        const first = registers[0];
        this.model.update((m) => ({
          ...m,
          registerId: first.registerId ?? '',
          name: m.name || `Máy ${first.name ?? first.registerId}`,
        }));
      }
    });
    void this.device.refresh();
  }

  protected onStoreChange(storeId: string): void {
    this.model.update((m) => ({ ...m, storeId, registerId: '' }));
  }

  protected onRegisterChange(registerId: string): void {
    this.model.update((m) => ({ ...m, registerId }));
  }

  protected submit(event?: Event): void {
    event?.preventDefault();
    const value = this.model();
    const errors: Record<string, string> = {};
    if (!value.registerId) errors['registerId'] = 'Vui lòng chọn quầy';
    if (!value.name.trim()) errors['name'] = 'Vui lòng đặt tên cho máy';
    this.fieldErrors.set(errors);
    this.registerError.set(null);
    if (Object.keys(errors).length > 0 || this.saving()) {
      return;
    }
    const replacing = this.device.status() === 'ACTIVE';
    const run = () => {
      this.saving.set(true);
      this.device.register({ registerId: value.registerId, name: value.name.trim() }).subscribe({
        next: (device) => {
          this.saving.set(false);
          this.notifier.success(
            'Đã đăng kí máy',
            `Trình duyệt này là ${device.registerName} (${device.registerId}) của ${device.storeName}`,
          );
          this.list.reload();
        },
        error: (error: unknown) => {
          this.saving.set(false);
          const problem = toProblem(error);
          this.fieldErrors.set(problem.fieldErrors);
          if (
            !(error instanceof HttpErrorResponse) ||
            Object.keys(problem.fieldErrors).length === 0
          ) {
            this.registerError.set(describe(problem));
          }
        },
      });
    };
    if (replacing) {
      this.confirm.confirm({
        header: 'Đăng kí lại máy này',
        message: `Máy đang là ${this.thisDevice()}. Đăng kí lại sẽ thu hồi đăng kí cũ.`,
        acceptLabel: 'Đăng kí lại',
        rejectLabel: 'Huỷ',
        rejectButtonStyleClass: 'p-button-secondary p-button-text',
        accept: run,
      });
    } else {
      run();
    }
  }

  protected revoke(device: DeviceDto): void {
    this.confirm.confirm({
      header: 'Thu hồi máy quầy',
      message: `Thu hồi "${device.name}" (${device.registerName}, ${device.storeName})? Trình duyệt đó sẽ không mở, kết ca được nữa cho tới khi đăng kí lại.`,
      acceptLabel: 'Thu hồi',
      acceptButtonStyleClass: 'p-button-danger',
      rejectLabel: 'Huỷ',
      rejectButtonStyleClass: 'p-button-secondary p-button-text',
      accept: () =>
        this.devicesApi.deviceRevoke(device.deviceId).subscribe({
          next: () => {
            this.notifier.success('Đã thu hồi máy', device.name);
            this.list.reload();
            void this.device.refresh();
          },
        }),
    });
  }

  protected isThisDevice(device: DeviceDto): boolean {
    return this.device.device()?.deviceId === device.deviceId && this.device.status() === 'ACTIVE';
  }
}
