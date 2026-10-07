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
import { AdminControllerService } from '../../../core/api/endpoints/admin-controller/admin-controller.service';
import type { SystemSettingAuditDto, SystemSettingDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { Page, toPage } from '../../../shared/utils/local-page';
import { HISTORY_PAGE_SIZE, changedSettings, changesText, rangeError } from './settings-rules';

interface SettingsState {
  settings: SystemSettingDto[];
  /** Chữ trong từng ô (theo khoá tham số). */
  inputs: Record<string, string>;
  errors: Record<string, string>;
  loading: boolean;
  loadError: string | null;
  saving: boolean;
  history: Page<SystemSettingAuditDto> | null;
  historyLoading: boolean;
}

function inputsOf(settings: readonly SystemSettingDto[]): Record<string, string> {
  return Object.fromEntries(settings.map((s) => [s.key!, String(s.value)]));
}

/**
 * Quản trị hệ thống › Cài đặt hệ thống (SystemSettingsView của máy quầy, quyền SYSTEM_SETTINGS):
 * tham số nghiệp vụ theo nhóm, có đơn vị, giới hạn, mặc định; lưu là có hiệu lực ngay ở máy chủ.
 * Thẻ "Lịch sử thay đổi" ghi ai đổi gì.
 */
export const SettingsStore = signalStore(
  withState<SettingsState>({
    settings: [],
    inputs: {},
    errors: {},
    loading: false,
    loadError: null,
    saving: false,
    history: null,
    historyLoading: false,
  }),
  withProps(() => ({
    _api: inject(AdminControllerService),
    _notifier: inject(Notifier),
    _access: inject(AccessService),
    _requests: { load: 0, history: 0 },
  })),
  withComputed((store) => ({
    canEdit: computed(() => store._access.canAnywhere('SYSTEM_SETTINGS')),
    changed: computed(() => changedSettings(store.settings(), store.inputs())),
  })),
  withComputed((store) => ({
    changesText: computed(() => changesText(Object.keys(store.changed()).length)),
  })),
  withMethods((store) => {
    const options = { context: silentErrors() };
    const show = (settings: SystemSettingDto[]) =>
      patchState(store, { settings, inputs: inputsOf(settings), errors: {} });

    function setInput(key: string, text: string): void {
      const errors = { ...store.errors() };
      delete errors[key];
      patchState(store, { inputs: { ...store.inputs(), [key]: text }, errors });
    }

    async function loadHistory(page: number): Promise<void> {
      if (page < 0) {
        return;
      }
      const request = ++store._requests.history;
      patchState(store, { historyLoading: true });
      try {
        const result = toPage<SystemSettingAuditDto>(
          await firstValueFrom(
            store._api.adminSettingsHistory({ page, size: HISTORY_PAGE_SIZE }, options),
          ),
        );
        if (request === store._requests.history) {
          patchState(store, { history: result });
        }
      } catch (error) {
        if (request === store._requests.history) {
          store._notifier.error('Không tải được lịch sử thay đổi', toProblem(error).message);
        }
      } finally {
        if (request === store._requests.history) {
          patchState(store, { historyLoading: false });
        }
      }
    }

    return {
      loadHistory,

      async load(): Promise<void> {
        const request = ++store._requests.load;
        patchState(store, { loading: true, loadError: null });
        try {
          const settings = await firstValueFrom(store._api.adminSettings(options));
          if (request === store._requests.load) {
            show(settings);
          }
        } catch (error) {
          if (request === store._requests.load) {
            const problem = toProblem(error);
            patchState(store, { loadError: describe(problem) });
            store._notifier.error('Không tải được cài đặt hệ thống', problem.message);
          }
        } finally {
          if (request === store._requests.load) {
            patchState(store, { loading: false });
          }
        }
      },

      setInput,

      /** "Dùng mặc định": đặt ô về giá trị mặc định (chưa lưu). */
      useDefault(s: SystemSettingDto): void {
        setInput(s.key!, String(s.defaultValue));
      },

      /** Bỏ mọi thay đổi chưa lưu. */
      discard(): void {
        show(store.settings());
      },

      /** Kiểm mọi ô; trả các thay đổi hợp lệ, `null` nếu còn ô sai (lỗi hiện dưới ô). */
      validate(): Record<string, number> | null {
        const errors: Record<string, string> = {};
        for (const s of store.settings()) {
          const message = rangeError(s, store.inputs()[s.key!] ?? '');
          if (message) {
            errors[s.key!] = message;
          }
        }
        patchState(store, { errors });
        return Object.keys(errors).length > 0 ? null : store.changed();
      },

      /** Gửi các thay đổi; lỗi theo tham số của máy chủ hiện dưới ô. */
      async save(values: Record<string, number>): Promise<boolean> {
        if (store.saving()) {
          return false;
        }
        patchState(store, { saving: true });
        try {
          const saved = await firstValueFrom(store._api.adminUpdateSettings({ values }, options));
          show(saved);
          store._notifier.success(`Đã lưu ${Object.keys(values).length} thay đổi cài đặt hệ thống`);
          if (store.history()) {
            void loadHistory(0);
          }
          return true;
        } catch (error) {
          const problem = toProblem(error);
          const fields = Object.entries(problem.fieldErrors).filter(([key]) =>
            store.settings().some((s) => s.key === key),
          );
          if (fields.length > 0) {
            patchState(store, { errors: Object.fromEntries(fields) });
          } else {
            store._notifier.error('Không lưu được cài đặt', problem.message);
          }
          return false;
        } finally {
          patchState(store, { saving: false });
        }
      },
    };
  }),
);
