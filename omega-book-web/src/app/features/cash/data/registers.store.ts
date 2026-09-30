import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { RegisterControllerService } from '../../../core/api/endpoints/register-controller/register-controller.service';
import { StockControllerService } from '../../../core/api/endpoints/stock-controller/stock-controller.service';
import type { CashSettingsDto, RegisterDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatMoney } from '../../../shared/pipes/format';
import { StoreScope } from '../../../shared/utils/store-scope';
import { StoresList } from '../../../shared/utils/stores-list';

interface RegistersState {
  choices: { label: string; value: string }[];
  storesLoaded: boolean;
  storeId: string | null;
  registers: RegisterDto[];
  settings: CashSettingsDto | null;
  loading: boolean;
  error: string | null;
  /** Quầy đang sửa (`'new'`: thêm quầy), `null` khi đóng hộp thoại. */
  editing: RegisterDto | 'new' | null;
  saving: boolean;
}

/**
 * Quầy thu ngân (RegistersView của máy quầy): các quầy của một cửa hàng và ca đang mở, thêm/sửa
 * quầy, cài đặt quỹ (tiền lẻ để lại đầu ca, ngưỡng chênh lệch cần quản lý xác nhận).
 */
export const RegistersStore = signalStore(
  withState<RegistersState>({
    choices: [],
    storesLoaded: false,
    storeId: null,
    registers: [],
    settings: null,
    loading: false,
    error: null,
    editing: null,
    saving: false,
  }),
  withProps(() => {
    const notifier = inject(Notifier);
    return {
      _api: inject(RegisterControllerService),
      _notifier: notifier,
      _scope: inject(StoreScope),
      _access: inject(AccessService),
      _stores: new StoresList(inject(StockControllerService), notifier),
      _request: { n: 0 },
    };
  }),
  withComputed((store) => ({
    /** Có quyền quản lý quỹ ở một cửa hàng nào đó (hiện nút thêm, sửa). */
    manageAnywhere: computed(() => store._access.canAnywhere('CASH_MANAGE')),
    /** Có quyền quản lý quỹ ở cửa hàng đang chọn. */
    manage: computed(() => store._access.canAt('CASH_MANAGE', store.storeId())),
    settingsText: computed(() => {
      const s = store.settings();
      return s
        ? `Cửa hàng ${s.storeName}: tiền để lại mặc định ${formatMoney(s.openingFloat)}, chênh lệch từ ${formatMoney(s.varianceTolerance)} trở lên cần quản lý xác nhận.`
        : '';
    }),
  })),
  withMethods((store) => {
    const api = store._api;
    const notifier = store._notifier;
    const options = { context: silentErrors() };

    async function load(withSettings = true): Promise<void> {
      const storeId = store.storeId();
      const request = ++store._request.n;
      if (!storeId) {
        return;
      }
      patchState(store, { loading: true, error: null });
      try {
        const [registers, settings] = await Promise.all([
          firstValueFrom(api.registerList({ storeId }, options)),
          withSettings
            ? firstValueFrom(api.registerSettings(storeId, options))
            : Promise.resolve(store.settings()),
        ]);
        if (request === store._request.n) {
          patchState(store, { registers, settings, loading: false });
        }
      } catch (error) {
        if (request === store._request.n) {
          const problem = toProblem(error);
          patchState(store, { registers: [], loading: false, error: describe(problem) });
          notifier.error('Không tải được quầy thu ngân', problem.message);
        }
      }
    }

    return {
      load,

      async init(): Promise<void> {
        try {
          const stores = await store._stores.load();
          const seen = new Set<string>();
          const choices = [
            ...store._scope.choices('CASH_VIEW', stores),
            ...store._scope.choices('CASH_MANAGE', stores),
          ].filter((c) => !seen.has(c.value) && seen.add(c.value));
          const home = store._scope.home();
          const storeId = choices.some((c) => c.value === home)
            ? home
            : (choices[0]?.value ?? null);
          patchState(store, { choices, storeId, storesLoaded: true });
          await load();
        } catch (error) {
          patchState(store, { storesLoaded: true });
          notifier.error('Không tải được danh sách cửa hàng', toProblem(error).message);
        }
      },

      setStore(storeId: string | null): Promise<void> {
        patchState(store, { storeId, registers: [], settings: null });
        return load();
      },

      edit(register: RegisterDto | 'new'): void {
        patchState(store, { editing: register });
      },

      closeEdit(): void {
        patchState(store, { editing: null });
      },

      async saveRegister(name: string, active: boolean): Promise<boolean> {
        const editing = store.editing();
        const storeId = store.storeId();
        if (!editing || !storeId || store.saving()) {
          return false;
        }
        patchState(store, { saving: true });
        try {
          const request = { storeId, name: name.trim(), active };
          const saved =
            editing === 'new'
              ? await firstValueFrom(api.registerCreate(request, options))
              : await firstValueFrom(api.registerUpdate(editing.registerId!, request, options));
          notifier.success(`Đã lưu ${saved.name} (${saved.registerId})`);
          patchState(store, { editing: null });
          await load(false);
          return true;
        } catch (error) {
          notifier.error('Không lưu được quầy', toProblem(error).message);
          return false;
        } finally {
          patchState(store, { saving: false });
        }
      },

      async saveSettings(openingFloat: number | null, tolerance: number | null): Promise<boolean> {
        const storeId = store.storeId();
        if (!storeId || store.saving()) {
          return false;
        }
        if (openingFloat === null || openingFloat < 0) {
          notifier.warn('Tiền lẻ đầu ca không hợp lệ');
          return false;
        }
        if (tolerance === null || tolerance < 0) {
          notifier.warn('Ngưỡng chênh lệch không hợp lệ');
          return false;
        }
        patchState(store, { saving: true });
        try {
          const saved = await firstValueFrom(
            api.registerUpdateSettings(
              storeId,
              { openingFloat, varianceTolerance: tolerance },
              options,
            ),
          );
          if (store.storeId() === storeId) {
            patchState(store, { settings: saved });
          }
          notifier.success(`Đã lưu cài đặt quỹ của ${saved.storeName}`);
          return true;
        } catch (error) {
          notifier.error('Không lưu được cài đặt quỹ', toProblem(error).message);
          return false;
        } finally {
          patchState(store, { saving: false });
        }
      },
    };
  }),
);
