import { inject } from '@angular/core';
import { patchState, signalStore, withMethods, withProps, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { WriteOffControllerService } from '../../../core/api/endpoints/write-off-controller/write-off-controller.service';
import type { WriteOffDto, WriteOffSearchParams } from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { formatMoney } from '../../../shared/pipes/format';
import { DocFilterValue, NO_DOC_FILTERS, docParams } from '../../../shared/utils/doc-query';
import { DocumentDetail } from '../../../shared/utils/document-detail';
import { toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';

interface WriteOffsState {
  creating: boolean;
}

/**
 * Xuất huỷ (WriteOffsView của máy quầy): huỷ hàng hỏng, mất; trừ kho ngay theo giá vốn. Lập phiếu cần
 * WRITE_OFF_CREATE ở cửa hàng mình.
 */
export const WriteOffsStore = signalStore(
  withState<WriteOffsState>({ creating: false }),
  withProps(() => {
    const api = inject(WriteOffControllerService);
    const notifier = inject(Notifier);
    const list = new PagedList<WriteOffDto, DocFilterValue>(
      async (query, page, size) =>
        toPage(
          await firstValueFrom(
            api.writeOffSearch(
              docParams(query.text, query.filters, page, size) as WriteOffSearchParams,
              { context: silentErrors() },
            ),
          ),
        ),
      NO_DOC_FILTERS,
    );
    return {
      _notifier: notifier,
      list,
      detail: new DocumentDetail<WriteOffDto>(
        (id) => firstValueFrom(api.writeOffGet(id, { context: silentErrors() })),
        (w) => w.writeOffId,
        list,
        notifier,
      ),
    };
  }),
  withMethods((store) => ({
    open(doc: WriteOffDto): void {
      if (doc.writeOffId) {
        void store.detail.show(doc.writeOffId);
      }
    },
    startCreate(): void {
      patchState(store, { creating: true });
    },
    closeCreate(): void {
      patchState(store, { creating: false });
    },
    async created(doc: WriteOffDto): Promise<void> {
      patchState(store, { creating: false });
      store._notifier.success(`Đã xuất huỷ ${doc.writeOffId}, giá trị ${formatMoney(doc.total)}`);
      await store.detail.created(doc);
    },
  })),
);
