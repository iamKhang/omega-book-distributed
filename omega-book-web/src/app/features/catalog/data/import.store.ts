import { HttpResponse } from '@angular/common/http';
import { DOCUMENT } from '@angular/common';
import { InjectionToken, Provider, computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { ConfirmationService } from 'primeng/api';
import { firstValueFrom } from 'rxjs';

import { ProductImportControllerService } from '../../../core/api/endpoints/product-import-controller/product-import-controller.service';
import type { ProductImportDto, ProductImportRowDto } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { Question, ask } from '../../../shared/utils/ask';
import { saveBlob, saveResponse } from '../../../shared/utils/files';
import {
  BOOK_SHEET,
  ImportFilter,
  STATIONERY_SHEET,
  committable,
  confirmText,
  counts,
  errorFileName,
  fileProblem,
  hasErrors,
  invalidFileText,
  megabytes,
  rowsOf,
} from './import-preview';

/** Hỏi người dùng (thay được trong test); nơi dùng cung cấp, xem {@link provideImportAsk}. */
export const IMPORT_ASK = new InjectionToken<(question: Question) => Promise<boolean>>(
  'IMPORT_ASK',
);

/** Hỏi qua hộp xác nhận PrimeNG của màn hình (ConfirmationService của trang). */
export function provideImportAsk(): Provider {
  return {
    provide: IMPORT_ASK,
    useFactory: () => {
      const confirmation = inject(ConfirmationService);
      return (question: Question) => ask(confirmation, question);
    },
  };
}

export type ImportStep = 'FILE' | 'PREVIEW' | 'RESULT';

interface ImportState {
  current: ProductImportDto | null;
  filter: ImportFilter;
  sheet: string;
  selected: ProductImportRowDto | null;
  /** Đang làm gì ("Đang tải lên..."), `null` khi rảnh. */
  busy: string | null;
  /** Lỗi file ở bước 1. */
  fileMessage: string | null;
  /** Thông báo dưới phần xem trước (lỗi cả file khi đang xem lần khác, kết quả ghi...). */
  notice: { text: string; tone: 'info' | 'warn' | 'danger' } | null;
  /** Đã thêm ít nhất một sản phẩm (để màn hình Sản phẩm tải lại khi đóng). */
  createdAny: boolean;
}

const INITIAL: ImportState = {
  current: null,
  filter: 'ALL',
  sheet: BOOK_SHEET,
  selected: null,
  busy: null,
  fileMessage: null,
  notice: null,
  createdAny: false,
};

/**
 * Trình nhập sản phẩm từ Excel (ImportWizard của máy quầy): tải file mẫu, tải file lên để máy chủ
 * kiểm tra, xem trước từng dòng, ghi các dòng hợp lệ, tải file lỗi, huỷ. Các câu hỏi xác nhận và
 * cách xử lí lỗi giống máy quầy.
 */
export const ImportStore = signalStore(
  withState<ImportState>(INITIAL),
  withProps(() => ({
    _api: inject(ProductImportControllerService),
    _notifier: inject(Notifier),
    _ask: inject(IMPORT_ASK),
    _document: inject(DOCUMENT),
  })),
  withComputed((store) => ({
    step: computed<ImportStep>(() => {
      const current = store.current();
      return current === null ? 'FILE' : current.status === 'COMMITTED' ? 'RESULT' : 'PREVIEW';
    }),
    counts: computed(() => counts(store.current())),
    bookRows: computed(() => rowsOf(store.current(), BOOK_SHEET, store.filter())),
    stationeryRows: computed(() => rowsOf(store.current(), STATIONERY_SHEET, store.filter())),
    committable: computed(() => committable(store.current())),
    hasErrors: computed(() => hasErrors(store.current())),
    cancellable: computed(() => store.current()?.status === 'VALIDATED'),
  })),
  withMethods((store) => {
    const options = { context: silentErrors() };

    async function run<T>(text: string, work: () => Promise<T>): Promise<T> {
      patchState(store, { busy: text });
      try {
        return await work();
      } finally {
        patchState(store, { busy: null });
      }
    }

    function show(result: ProductImportDto | null): void {
      patchState(store, (state) => ({
        current: result,
        selected: null,
        filter: 'ALL' as ImportFilter,
        createdAny: state.createdAny || (result?.createdRows ?? 0) > 0,
      }));
    }

    function fileProblemAt(message: string): void {
      if (store.current() === null) {
        patchState(store, { fileMessage: message });
      } else {
        patchState(store, { notice: { text: message, tone: 'danger' } });
      }
    }

    async function cancelQuietly(previous: ProductImportDto | null): Promise<void> {
      if (previous?.status === 'VALIDATED' && previous.importId) {
        try {
          await firstValueFrom(store._api.productImportCancel(previous.importId, options));
        } catch {
          // Không sao: máy chủ tự dọn lần nhập quá hạn (24 giờ)
        }
      }
    }

    async function reload(importId: string, text: string): Promise<ProductImportDto | null> {
      try {
        const result = await run(text, () =>
          firstValueFrom(store._api.productImportGet(importId, options)),
        );
        show(result);
        return result;
      } catch (error) {
        store._notifier.problem(toProblem(error));
        return null;
      }
    }

    return {
      reset(): void {
        patchState(store, INITIAL);
      },

      setFilter(filter: ImportFilter): void {
        patchState(store, { filter, selected: null });
      },

      setSheet(sheet: string): void {
        patchState(store, { sheet, selected: null });
      },

      select(row: ProductImportRowDto | null): void {
        patchState(store, { selected: row });
      },

      async downloadTemplate(): Promise<void> {
        try {
          const response = await run('Đang tải file mẫu...', () =>
            firstValueFrom(store._api.productImportTemplate({ ...options, observe: 'response' })),
          );
          saveResponse(response as HttpResponse<Blob>, 'MauNhapSanPham.xlsx', store._document);
          store._notifier.info(
            'Đã tải file mẫu',
            'Điền sheet Sach và VanPhongPham, dán ảnh vào cột Ảnh rồi tải lên.',
          );
        } catch (error) {
          store._notifier.problem(toProblem(error));
        }
      },

      /** Lần kiểm tra đang chờ nhập sẽ bị huỷ khi chọn file khác: hỏi trước. */
      async confirmReplace(): Promise<boolean> {
        if (store.current()?.status !== 'VALIDATED') {
          return true;
        }
        return store._ask({
          header: 'Chọn file khác',
          message: 'Lần kiểm tra hiện tại chưa được nhập. Chọn file khác thì lần này sẽ bị huỷ.',
          acceptLabel: 'Chọn file khác',
        });
      },

      /** Kiểm tra file trên máy rồi gửi máy chủ kiểm tra; lần kiểm tra cũ chưa nhập bị huỷ. */
      async upload(file: File): Promise<void> {
        if (store.busy()) {
          return;
        }
        const problem = fileProblem(file.name, file.size);
        if (problem) {
          fileProblemAt(problem);
          return;
        }
        patchState(store, { fileMessage: null, notice: null });
        const previous = store.current();
        try {
          const result = await run(
            `Đang tải lên ${megabytes(file.size)} và kiểm tra (file nhiều ảnh có thể mất vài phút)...`,
            async () => {
              const uploaded = await firstValueFrom(
                store._api.productImportUpload({ file }, options),
              );
              await cancelQuietly(previous);
              return uploaded;
            },
          );
          show(result);
          const books = rowsOf(result, BOOK_SHEET, 'ALL');
          patchState(store, {
            sheet:
              books.length === 0 && (result.rows?.length ?? 0) > 0 ? STATIONERY_SHEET : BOOK_SHEET,
          });
        } catch (error) {
          const problem = toProblem(error);
          if (problem.code === 'IMPORT_FILE_INVALID') {
            fileProblemAt(invalidFileText(problem.message));
          } else if (problem.code === 'FILE_TOO_LARGE') {
            fileProblemAt(problem.message);
          } else {
            store._notifier.problem(problem);
          }
        }
      },

      async commit(): Promise<void> {
        const result = store.current();
        if (store.busy() || !committable(result)) {
          return;
        }
        const accepted = await store._ask({
          header: 'Nhập sản phẩm',
          message: confirmText(result!),
          acceptLabel: `Nhập ${formatNumber(result!.validRows)} sản phẩm`,
        });
        if (!accepted) {
          return;
        }
        const importId = result!.importId!;
        try {
          const committed = await run(
            `Đang thêm ${formatNumber(result!.validRows)} sản phẩm...`,
            () => firstValueFrom(store._api.productImportCommit(importId, options)),
          );
          show(committed);
        } catch (error) {
          const problem = toProblem(error);
          if (problem.code === 'IMPORT_ALREADY_COMMITTED') {
            // Bấm hai lần hoặc máy khác đã ghi: xem lại kết quả thay vì báo lỗi
            if (await reload(importId, 'Đang tải kết quả...')) {
              patchState(store, {
                notice: { text: 'Lần nhập này đã được ghi rồi; đây là kết quả.', tone: 'info' },
              });
            }
          } else if (problem.code === 'IMPORT_NOT_COMMITTABLE') {
            await reload(importId, 'Đang tải lại...');
            patchState(store, { notice: { text: problem.message, tone: 'warn' } });
          } else if (problem.status === 0) {
            // Mất kết nối: máy chủ có thể vẫn ghi xong, xem lại trạng thái trước khi bấm lại
            await reload(importId, 'Đang tải lại kết quả...');
            patchState(store, {
              notice: {
                text: `Chưa rõ kết quả: ${problem.message}\nĐang tải lại kết quả; nếu chưa thấy, chờ một lát rồi mở lại trình nhập.`,
                tone: 'warn',
              },
            });
          } else {
            store._notifier.problem(problem);
          }
        }
      },

      async downloadErrors(): Promise<void> {
        const result = store.current();
        if (!hasErrors(result)) {
          return;
        }
        try {
          const blob = await run('Đang tạo file lỗi...', () =>
            firstValueFrom(store._api.productImportErrors(result!.importId!, options)),
          );
          const name = errorFileName(result!);
          saveBlob(blob, name, store._document);
          store._notifier.info(`Đã lưu file lỗi ${name}`, 'Cột "Lỗi" ghi lí do từng dòng.');
        } catch (error) {
          store._notifier.problem(toProblem(error));
        }
      },

      async cancelImport(): Promise<void> {
        const result = store.current();
        if (store.busy() || result?.status !== 'VALIDATED') {
          return;
        }
        const accepted = await store._ask({
          header: 'Huỷ lần nhập',
          message: `Huỷ lần kiểm tra ${result.importId}? Không sản phẩm nào được thêm, ảnh tạm trên máy chủ bị xoá.`,
          acceptLabel: 'Huỷ lần nhập',
          danger: true,
        });
        if (!accepted) {
          return;
        }
        const importId = result.importId!;
        try {
          const cancelled = await run('Đang huỷ...', async () => {
            await firstValueFrom(store._api.productImportCancel(importId, options));
            return firstValueFrom(store._api.productImportGet(importId, options));
          });
          show(cancelled);
        } catch (error) {
          const problem = toProblem(error);
          if (problem.code === 'IMPORT_NOT_COMMITTABLE') {
            // Đã hết hạn, đã huỷ ở nơi khác: coi như xong
            show(null);
          } else {
            store._notifier.problem(problem);
          }
        }
      },

      /** Đóng được không: đang xử lí thì không; còn dòng hợp lệ chưa nhập thì hỏi rồi huỷ ở nền. */
      async mayClose(): Promise<boolean> {
        if (store.busy()) {
          store._notifier.info('Đang xử lí, vui lòng chờ xong rồi đóng.');
          return false;
        }
        const result = store.current();
        if (result?.status === 'VALIDATED' && result.validRows > 0) {
          const accepted = await store._ask({
            header: 'Đóng',
            message: `Chưa nhập ${formatNumber(result.validRows)} dòng hợp lệ. Đóng và huỷ lần kiểm tra này?`,
            acceptLabel: 'Đóng và huỷ',
          });
          if (!accepted) {
            return false;
          }
          void cancelQuietly(result);
          patchState(store, { current: null });
        }
        return true;
      },
    };
  }),
);
