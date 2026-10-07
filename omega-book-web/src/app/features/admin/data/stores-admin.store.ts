import { inject } from '@angular/core';
import { signalStore, withMethods, withProps } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../../../core/access/access.service';
import { AdminControllerService } from '../../../core/api/endpoints/admin-controller/admin-controller.service';
import type {
  StoreAdminDto,
  StoreAuditDto,
  StoreDeactivationDto,
  StoreRequest,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { localPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { filterStores } from './store-rules';

/** Cửa hàng và nhật ký của nó (mới nhất trước), như StoresView.StoreDetail. */
export interface StoreDetail {
  readonly store: StoreAdminDto;
  readonly history: readonly StoreAuditDto[];
}

export interface StoreFilters {
  /** `null`: tất cả; `true` đang hoạt động; `false` ngừng hoạt động. */
  readonly active: boolean | null;
}

/** Kết quả xem trước khi ngừng hoạt động: chưa ngừng được (còn việc dở) hoặc hỏi xác nhận. */
export type DeactivationCheck =
  | { readonly allowed: false; readonly preview: StoreDeactivationDto }
  | { readonly allowed: true; readonly preview: StoreDeactivationDto };

/**
 * Quản trị hệ thống › Cửa hàng (StoresView của máy quầy, quyền STORE_MANAGE): danh sách lọc trên
 * máy (máy chủ trả mọi cửa hàng), chi tiết kèm nhật ký, thêm (máy chủ tự tạo "Quầy 1", cài đặt
 * quỹ, dòng tồn kho), sửa, ngừng hoạt động (máy chủ chặn khi còn việc dở), cho hoạt động lại.
 */
export const StoresAdminStore = signalStore(
  withProps(() => {
    const api = inject(AdminControllerService);
    const notifier = inject(Notifier);
    const options = { context: silentErrors() };
    const list = new PagedList<StoreAdminDto, StoreFilters>(
      async (query, page, size) =>
        localPage(
          filterStores(
            await firstValueFrom(api.adminStores(options)),
            query.text,
            query.filters.active,
          ),
          page,
          size,
        ),
      { active: null },
    );
    const load = async (storeId: string): Promise<StoreDetail> => {
      const [store, history] = await Promise.all([
        firstValueFrom(api.adminStore(storeId, options)),
        firstValueFrom(api.adminStoreHistory(storeId, options)),
      ]);
      return { store, history };
    };
    const detail = new DocumentDetail<StoreDetail>(load, (d) => d.store.storeId, list, notifier);
    return {
      _api: api,
      _notifier: notifier,
      _access: inject(AccessService),
      _options: options,
      _load: load,
      list,
      detail,
    };
  }),
  withMethods((store) => ({
    /** Có quyền quản trị cửa hàng (thêm, sửa, ngừng, cho hoạt động lại). */
    canManage(): boolean {
      return store._access.canAnywhere('STORE_MANAGE');
    },

    /** Thêm hoặc sửa; trả cửa hàng đã lưu, lỗi thì ném để biểu mẫu hiện dưới ô. */
    async save(editing: StoreAdminDto | null, request: StoreRequest): Promise<StoreAdminDto> {
      const saved = await firstValueFrom(
        editing
          ? store._api.adminUpdateStore(editing.storeId!, request, store._options)
          : store._api.adminCreateStore(request, store._options),
      );
      if (editing) {
        store._notifier.success(`Đã cập nhật cửa hàng ${saved.storeId}`);
        const history = store.detail.selected()?.history ?? [];
        store.detail.display({ store: saved, history });
        void store.list.reload();
        void store.detail.refresh(saved.storeId!);
      } else {
        store._notifier.success(
          `Đã thêm cửa hàng ${saved.name} (${saved.storeId}) với quầy ${saved.storeId}-Q1`,
        );
        await store.list.searchFor(saved.storeId!);
        void store.detail.show(saved.storeId!);
      }
      return saved;
    },

    /** Xem trước việc còn dở trước khi ngừng hoạt động; lỗi thì báo, trả `null`. */
    async checkDeactivation(storeId: string): Promise<DeactivationCheck | null> {
      try {
        const preview = await firstValueFrom(store._api.adminDeactivation(storeId, store._options));
        return (preview.blockers ?? []).length > 0
          ? { allowed: false, preview }
          : { allowed: true, preview };
      } catch (error) {
        store._notifier.error('Không kiểm tra được cửa hàng', toProblem(error).message);
        return null;
      }
    },

    /** Ngừng hoạt động / cho hoạt động lại; xong thì đọc lại chi tiết và danh sách. */
    setActive(s: StoreAdminDto, active: boolean): Promise<StoreDetail | null> {
      const id = s.storeId!;
      return store.detail.act(
        id,
        async () => {
          await firstValueFrom(store._api.adminSetStoreStatus(id, { active }, store._options));
          return store._load(id);
        },
        active ? `Đã cho ${s.name} hoạt động lại` : `Đã ngừng hoạt động ${s.name}`,
        active ? 'Không cho hoạt động lại được' : 'Không ngừng hoạt động được',
      );
    },
  })),
);
