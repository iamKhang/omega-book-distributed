import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withHooks,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { BillControllerService } from '../../../core/api/endpoints/bill-controller/bill-controller.service';
import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import { ReturnControllerService } from '../../../core/api/endpoints/return-controller/return-controller.service';
import type {
  BankAccount,
  BillDto,
  ReturnOrderDto,
  ReturnQuoteDto,
  ReturnQuoteRequest,
  ReturnType as ReturnKind,
  ReturnableBillDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { Problem, toProblem } from '../../../core/errors/problem';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import {
  BankField,
  ReturnDraft,
  bankAccount,
  bankProblems,
  reasonProblem,
  sameQuote,
} from './return-draft';

export const STEPS = 4;
export const STEP_NAMES = ['Hoá đơn', 'Hàng trả', 'Hình thức', 'Xác nhận'] as const;
/** Chờ thao tác dừng rồi mới tính tiền (bấm liên tục chỉ gọi máy chủ một lần). */
export const QUOTE_DELAY = 250;

export type ReturnField = 'reason' | BankField;

interface CreateReturnState {
  bill: ReturnableBillDto | null;
  /** Hoá đơn đầy đủ (voucher, hình thức thanh toán); `null` nếu không tải được. */
  fullBill: BillDto | null;
  /** Tăng mỗi khi đơn đang lập đổi (đơn là đối tượng sửa tại chỗ, nằm ngoài state). */
  revision: number;
  loadingBill: boolean;
  /** Lỗi tải hoá đơn lần gần nhất (hiện thay thẻ hoá đơn). */
  loadError: string | null;
  quote: ReturnQuoteDto | null;
  quotedFor: ReturnQuoteRequest | null;
  quoteError: string | null;
  quoting: boolean;
  addingExchange: boolean;
  submitting: boolean;
  printing: boolean;
  step: number;
  created: ReturnOrderDto | null;
  reason: string;
  bankName: string;
  accountNumber: string;
  accountHolder: string;
  errors: Partial<Record<ReturnField, string>>;
}

const INITIAL: CreateReturnState = {
  bill: null,
  fullBill: null,
  revision: 0,
  loadingBill: false,
  loadError: null,
  quote: null,
  quotedFor: null,
  quoteError: null,
  quoting: false,
  addingExchange: false,
  submitting: false,
  printing: false,
  step: 1,
  created: null,
  reason: '',
  bankName: '',
  accountNumber: '',
  accountHolder: '',
  errors: {},
};

/** Lỗi cho thấy hoá đơn vừa thay đổi ở nơi khác (hết hạn, quầy khác vừa lập đơn): cần tải lại. */
export function billChanged(problem: Problem): boolean {
  return (
    problem.code === 'RETURN_WINDOW_EXPIRED' ||
    problem.code === 'RETURN_QUANTITY_EXCEEDED' ||
    problem.code === 'BILL_NOT_FOUND'
  );
}

/**
 * Tạo đơn đổi trả từng bước (CreateReturnView của máy quầy): 1. tìm hoá đơn (hạn 7 ngày, số lượng
 * còn lại); 2. chọn hàng trả, số lượng, phần nguyên vẹn và hàng lỗi; 3. trả hàng hoặc đổi sang hàng
 * khác; 4. xem tiền hoàn / tiền khách trả thêm do máy chủ tính, nhập lí do và tài khoản nhận tiền
 * hoàn, rồi lập đơn (đơn chờ xác nhận). Đổi hoá đơn thì mọi lựa chọn bị xoá; kết quả tính tiền cũ
 * về muộn bị bỏ, không lập đơn khi số tiền đang hiện chưa khớp lựa chọn.
 */
export const CreateReturnStore = signalStore(
  withState<CreateReturnState>(INITIAL),
  withProps(() => ({
    _returns: inject(ReturnControllerService),
    _bills: inject(BillControllerService),
    _products: inject(ProductControllerService),
    _notifier: inject(Notifier),
    _printer: inject(PdfPrinter),
    /** Đơn đang lập: đối tượng sửa tại chỗ (state của SignalStore bị đóng băng khi phát triển). */
    _box: { draft: null as ReturnDraft | null },
    _tokens: { bill: 0, quote: 0, timer: null as ReturnType<typeof setTimeout> | null },
  })),
  withComputed((store) => {
    // Cùng một đối tượng sửa tại chỗ: báo đổi mỗi lần `revision` tăng
    const draft = computed(
      () => {
        store.revision();
        return store._box.draft;
      },
      { equal: () => false },
    );
    const quoteFresh = computed(() => {
      const current = draft();
      return (
        !!current &&
        !!store.quote() &&
        !store.quoting() &&
        sameQuote(store.quotedFor(), current.quoteRequest())
      );
    });
    const reachable = computed(() => {
      const current = draft();
      if (store.created()) {
        return STEPS;
      }
      if (!current || !current.editable || store.loadingBill()) {
        return 1;
      }
      if (current.selectedLines().length === 0) {
        return 2;
      }
      return current.problem() !== null ? 3 : 4;
    });
    return {
      draft,
      quoteFresh,
      reachable,
      type: computed<ReturnKind>(() => draft()?.type ?? 'REFUND'),
      /** Có tiền hoàn (khung tài khoản ngân hàng). */
      refunding: computed(() => quoteFresh() && (store.quote()?.refund ?? 0) > 0),
      /** Hoá đơn gốc trả bằng ví MoMo: tiền hoàn đi qua API hoàn tiền của MoMo. */
      refundsToWallet: computed(() => store.fullBill()?.paymentMethod === 'MOMO'),
      canSubmit: computed(
        () => !store.submitting() && !!draft() && draft()!.problem() === null && quoteFresh(),
      ),
      busy: computed(() => store.loadingBill() || store.quoting() || store.submitting()),
    };
  }),
  withMethods((store) => {
    const notifier = store._notifier;

    function cancelTimer(): void {
      if (store._tokens.timer !== null) {
        clearTimeout(store._tokens.timer);
        store._tokens.timer = null;
      }
    }

    function bump(): void {
      patchState(store, { revision: store.revision() + 1 });
    }

    /** Đổi hoá đơn: xoá mọi lựa chọn, số tiền, lí do, tài khoản. */
    function reset(bill: ReturnableBillDto | null, fullBill: BillDto | null): void {
      cancelTimer();
      store._tokens.quote++;
      store._box.draft = bill ? new ReturnDraft(bill) : null;
      patchState(store, {
        bill,
        fullBill,
        created: null,
        quote: null,
        quotedFor: null,
        quoteError: null,
        quoting: false,
        step: 1,
        reason: '',
        bankName: '',
        accountNumber: '',
        accountHolder: '',
        errors: {},
      });
      bump();
    }

    async function optionalBill(orderId: string): Promise<BillDto | null> {
      try {
        return await firstValueFrom(store._bills.billBill(orderId, { context: silentErrors() }));
      } catch {
        return null; // chỉ để biết voucher, hình thức thanh toán của hoá đơn
      }
    }

    /** Tải hoá đơn; `announce`: báo khi hoá đơn không còn đổi trả được. */
    async function load(orderId: string, announce: boolean): Promise<void> {
      const request = ++store._tokens.bill;
      patchState(store, { loadingBill: true, loadError: null });
      try {
        const [returnable, full] = await Promise.all([
          firstValueFrom(store._returns.returnReturnable(orderId, { context: silentErrors() })),
          optionalBill(orderId),
        ]);
        if (request !== store._tokens.bill) {
          return;
        }
        patchState(store, { loadingBill: false });
        reset(returnable, full);
        if (announce && !returnable.returnable) {
          notifier.warn(returnable.notReturnableReason ?? 'Hoá đơn không đổi trả được');
        }
      } catch (error) {
        if (request !== store._tokens.bill) {
          return;
        }
        const problem = toProblem(error);
        patchState(store, { loadingBill: false });
        reset(null, null);
        patchState(store, { loadError: problem.message });
        notifier.error('Không tải được hoá đơn', problem.message);
      }
    }

    function changed(): void {
      store._tokens.quote++;
      cancelTimer();
      const current = store._box.draft;
      if (current && current.quotable()) {
        patchState(store, { quoting: true });
        store._tokens.timer = setTimeout(() => {
          store._tokens.timer = null;
          void requestQuote();
        }, QUOTE_DELAY);
      } else {
        patchState(store, { quoting: false, quote: null, quotedFor: null, quoteError: null });
      }
      bump();
    }

    async function requestQuote(): Promise<void> {
      const request = store._box.draft?.quoteRequest() ?? null;
      const token = ++store._tokens.quote;
      if (!request) {
        patchState(store, { quoting: false, quote: null, quotedFor: null });
        return;
      }
      patchState(store, { quoting: true });
      try {
        const quote = await firstValueFrom(
          store._returns.returnQuote(request, { context: silentErrors() }),
        );
        if (token !== store._tokens.quote) {
          return;
        }
        patchState(store, { quoting: false, quote, quotedFor: request, quoteError: null });
      } catch (error) {
        if (token !== store._tokens.quote) {
          return;
        }
        const problem = toProblem(error);
        patchState(store, {
          quoting: false,
          quote: null,
          quotedFor: null,
          quoteError: problem.message,
        });
        notifier.error(problem.title, problem.message);
        if (billChanged(problem)) {
          reloadBill();
        }
      }
    }

    function reloadBill(): void {
      const orderId = store.bill()?.orderId;
      if (orderId) {
        notifier.info(`Đã tải lại hoá đơn ${orderId}, vui lòng chọn lại hàng trả`);
        void load(orderId, true);
      }
    }

    function clearError(field: ReturnField): void {
      if (store.errors()[field]) {
        const errors = { ...store.errors() };
        delete errors[field];
        patchState(store, { errors });
      }
    }

    return {
      /** Tìm hoá đơn theo mã đã nhập. */
      async findBill(orderId: string): Promise<boolean> {
        const id = orderId.trim();
        if (id === '') {
          notifier.warn('Vui lòng nhập mã hoá đơn');
          return false;
        }
        await load(id, true);
        return store.bill() !== null;
      },

      changeQuantity(index: number, value: number): void {
        const draft = store._box.draft;
        if (!draft) {
          return;
        }
        if (draft.setQuantity(index, value)) {
          notifier.info(
            'Hàng khuyến mãi không đổi trả: chỉ được đổi hàng lỗi lấy đúng sản phẩm đó',
          );
        }
        changed();
      },

      changeRestock(index: number, value: number): void {
        const draft = store._box.draft;
        if (!draft) {
          return;
        }
        draft.setRestock(index, value);
        changed();
      },

      returnAll(index: number): void {
        const draft = store._box.draft;
        if (!draft) {
          return;
        }
        if (draft.returnAll(index)) {
          notifier.info(
            'Hàng khuyến mãi không đổi trả: chỉ được đổi hàng lỗi lấy đúng sản phẩm đó',
          );
        }
        changed();
      },

      changeType(type: ReturnKind): void {
        const draft = store._box.draft;
        if (!draft || draft.type === type) {
          return;
        }
        if (!draft.setType(type)) {
          notifier.info('Đang có hàng khuyến mãi đổi 1-1 nên đơn phải là "Đổi hàng"');
        }
        changed();
      },

      /**
       * Thêm hàng khách nhận: tra mã sản phẩm, rồi chỉ thêm khi máy chủ tính được giá (đủ tồn kho).
       *
       * @returns `true` nếu đã thêm (ô mã, số lượng được xoá)
       */
      async addExchange(code: string, quantity: number): Promise<boolean> {
        const draft = store._box.draft;
        if (!draft || !draft.editable || store.addingExchange()) {
          return false;
        }
        const text = code.trim();
        if (text === '') {
          notifier.warn('Vui lòng nhập mã sản phẩm khách nhận');
          return false;
        }
        if (draft.selectedLines().length === 0) {
          notifier.warn('Hãy chọn sản phẩm khách trả trước');
          return false;
        }
        patchState(store, { addingExchange: true });
        try {
          const product = await firstValueFrom(
            store._products.productLookup({ code: text }, { context: silentErrors() }),
          );
          if (draft !== store._box.draft) {
            return false;
          }
          const productId = product.productId ?? text;
          const problem = draft.exchangeProblem(productId);
          if (problem) {
            notifier.warn(problem);
            return false;
          }
          const candidate = draft.withExchange(productId, quantity);
          const request = draft.exchangeQuoteRequest(candidate);
          if (!request) {
            return false;
          }
          const quote = await firstValueFrom(
            store._returns.returnQuote(request, { context: silentErrors() }),
          );
          if (
            draft !== store._box.draft ||
            !sameQuote(request, draft.exchangeQuoteRequest(candidate))
          ) {
            return false; // đơn đã đổi trong lúc chờ: bỏ qua
          }
          draft.setExchange(candidate);
          cancelTimer();
          store._tokens.quote++;
          patchState(store, { quote, quotedFor: request, quoteError: null, quoting: false });
          bump();
          return true;
        } catch (error) {
          notifier.error('Không thể thêm sản phẩm đổi', toProblem(error).message);
          return false;
        } finally {
          patchState(store, { addingExchange: false });
        }
      },

      removeExchange(productId: string): void {
        const draft = store._box.draft;
        if (!draft) {
          return;
        }
        if (!draft.removeExchange(productId)) {
          notifier.info('Hàng đổi 1-1 cho sản phẩm lỗi: đặt "SL trả" về 0 để bỏ');
          return;
        }
        changed();
      },

      /** Sang bước `target` nếu các bước trước đã đủ; không thì báo điều còn thiếu. */
      go(target: number): boolean {
        if (store.created() || target < 1 || target > STEPS) {
          return false;
        }
        if (target > store.reachable()) {
          const draft = store._box.draft;
          const bill = store.bill();
          const problem =
            target > 1 && (!draft || !draft.editable)
              ? bill
                ? (bill.notReturnableReason ?? null)
                : 'Vui lòng tìm hoá đơn cần đổi trả'
              : (draft?.problem() ?? null);
          if (problem) {
            notifier.warn(problem);
          }
          return false;
        }
        patchState(store, { step: target });
        return true;
      },

      setField(field: ReturnField, value: string): void {
        patchState(store, { [field]: value } as Partial<CreateReturnState>);
        clearError(field);
      },

      /** Lập đơn (đơn chờ xác nhận). */
      async submit(): Promise<ReturnOrderDto | null> {
        if (store.submitting() || store.created()) {
          return null;
        }
        const draft = store._box.draft;
        if (!draft) {
          notifier.warn('Vui lòng tìm hoá đơn cần đổi trả');
          return null;
        }
        const problem = draft.problem();
        if (problem) {
          notifier.warn(problem);
          return null;
        }
        if (!store.quoteFresh()) {
          const quoteError = store.quoteError();
          notifier.warn(
            quoteError ? 'Chưa tính được tiền: ' + quoteError : 'Đang tính tiền, vui lòng chờ',
          );
          return null;
        }
        const errors: Partial<Record<ReturnField, string>> = {};
        const reasonError = reasonProblem(store.reason());
        if (reasonError) {
          errors.reason = reasonError;
        }
        let bank: BankAccount | null = null;
        const refund = store.quote()?.refund ?? 0;
        const noBank =
          store.bankName().trim() === '' &&
          store.accountNumber().trim() === '' &&
          store.accountHolder().trim() === '';
        if (refund > 0 && !(store.refundsToWallet() && noBank)) {
          bank = bankAccount(store.bankName(), store.accountNumber(), store.accountHolder());
          const problems = bankProblems(bank);
          Object.assign(errors, problems);
          if (Object.keys(problems).length > 0) {
            notifier.warn('Vui lòng nhập đủ tài khoản ngân hàng của khách để nhận tiền hoàn');
          }
        }
        // Hoá đơn trả bằng ví MoMo, không nhập tài khoản: máy chủ hoàn thẳng về ví
        patchState(store, { errors });
        if (Object.keys(errors).length > 0) {
          return null;
        }
        const request = draft.request(store.reason(), bank);
        patchState(store, { submitting: true });
        try {
          const created = await firstValueFrom(
            store._returns.returnCreate(request, { context: silentErrors() }),
          );
          patchState(store, { submitting: false });
          if (draft !== store._box.draft) {
            return null;
          }
          patchState(store, { created });
          void refreshBillQuietly(created.orderId ?? '');
          return created;
        } catch (error) {
          const problem = toProblem(error);
          patchState(store, { submitting: false, errors: serverErrors(problem) });
          notifier.error('Không thể tạo đơn đổi trả', problem.message);
          if (billChanged(problem)) {
            reloadBill();
          }
          return null;
        }
      },

      /** Đổi trả tiếp hoá đơn vừa lập. */
      again(): void {
        const orderId = store.bill()?.orderId;
        if (orderId) {
          void load(orderId, true);
        }
      },

      /** Lập đơn mới với hoá đơn khác. */
      startOver(): void {
        store._tokens.bill++;
        patchState(store, { loadingBill: false, loadError: null });
        reset(null, null);
      },

      async print(order: ReturnOrderDto): Promise<void> {
        if (store.printing() || !order.returnOrderId) {
          return;
        }
        patchState(store, { printing: true });
        try {
          await store._printer.print(`/api/returns/${encodeURIComponent(order.returnOrderId)}/pdf`);
        } catch (error) {
          notifier.error('Không thể xuất phiếu đổi trả', toProblem(error).message);
        } finally {
          patchState(store, { printing: false });
        }
      },

      /** Cho test: tính tiền ngay, không chờ. */
      flushQuote(): Promise<void> {
        cancelTimer();
        return requestQuote();
      },
    };

    /** Sau khi lập đơn: tải lại số lượng còn lại của hoá đơn mà không xoá màn hình kết quả. */
    async function refreshBillQuietly(orderId: string): Promise<void> {
      const request = ++store._tokens.bill;
      try {
        const bill = await firstValueFrom(
          store._returns.returnReturnable(orderId, { context: silentErrors() }),
        );
        if (request === store._tokens.bill && store.created()) {
          patchState(store, { bill });
        }
      } catch {
        // không cần báo: lần tìm sau sẽ tải lại
      }
    }
  }),
  withHooks((store) => ({
    onDestroy(): void {
      if (store._tokens.timer !== null) {
        clearTimeout(store._tokens.timer);
      }
      store._tokens.bill++;
      store._tokens.quote++;
    },
  })),
);

/** Lỗi kiểm tra dữ liệu của máy chủ theo từng ô (lí do, tài khoản ngân hàng). */
export function serverErrors(problem: Problem): Partial<Record<ReturnField, string>> {
  const errors: Partial<Record<ReturnField, string>> = {};
  const fields = problem.fieldErrors;
  if (fields['reason']) errors.reason = fields['reason'];
  if (fields['bankAccount.bankName']) errors.bankName = fields['bankAccount.bankName'];
  if (fields['bankAccount.accountNumber'])
    errors.accountNumber = fields['bankAccount.accountNumber'];
  if (fields['bankAccount.accountHolder'])
    errors.accountHolder = fields['bankAccount.accountHolder'];
  return errors;
}
