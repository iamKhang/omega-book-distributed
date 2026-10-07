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

import { ClientReleaseControllerService } from '../../../core/api/endpoints/client-release-controller/client-release-controller.service';
import type {
  ClientPlatformPolicyDto,
  ClientReleaseAuditDto,
  ClientReleaseDetailDto,
  ClientReleaseDto,
  ClientReleaseOverviewDto,
  ClientUsageDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { Page, toPage } from '../../../shared/utils/local-page';
import {
  RELEASE_HISTORY_PAGE_SIZE,
  bundleProblem,
  keyText,
  minimumError,
  minimumSaved,
  platformName,
} from './release-rules';

interface ReleasesState {
  overview: ClientReleaseOverviewDto | null;
  releases: ClientReleaseDto[];
  loading: boolean;
  loadError: string | null;
  /** Bản đang chọn trong bảng (mã), chi tiết đầy đủ của nó. */
  selectedId: number | null;
  detail: ClientReleaseDetailDto | null;
  usage: ClientUsageDto[] | null;
  usageLoading: boolean;
  history: Page<ClientReleaseAuditDto> | null;
  historyLoading: boolean;
  /** Đang tải lên, phát hành, thu hồi, xoá, đặt phiên bản tối thiểu (nút khoá lại). */
  busy: boolean;
}

/**
 * Quản trị hệ thống › Phiên bản máy quầy (ClientReleasesView của máy quầy, quyền
 * CLIENT_RELEASE_MANAGE): bản phát hành cho trình tự cập nhật của máy quầy JavaFX (tải gói đã ký
 * lên, máy chủ kiểm bản kê, SHA-256 và chữ ký; phát hành, thu hồi, xoá bản nháp), phiên bản tối
 * thiểu theo nền tảng, số máy đang đăng nhập theo phiên bản, nhật ký. Bản web không bị phiên bản
 * tối thiểu chặn (tải lại trang là có bản mới).
 */
export const ReleasesStore = signalStore(
  withState<ReleasesState>({
    overview: null,
    releases: [],
    loading: false,
    loadError: null,
    selectedId: null,
    detail: null,
    usage: null,
    usageLoading: false,
    history: null,
    historyLoading: false,
    busy: false,
  }),
  withProps(() => ({
    _api: inject(ClientReleaseControllerService),
    _notifier: inject(Notifier),
    _requests: { load: 0, detail: 0, usage: 0, history: 0 },
  })),
  withComputed((store) => ({
    keyText: computed(() => {
      const overview = store.overview();
      return overview ? keyText(overview) : '';
    }),
    platforms: computed<ClientPlatformPolicyDto[]>(() => store.overview()?.platforms ?? []),
  })),
  withMethods((store) => {
    const api = store._api;
    const notifier = store._notifier;
    const options = { context: silentErrors() };

    async function showDetail(id: number): Promise<void> {
      const request = ++store._requests.detail;
      try {
        const detail = await firstValueFrom(api.clientReleaseGet(id, options));
        if (request === store._requests.detail && store.selectedId() === id) {
          patchState(store, { detail });
        }
      } catch (error) {
        if (request === store._requests.detail) {
          notifier.error('Không tải được chi tiết', toProblem(error).message);
        }
      }
    }

    /** Tải tổng quan (khoá, nền tảng) và danh sách; giữ bản đang chọn (hoặc chọn `select`). */
    async function load(select: number | null = null): Promise<void> {
      const request = ++store._requests.load;
      patchState(store, { loading: true, loadError: null });
      try {
        const [overview, releases] = await Promise.all([
          firstValueFrom(api.clientReleaseOverview(options)),
          firstValueFrom(api.clientReleaseList(undefined, options)),
        ]);
        if (request !== store._requests.load) {
          return;
        }
        patchState(store, { overview, releases });
        const keep = select ?? store.selectedId();
        if (keep !== null && releases.some((r) => r.releaseId === keep)) {
          patchState(store, { selectedId: keep });
          await showDetail(keep);
        } else {
          patchState(store, { selectedId: null, detail: null });
        }
      } catch (error) {
        if (request === store._requests.load) {
          const problem = toProblem(error);
          patchState(store, { loadError: describe(problem) });
          notifier.error('Không tải được bản phát hành', problem.message);
        }
      } finally {
        if (request === store._requests.load) {
          patchState(store, { loading: false });
        }
      }
    }

    async function loadUsage(): Promise<void> {
      const request = ++store._requests.usage;
      patchState(store, { usageLoading: true });
      try {
        const usage = await firstValueFrom(api.clientReleaseUsage(options));
        if (request === store._requests.usage) {
          patchState(store, { usage });
        }
      } catch (error) {
        if (request === store._requests.usage) {
          notifier.error('Không tải được số máy đang đăng nhập', toProblem(error).message);
        }
      } finally {
        if (request === store._requests.usage) {
          patchState(store, { usageLoading: false });
        }
      }
    }

    async function loadHistory(page: number): Promise<void> {
      if (page < 0) {
        return;
      }
      const request = ++store._requests.history;
      patchState(store, { historyLoading: true });
      try {
        const history = toPage<ClientReleaseAuditDto>(
          await firstValueFrom(
            api.clientReleaseHistory({ page, size: RELEASE_HISTORY_PAGE_SIZE }, options),
          ),
        );
        if (request === store._requests.history) {
          patchState(store, { history });
        }
      } catch (error) {
        if (request === store._requests.history) {
          notifier.error('Không tải được nhật ký', toProblem(error).message);
        }
      } finally {
        if (request === store._requests.history) {
          patchState(store, { historyLoading: false });
        }
      }
    }

    /** Chạy một thao tác; lỗi thì báo với tiêu đề `title` (như Dialogs.error của máy quầy). */
    async function act<T>(work: () => Promise<T>, title: string): Promise<T | null> {
      if (store.busy()) {
        return null;
      }
      patchState(store, { busy: true });
      try {
        return await work();
      } catch (error) {
        notifier.error(title, toProblem(error).message);
        return null;
      } finally {
        patchState(store, { busy: false });
      }
    }

    return {
      load,
      loadUsage,
      loadHistory,

      select(release: ClientReleaseDto | null): void {
        if (!release) {
          patchState(store, { selectedId: null, detail: null });
          store._requests.detail++;
          return;
        }
        if (release.releaseId !== store.selectedId()) {
          patchState(store, { selectedId: release.releaseId, detail: null });
        }
        void showDetail(release.releaseId);
      },

      /** Gửi gói lên máy chủ; xong thì chọn bản vừa tải. `false` nếu file sai hoặc máy chủ từ chối. */
      async upload(file: File): Promise<boolean> {
        const problem = bundleProblem(file, store.overview()?.maxBundleBytes ?? null);
        if (problem) {
          notifier.error('Gói phát hành không hợp lệ', problem);
          return false;
        }
        notifier.info(`Đang tải ${file.name} lên máy chủ…`);
        const result = await act(
          () => firstValueFrom(api.clientReleaseUpload({ file }, options)),
          'Gói phát hành không hợp lệ',
        );
        const r = result?.release;
        if (!r) {
          return false;
        }
        notifier.success(
          `Đã tải lên ${r.version} (${platformName(r.platform)}): ${r.signature === 'VERIFIED' ? 'chữ ký đúng' : 'chưa kiểm tra chữ ký'}. Bấm "Phát hành" để máy quầy cập nhật.`,
        );
        patchState(store, { selectedId: r.releaseId, detail: result });
        await load(r.releaseId);
        return true;
      },

      async publish(r: ClientReleaseDto): Promise<boolean> {
        const done = await act(
          () => firstValueFrom(api.clientReleasePublish(r.releaseId, options)),
          'Chưa phát hành được',
        );
        if (done) {
          notifier.success(`Đã phát hành ${r.version} cho ${platformName(r.platform)}`);
          await load();
        }
        return !!done;
      },

      async withdraw(r: ClientReleaseDto, reason: string): Promise<boolean> {
        const done = await act(
          () => firstValueFrom(api.clientReleaseWithdraw(r.releaseId, { reason }, options)),
          'Chưa thu hồi được',
        );
        if (done) {
          notifier.success(`Đã thu hồi ${r.version}`);
          await load();
        }
        return !!done;
      },

      async remove(r: ClientReleaseDto): Promise<boolean> {
        const done = await act(async () => {
          await firstValueFrom(api.clientReleaseDelete(r.releaseId, options));
          return true;
        }, 'Chưa xoá được');
        if (done) {
          notifier.success(`Đã xoá bản nháp ${r.version}`);
          patchState(store, { selectedId: null, detail: null });
          await load();
        }
        return !!done;
      },

      /**
       * Đặt phiên bản tối thiểu (trống: bỏ giới hạn). Trả lời nhắn lỗi để hiện trong hộp thoại,
       * `null` khi đã lưu.
       */
      async setMinimum(policy: ClientPlatformPolicyDto, text: string): Promise<string | null> {
        const local = minimumError(text, policy.latestVersion);
        if (local) {
          return local;
        }
        if (store.busy()) {
          return 'Đang xử lí, thử lại sau';
        }
        const minimum = text.trim() === '' ? undefined : text.trim();
        patchState(store, { busy: true });
        try {
          const result = await firstValueFrom(
            api.clientReleaseSetMinimum(policy.platform!, { minimumVersion: minimum }, options),
          );
          notifier.success(
            minimumSaved(
              policy.platformName ?? platformName(policy.platform),
              result.minimumVersion,
            ),
          );
          patchState(store, { busy: false });
          await load();
          return null;
        } catch (error) {
          patchState(store, { busy: false });
          return toProblem(error).message;
        }
      },
    };
  }),
);
