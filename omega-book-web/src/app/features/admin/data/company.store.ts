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
import type { CompanyInfoDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { splitServerErrors } from '../../../shared/utils/field-errors';
import {
  COMPANY_FIELDS,
  CompanyFormValue,
  companyDirty,
  companyFormOf,
  companyRequest,
  companyStatus,
  editedCompany,
  letterhead,
  validateCompany,
} from './company-rules';
import type { FieldErrors } from './store-rules';

interface CompanyState {
  saved: CompanyInfoDto | null;
  value: CompanyFormValue;
  errors: FieldErrors;
  loading: boolean;
  loadError: string | null;
  saving: boolean;
}

/**
 * Quản trị hệ thống › Thông tin doanh nghiệp (CompanyInfoView của máy quầy, quyền
 * SYSTEM_SETTINGS): tên, khẩu hiệu, mã số thuế, địa chỉ trụ sở, hotline, website, lời chào cuối
 * hoá đơn. Máy chủ in các dòng này trên hoá đơn, phiếu đổi trả, phiếu quỹ, phiếu voucher (PDF dựng
 * ở máy chủ nên bản in từ web, JavaFX, Swing đổi cùng lúc).
 */
export const CompanyStore = signalStore(
  withState<CompanyState>({
    saved: null,
    value: companyFormOf(null),
    errors: {},
    loading: true,
    loadError: null,
    saving: false,
  }),
  withProps(() => ({
    _api: inject(AdminControllerService),
    _notifier: inject(Notifier),
    _access: inject(AccessService),
  })),
  withComputed((store) => ({
    canEdit: computed(() => store._access.canAnywhere('SYSTEM_SETTINGS')),
    dirty: computed(() => companyDirty(store.saved(), store.value())),
    /** Bản xem trước đầu, cuối hoá đơn theo các ô đang gõ. */
    preview: computed(() => letterhead(editedCompany(store.value()))),
  })),
  withComputed((store) => ({
    status: computed(() => companyStatus(store.loading() && !store.saved(), store.dirty())),
  })),
  withMethods((store) => {
    const options = { context: silentErrors() };
    const show = (company: CompanyInfoDto | null) =>
      patchState(store, { saved: company, value: companyFormOf(company), errors: {} });
    return {
      async load(): Promise<void> {
        patchState(store, { loading: true, loadError: null });
        try {
          show(await firstValueFrom(store._api.adminCompany(options)));
        } catch (error) {
          const problem = toProblem(error);
          patchState(store, { loadError: describe(problem) });
          store._notifier.error('Không tải được thông tin doanh nghiệp', problem.message);
        } finally {
          patchState(store, { loading: false });
        }
      },

      patch(field: keyof CompanyFormValue, text: string): void {
        const errors = { ...store.errors() };
        delete errors[field];
        patchState(store, { value: { ...store.value(), [field]: text }, errors });
      },

      discard(): void {
        show(store.saved());
      },

      async save(): Promise<boolean> {
        if (store.saving() || store.loading()) {
          return false;
        }
        const errors = validateCompany(store.value());
        patchState(store, { errors });
        if (Object.keys(errors).length > 0) {
          return false;
        }
        if (!store.dirty()) {
          store._notifier.info('Không có thay đổi nào để lưu');
          return false;
        }
        patchState(store, { saving: true });
        try {
          show(
            await firstValueFrom(
              store._api.adminUpdateCompany(companyRequest(store.value()), options),
            ),
          );
          store._notifier.success(
            'Đã lưu thông tin doanh nghiệp; phiếu in từ bây giờ dùng thông tin mới',
          );
          return true;
        } catch (error) {
          const split = splitServerErrors(error, COMPANY_FIELDS);
          if (Object.keys(split.fields).length > 0) {
            patchState(store, { errors: split.fields });
          } else {
            store._notifier.error(
              'Không lưu được thông tin doanh nghiệp',
              toProblem(error).message,
            );
          }
          return false;
        } finally {
          patchState(store, { saving: false });
        }
      },
    };
  }),
);
