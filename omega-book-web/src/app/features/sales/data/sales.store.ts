import { DOCUMENT } from '@angular/common';
import { computed, effect, inject, untracked } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withHooks,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { ConfirmationService } from 'primeng/api';
import { Observable, firstValueFrom } from 'rxjs';

import { CashRegisterStore } from '../../../core/cash/cash-register.store';
import { CustomerControllerService } from '../../../core/api/endpoints/customer-controller/customer-controller.service';
import { PaymentAttemptControllerService } from '../../../core/api/endpoints/payment-attempt-controller/payment-attempt-controller.service';
import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import { SalesControllerService } from '../../../core/api/endpoints/sales-controller/sales-controller.service';
import type {
  BillDto,
  CartItem,
  CheckoutRequest,
  CustomerDto,
  DraftDto,
  DraftSummaryDto,
  PageResponseProductDto,
  PaymentMethod,
  ProductDto,
  ProductKind,
  QuoteResponse,
} from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { Problem, toProblem } from '../../../core/errors/problem';
import { isProductCode, looksLikeCode } from '../../../core/scanner/scan-buffer';
import { formatDate, formatMoney } from '../../../shared/pipes/format';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { RequestQueue } from '../../../shared/utils/request-queue';
import {
  VOUCHER_INPUT_MESSAGES,
  checkVoucherInput,
  voucherSendable,
} from '../../../shared/utils/voucher-codes';
import { CheckoutStore, isGateway } from './checkout.store';
import { OrderSnapshot, loadSnapshot, saveSnapshot } from './order-snapshot';
import {
  betterPromotionHint,
  cancelQuestion,
  cartProblem,
  customerName,
  isVoucherError,
  voucherReason,
} from './sales-text';

/** Ô cần đưa con trỏ tới (màn hình nghe và gọi focus()). */
export type FocusTarget = 'search' | 'phone' | 'voucher' | 'quantity';

interface SalesState {
  customer: CustomerDto | null;
  /** Giỏ hàng theo thứ tự thêm vào; chỉ đổi khi máy chủ đã báo giá thành công. */
  cart: CartItem[];
  quote: QuoteResponse | null;
  /** Tăng mỗi lần nhận báo giá mới: thanh toán chỉ gửi khi màn hình hiện đúng báo giá đã xem. */
  quoteVersion: number;
  /** Khuyến mãi hoá đơn thu ngân tự chọn; `null` = máy chủ chọn tốt nhất. */
  selectedPromotionId: string | null;
  /** Đơn lưu tạm đang xử lí, `null` nếu là đơn mới. */
  draftId: string | null;
  /** Mã voucher đang áp dụng (chỉ đặt khi máy chủ đã báo giá thành công với mã này). */
  voucherCode: string | null;
  drafts: DraftSummaryDto[];
  lastBill: BillDto | null;
  selectedProductId: string | null;
  focusRequest: { target: FocusTarget; seq: number };
  /** Chữ trong ô voucher (để chặn thanh toán khi gõ mã mà chưa áp dụng). */
  voucherText: string;
  phoneText: string;
  checkoutPending: boolean;
  /** Đang hỏi khuyến mãi hoá đơn (hộp chọn). */
  promotionPickerOpen: boolean;
  restoring: boolean;
}

export function toItems(cart: readonly CartItem[]): CartItem[] {
  return cart.map((item) => ({ productId: item.productId, quantity: item.quantity }));
}

/** Truy vấn lưới sản phẩm theo chữ ô tìm như ProductGrid.queryFor của máy quầy. */
export function productQuery(
  text: string,
  kind: ProductKind | null,
): { id?: string; name?: string; kind?: ProductKind } {
  const value = text.trim();
  const base = kind ? { kind } : {};
  if (value === '' || /^\d+X?$/.test(value.replace(/-/g, ''))) {
    return base;
  }
  if (/^SP\d*$/i.test(value)) {
    return { ...base, id: value.toUpperCase() };
  }
  return { ...base, name: value };
}

/**
 * Đơn đang lập ở màn hình Bán hàng (chép SalesController + SalesOrder của máy quầy JavaFX). Mọi
 * yêu cầu làm đổi đơn (báo giá, tra mã, thanh toán, đơn tạm) đi qua một hàng đợi chạy lần lượt;
 * mỗi bước đọc trạng thái mới nhất khi tới lượt. Huỷ, thanh toán xong, đổi đơn làm "kỳ" (epoch)
 * tăng: kết quả của kỳ cũ về muộn bị bỏ. Một store cho một màn hình (cấp ở thành phần trang).
 */
export const SalesStore = signalStore(
  withState<SalesState>({
    customer: null,
    cart: [],
    quote: null,
    quoteVersion: 0,
    selectedPromotionId: null,
    draftId: null,
    voucherCode: null,
    drafts: [],
    lastBill: null,
    selectedProductId: null,
    focusRequest: { target: 'search', seq: 0 },
    voucherText: '',
    phoneText: '',
    checkoutPending: false,
    promotionPickerOpen: false,
    restoring: false,
  }),
  withProps(() => ({
    requests: new RequestQueue(),
    _epoch: { value: 0 },
  })),
  withComputed((store) => {
    const lines = computed(() => store.quote()?.lines ?? []);
    const voucherMatchesQuote = computed(() => {
      const quoted = store.quote()?.voucher?.code ?? null;
      return (store.voucherCode() ?? null) === quoted;
    });
    return {
      lines,
      hasCustomer: computed(() => store.customer() !== null),
      isEmpty: computed(() => store.cart().length === 0),
      itemCount: computed(() => store.cart().reduce((sum, item) => sum + item.quantity, 0)),
      subTotal: computed(() => store.quote()?.subTotal ?? 0),
      orderDiscount: computed(() => store.quote()?.orderDiscount ?? 0),
      lineDiscount: computed(() => lines().reduce((sum, line) => sum + line.discountAmount, 0)),
      voucherMatchesQuote,
      /** Giảm voucher của báo giá đang hiện, chỉ khi báo giá đó đúng là của mã đang áp dụng. */
      voucherDiscount: computed(() => {
        const quote = store.quote();
        return !quote || !store.voucherCode() || !voucherMatchesQuote()
          ? 0
          : (quote.voucher?.discountAmount ?? 0);
      }),
      totalDue: computed(() => store.quote()?.totalDue ?? 0),
      appliedPromotionId: computed(
        () => store.quote()?.appliedPromotion?.promotion?.promotionId ?? null,
      ),
      /** Voucher hiển thị (chỉ khi báo giá khớp mã đang áp dụng). */
      shownVoucher: computed(() =>
        voucherMatchesQuote() ? (store.quote()?.voucher ?? null) : null,
      ),
      orderInfo: computed(() =>
        store.draftId() === null
          ? `Đơn mới · ${formatDate(new Date(), 'date')}`
          : `Đơn tạm ${store.draftId()}`,
      ),
    };
  }),
  withMethods((store) => {
    const sales = inject(SalesControllerService);
    const customers = inject(CustomerControllerService);
    const products = inject(ProductControllerService);
    const payments = inject(PaymentAttemptControllerService);
    const notifier = inject(Notifier);
    const confirmation = inject(ConfirmationService);
    const checkout = inject(CheckoutStore);
    const cash = inject(CashRegisterStore);
    const printer = inject(PdfPrinter);
    const auth = inject(AuthService);
    const storage = inject(DOCUMENT).defaultView?.sessionStorage ?? null;
    const requests = store.requests;
    const epoch = store._epoch;

    const call = <T>(request: Observable<T>): Promise<T> => firstValueFrom(request);
    const quiet = () => ({ context: silentErrors() });

    function focus(target: FocusTarget): void {
      patchState(store, { focusRequest: { target, seq: store.focusRequest().seq + 1 } });
    }

    function ask(
      header: string,
      message: string,
      acceptLabel: string,
      danger = false,
    ): Promise<boolean> {
      return new Promise((resolve) => {
        confirmation.confirm({
          header,
          message,
          acceptLabel,
          rejectLabel: 'Quay lại',
          acceptButtonStyleClass: danger ? 'p-button-danger' : undefined,
          rejectButtonStyleClass: 'p-button-secondary p-button-text',
          accept: () => resolve(true),
          reject: () => resolve(false),
        });
      });
    }

    function errorToast(prefix: string | null, problem: Problem): void {
      if (prefix === null) {
        notifier.problem(problem);
      } else {
        notifier.error(prefix, problem.message);
      }
    }

    function showCartError(problem: Problem): void {
      const notice = cartProblem(problem);
      if (!notice) {
        errorToast(null, problem);
      } else if (notice.tone === 'danger') {
        notifier.error(notice.text);
      } else {
        notifier.info(notice.text);
      }
    }

    /** Nhận báo giá thành công: giỏ, mã voucher và khách hàng theo đúng kết quả của máy chủ. */
    function apply(result: QuoteResponse): void {
      patchState(store, {
        cart: (result.lines ?? []).map((line) => ({
          productId: line.productId ?? '',
          quantity: line.quantity,
        })),
        voucherCode: result.voucher?.code ?? null,
        quote: result,
        quoteVersion: store.quoteVersion() + 1,
        customer: result.customer ?? store.customer(),
      });
    }

    function checkoutSummary(): string[] {
      const lines = [
        `Khách: ${customerName(store.customer())} · ${store.itemCount()} sản phẩm`,
        `Tạm tính ${formatMoney(store.subTotal())} · Giảm ${formatMoney(store.lineDiscount() + store.orderDiscount() + store.voucherDiscount())}`,
      ];
      if (store.voucherCode()) {
        lines.push(`Voucher ${store.voucherCode()}`);
      }
      if (store.draftId()) {
        lines.push(`Đơn tạm ${store.draftId()}`);
      }
      return lines;
    }

    function resetState(): void {
      patchState(store, {
        customer: null,
        cart: [],
        quote: null,
        quoteVersion: store.quoteVersion() + 1,
        selectedPromotionId: null,
        draftId: null,
        voucherCode: null,
        voucherText: '',
        phoneText: '',
        selectedProductId: null,
      });
    }

    /** Đưa màn hình về đơn mới (sau thanh toán, lưu tạm, huỷ). */
    function resetOrder(): void {
      requests.clearPending();
      epoch.value++;
      patchState(store, { checkoutPending: false });
      resetState();
      focus('search');
    }

    function refreshQuote(): void {
      requestQuote((cart) => cart, null, null);
    }

    /**
     * Gửi giỏ mới (`change` áp lên bản sao giỏ hiện tại, trả `null` để bỏ qua) cho máy chủ tính
     * tiền. Mã đang áp dụng không còn dùng được: báo lí do, bỏ mã rồi báo giá lại đúng thay đổi đó.
     *
     * @param newVoucher mã vừa nhập để thử; `null` = giữ mã đang áp dụng (nếu có)
     */
    function requestQuote(
      change: (cart: CartItem[]) => CartItem[] | null,
      onApplied: ((result: QuoteResponse) => void) | null,
      newVoucher: string | null,
    ): void {
      const current = epoch.value;
      requests.submit(async () => {
        const customer = store.customer();
        if (current !== epoch.value || !customer?.customerId) {
          return;
        }
        if (newVoucher !== null && store.voucherCode() !== null) {
          return; // bấm Áp dụng hai lần: mã đầu đã được nhận
        }
        const candidate = change(toItems(store.cart()));
        if (candidate === null) {
          patchState(store, { quoteVersion: store.quoteVersion() });
          return;
        }
        const voucher = newVoucher ?? store.voucherCode();
        try {
          const result = await call(
            sales.salesQuote(
              {
                customerId: customer.customerId,
                items: candidate,
                promotionId: store.selectedPromotionId() ?? undefined,
                voucherCode: voucher ?? undefined,
              },
              quiet(),
            ),
          );
          if (current !== epoch.value) {
            return;
          }
          const previousPromotion = store.appliedPromotionId();
          apply(result);
          const applied = result.appliedPromotion;
          if (applied && applied.promotion?.promotionId !== previousPromotion) {
            notifier.success(
              `Đã áp dụng khuyến mãi và giảm được ${formatMoney(applied.discountAmount)}`,
            );
          }
          onApplied?.(result);
        } catch (error) {
          if (current !== epoch.value) {
            return;
          }
          const problem = toProblem(error);
          if (voucher && isVoucherError(problem)) {
            patchState(store, { voucherCode: null });
            if (newVoucher !== null) {
              notifier.error(`Không áp dụng được mã voucher: ${voucherReason(problem)}`);
              focus('voucher');
            } else {
              patchState(store, { voucherText: '' });
              notifier.error(`Đã bỏ mã voucher ${voucher}: ${voucherReason(problem)}`);
              requestQuote(change, onApplied, null);
            }
            return;
          }
          onQuoteRejected(problem);
        }
      });
    }

    function onQuoteRejected(problem: Problem): void {
      if (problem.code === 'PROMOTION_NOT_APPLICABLE' && store.selectedPromotionId() !== null) {
        // Khuyến mãi vừa chọn không còn hợp lệ: để máy chủ tự chọn
        patchState(store, { selectedPromotionId: null });
        errorToast(null, problem);
        refreshQuote();
        return;
      }
      showCartError(problem);
      // Trả lại số lượng cũ nếu vừa sửa ô số lượng
      patchState(store, { quoteVersion: store.quoteVersion(), cart: [...store.cart()] });
    }

    function addToCart(productId: string): void {
      let isNewLine = false;
      requestQuote(
        (cart) => {
          const line = cart.find(
            (item) => item.productId.toUpperCase() === productId.toUpperCase(),
          );
          isNewLine = !line;
          if (line) {
            line.quantity += 1;
          } else {
            cart.push({ productId, quantity: 1 });
          }
          return cart;
        },
        (result) => {
          patchState(store, { selectedProductId: productId, lastBill: null });
          if (!isNewLine) {
            return;
          }
          const line = (result.lines ?? []).find(
            (l) => l.productId?.toUpperCase() === productId.toUpperCase(),
          );
          if (line && line.unitDiscount > 0) {
            notifier.info(
              `Sản phẩm này được giảm ${formatMoney(line.unitDiscount)} trên 1 sản phẩm`,
            );
          }
        },
        null,
      );
    }

    /**
     * Thêm sản phẩm theo mã gõ, quét hoặc bấm ở lưới: mã SP thêm ngay; ISBN, mã vạch thì hỏi máy
     * chủ trong cùng hàng đợi (quét liên tục vẫn đúng thứ tự).
     */
    function addItem(raw: string): void {
      if (!store.hasCustomer()) {
        notifier.warn('Bạn phải thêm thông tin khách hàng trước tiên');
        focus('phone');
        return;
      }
      const code = raw.trim();
      if (code === '') {
        notifier.warn('Vui lòng điền mã sản phẩm');
        return;
      }
      const productId = code.toUpperCase();
      if (isProductCode(productId)) {
        addToCart(productId);
        return;
      }
      const current = epoch.value;
      requests.submit(async () => {
        if (current !== epoch.value || !store.hasCustomer()) {
          return;
        }
        try {
          const product = await call(products.productLookup({ code }, quiet()));
          if (current === epoch.value && product.productId) {
            addToCart(product.productId);
          }
        } catch (error) {
          const problem = toProblem(error);
          if (problem.code === 'PRODUCT_NOT_FOUND') {
            notifier.info(`Không tìm thấy sản phẩm có mã, ISBN hoặc mã vạch ${code}`);
          } else {
            errorToast(null, problem);
          }
        }
      });
    }

    function setOrderCustomer(customer: CustomerDto): void {
      patchState(store, { customer, selectedPromotionId: null, phoneText: '' });
      if (!store.isEmpty()) {
        refreshQuote();
      }
      focus('search');
    }

    async function reloadDrafts(): Promise<void> {
      requests.submit(async () => {
        try {
          const drafts = await call(sales.salesDrafts(quiet()));
          patchState(store, { drafts });
          const id = store.draftId();
          if (id && !drafts.some((draft) => draft.orderId === id)) {
            patchState(store, { draftId: null });
          }
        } catch (error) {
          errorToast('Không thể tải danh sách đơn lưu tạm', toProblem(error));
        }
      });
    }

    async function printBill(bill: BillDto, afterCheckout: boolean): Promise<void> {
      if (!bill.orderId) {
        return;
      }
      try {
        await printer.print(`/api/bills/${encodeURIComponent(bill.orderId)}/pdf`);
      } catch (error) {
        notifier.error(
          `Đơn hàng ${bill.orderId}${afterCheckout ? ' đã được lưu nhưng không thể xuất file hóa đơn' : ': không thể xuất file hóa đơn'}`,
          toProblem(error).message,
        );
      }
    }

    function onCheckoutCompleted(bill: BillDto, fromDraft: boolean): void {
      let message = `Đã tạo thành công đơn hàng ${bill.orderId}`;
      if (bill.paymentMethod === 'CASH') {
        message += `. Tiền trả lại: ${formatMoney(bill.change)}`;
      }
      notifier.success(message);
      checkout.finish();
      // Đơn đã lưu trên máy chủ: làm mới màn hình trước, lỗi in hoá đơn không ảnh hưởng tới đơn
      resetOrder();
      if (fromDraft) {
        void reloadDrafts();
      }
      patchState(store, { lastBill: bill });
      void printBill(bill, true);
    }

    function onCheckoutFailed(problem: Problem): void {
      switch (problem.code) {
        case 'INSUFFICIENT_STOCK':
        case 'PRODUCT_NOT_FOUND':
          void checkout.close();
          showCartError(problem);
          return;
        case 'DRAFT_NOT_FOUND':
          patchState(store, { draftId: null });
          notifier.error(
            'Đơn lưu tạm này đã được xử lí hoặc đã bị xóa. Bạn có thể thanh toán lại như một đơn mới.',
          );
          return;
        case 'PROMOTION_NOT_APPLICABLE':
          patchState(store, { selectedPromotionId: null });
          errorToast(null, problem);
          refreshQuote();
          return;
        case 'VOUCHER_NOT_APPLICABLE':
        case 'VOUCHER_ENTRY_LOCKED': {
          // Mã vừa được dùng ở quầy khác, hết hạn...: bỏ mã, báo giá lại để thu ngân xem số tiền mới
          const dropped = store.voucherCode();
          patchState(store, { voucherCode: null, voucherText: '' });
          notifier.error(
            `Chưa thanh toán, đã bỏ mã voucher${dropped ? ' ' + dropped : ''}. Kiểm tra lại số tiền rồi thanh toán lại: ${voucherReason(problem)}`,
          );
          refreshQuote();
          return;
        }
        case 'CASH_SESSION_REQUIRED':
          void checkout.close();
          void cash.requireOpenSession();
          return;
        case 'DEVICE_NOT_REGISTERED':
        case 'DEVICE_REVOKED':
        case 'DEVICE_REGISTER_MISMATCH':
        case 'REGISTER_INACTIVE':
        case 'REGISTER_REQUIRED':
          void checkout.close();
          notifier.warn('Máy này chưa thu tiền được', problem.message);
          void cash.refresh();
          return;
        default:
          errorToast('Không thể tạo đơn hàng', problem);
      }
    }

    function confirmCheckout(method: PaymentMethod, given: number | null): void {
      if (store.checkoutPending()) {
        return;
      }
      patchState(store, { checkoutPending: true });
      const current = epoch.value;
      const shownVersion = checkout.version();
      requests.submit(async () => {
        const customer = store.customer();
        // Kiểm tra lại: các yêu cầu trước trong hàng đợi có thể đã đổi giỏ hàng, mã voucher
        if (current !== epoch.value || !customer?.customerId || store.isEmpty()) {
          patchState(store, { checkoutPending: false });
          checkout.submitFinished();
          return;
        }
        if (store.quoteVersion() !== shownVersion || !store.voucherMatchesQuote()) {
          patchState(store, { checkoutPending: false });
          checkout.submitFinished();
          checkout.showProblem(
            'Số tiền trên màn hình chưa cập nhật theo đơn hiện tại. Đang tính lại tiền, kiểm tra rồi thanh toán lại',
          );
          if (!store.voucherMatchesQuote()) {
            refreshQuote();
          }
          return;
        }
        // Gửi đúng khuyến mãi đang hiển thị để số tiền thu khớp với màn hình. Không gửi quầy:
        // máy chủ lấy quầy theo cookie mã máy.
        const request: CheckoutRequest = {
          customerId: customer.customerId,
          items: toItems(store.cart()),
          promotionId: store.appliedPromotionId() ?? undefined,
          paymentMethod: method,
          moneyGiven: method === 'CASH' && given !== null ? given : undefined,
          draftId: store.draftId() ?? undefined,
          voucherCode: store.voucherCode() ?? undefined,
        };
        if (isGateway(method)) {
          // Chỉ tạo mã QR; hoá đơn do máy chủ tạo khi cổng báo đã nhận tiền
          try {
            await checkout.create(request);
          } finally {
            patchState(store, { checkoutPending: false });
          }
          return;
        }
        try {
          const bill = await call(sales.salesCheckout(request, quiet()));
          patchState(store, { checkoutPending: false });
          onCheckoutCompleted(bill, request.draftId !== undefined);
        } catch (error) {
          patchState(store, { checkoutPending: false });
          checkout.submitFinished();
          onCheckoutFailed(toProblem(error));
        }
      });
    }

    async function loadDraft(
      id: string,
    ): Promise<{ draft: DraftDto; quote: QuoteResponse; voucherProblem: string | null }> {
      const draft = await call(sales.salesDraft(id, quiet()));
      const items = (draft.lines ?? []).map((line) => ({
        productId: line.productId ?? '',
        quantity: line.quantity,
      }));
      const customerId = draft.customer?.customerId ?? '';
      const code = draft.voucherCode;
      if (code && code.trim() !== '') {
        try {
          const quote = await call(
            sales.salesQuote({ customerId, items, voucherCode: code }, quiet()),
          );
          return { draft, quote, voucherProblem: null };
        } catch (error) {
          const problem = toProblem(error);
          if (!isVoucherError(problem)) {
            throw error;
          }
          const quote = await call(sales.salesQuote({ customerId, items }, quiet()));
          return { draft, quote, voucherProblem: voucherReason(problem) };
        }
      }
      const quote = await call(sales.salesQuote({ customerId, items }, quiet()));
      return { draft, quote, voucherProblem: null };
    }

    /** Mở đơn tạm: tính lại theo giá, khuyến mãi hiện tại; mã voucher chỉ được nhớ, không giữ chỗ. */
    function loadSavedOrder(id: string): void {
      const current = epoch.value;
      requests.submit(async () => {
        if (current !== epoch.value || !store.isEmpty()) {
          return;
        }
        try {
          const loaded = await loadDraft(id);
          if (current !== epoch.value) {
            return;
          }
          patchState(store, {
            draftId: loaded.draft.orderId ?? id,
            selectedPromotionId: null,
            customer: loaded.draft.customer ?? null,
            voucherText: '',
          });
          apply(loaded.quote);
          notifier.info(`Đã tải lên thông tin của hóa đơn ${id}`);
          if (loaded.voucherProblem) {
            notifier.warn(
              `Mã voucher ${loaded.draft.voucherCode} của đơn tạm không còn dùng được, đã bỏ mã: ${loaded.voucherProblem}`,
            );
          }
        } catch (error) {
          const problem = toProblem(error);
          if (problem.code === 'INSUFFICIENT_STOCK' || problem.code === 'PRODUCT_NOT_FOUND') {
            notifier.warn(`Không thể xử lí đơn tạm ${id} vì sản phẩm đã thay đổi:`);
            showCartError(problem);
          } else if (problem.code === 'DRAFT_NOT_FOUND') {
            notifier.info(`Đơn lưu tạm ${id} đã không còn`);
            void reloadDrafts();
          } else {
            errorToast(`Không thể xử lí đơn tạm ${id}`, problem);
          }
        }
      });
    }

    function open(draftId: string | null): void {
      resetOrder();
      if (draftId !== null) {
        loadSavedOrder(draftId);
      }
    }

    function orderValidate(): boolean {
      if (!store.hasCustomer()) {
        notifier.warn('Bạn chưa thêm thông tin khách hàng');
        return false;
      }
      if (store.isEmpty()) {
        notifier.warn('Bạn chưa thêm sản phẩm vào danh sách!');
        return false;
      }
      return true;
    }

    /** Lưu tạm đơn hiện tại (F2). `then` chạy sau khi lưu xong; `null` thì hỏi xác nhận. */
    async function saveDraft(then: (() => void) | null): Promise<void> {
      if (!orderValidate()) {
        return;
      }
      if (
        then === null &&
        !(await ask(
          'Xác nhận lưu tạm',
          'Bạn có muốn lưu tạm hóa đơn này để xử lí sau không?',
          'Lưu tạm',
        ))
      ) {
        return;
      }
      const current = epoch.value;
      requests.submit(async () => {
        const customer = store.customer();
        if (current !== epoch.value || !customer?.customerId || store.isEmpty()) {
          return;
        }
        const request = {
          customerId: customer.customerId,
          items: toItems(store.cart()),
          voucherCode: store.voucherCode() ?? undefined,
        };
        const id = store.draftId();
        try {
          const saved = await call(
            id === null
              ? sales.salesCreateDraft(request, quiet())
              : sales.salesUpdateDraft(id, request, quiet()),
          );
          notifier.success(`Đã lưu tạm thành công đơn hàng ${saved.orderId}`);
          resetOrder();
          void reloadDrafts();
          then?.();
        } catch (error) {
          const problem = toProblem(error);
          if (problem.code === 'DRAFT_NOT_FOUND') {
            patchState(store, { draftId: null });
            notifier.error('Đơn lưu tạm này đã được xử lí ở nơi khác, hãy lưu lại như một đơn mới');
          } else {
            errorToast('Không thể lưu tạm hóa đơn', problem);
          }
        }
      });
    }

    function removeLine(productId: string): void {
      requestQuote(
        (cart) => {
          const next = cart.filter((item) => item.productId !== productId);
          return next.length === cart.length ? null : next;
        },
        null,
        null,
      );
    }

    async function changeQuantity(
      productId: string,
      currentQuantity: number,
      productName: string,
      quantity: number,
    ): Promise<void> {
      if (quantity === currentQuantity) {
        return;
      }
      if (!Number.isInteger(quantity) || quantity < 0) {
        notifier.warn('Số lượng không được bé hơn 0');
        patchState(store, { cart: [...store.cart()] });
        return;
      }
      if (
        quantity === 0 &&
        !(await ask(
          'Xóa sản phẩm khỏi giỏ',
          `Xóa sản phẩm ${productId} ra khỏi giỏ hàng (${productName})`,
          'Xoá',
          true,
        ))
      ) {
        patchState(store, { cart: [...store.cart()] });
        return;
      }
      requestQuote(
        (cart) => {
          const line = cart.find((item) => item.productId === productId);
          if (!line) {
            return null;
          }
          if (quantity === 0) {
            return cart.filter((item) => item.productId !== productId);
          }
          line.quantity = quantity;
          return cart;
        },
        () => patchState(store, { selectedProductId: productId }),
        null,
      );
    }

    /** Bản lưu của đơn đang lập; `null` khi không có gì để giữ. */
    function snapshot(attemptId: string | null): OrderSnapshot | null {
      const customer = store.customer();
      if (!customer?.customerId) {
        return null;
      }
      return {
        version: 1,
        customer,
        items: toItems(store.cart()),
        selectedPromotionId: store.selectedPromotionId(),
        voucherCode: store.voucherCode(),
        draftId: store.draftId(),
        attemptId,
        savedAt: Date.now(),
      };
    }

    async function restoreAttempt(snapshot: OrderSnapshot): Promise<boolean> {
      if (!snapshot.attemptId) {
        return false;
      }
      try {
        const attempt = await call(payments.paymentAttemptGet(snapshot.attemptId, quiet()));
        if (attempt.status === 'PAID' && attempt.bill) {
          resetState();
          onCheckoutCompleted(attempt.bill, !!snapshot.draftId);
          return true;
        }
        if (attempt.status === 'PENDING') {
          checkout.setRequest({
            customerId: snapshot.customer.customerId ?? '',
            items: snapshot.items,
            promotionId: store.appliedPromotionId() ?? undefined,
            paymentMethod: attempt.provider === 'MOMO' ? 'MOMO' : 'PAYOS',
            draftId: snapshot.draftId ?? undefined,
            voucherCode: snapshot.voucherCode ?? undefined,
          });
          checkout.resume(attempt, store.totalDue(), store.quoteVersion(), checkoutSummary());
          notifier.info('Đang chờ khách thanh toán mã QR đã tạo trước khi tải lại trang');
        }
      } catch {
        // Mã đã bị dọn hoặc không hỏi được: đơn vẫn còn trong giỏ, thu ngân thanh toán lại.
      }
      return false;
    }

    return {
      focus,
      addItem,
      refreshQuote,
      reloadDrafts,
      setVoucherText(text: string): void {
        patchState(store, { voucherText: text });
      },
      setPhoneText(text: string): void {
        patchState(store, { phoneText: text });
      },
      select(productId: string | null): void {
        patchState(store, { selectedProductId: productId });
      },
      /** Chọn dòng trên/dưới (Ctrl+↑/↓). */
      move(delta: number): void {
        const cart = store.cart();
        if (cart.length === 0) {
          return;
        }
        const index = cart.findIndex((item) => item.productId === store.selectedProductId());
        const next =
          index < 0
            ? delta > 0
              ? 0
              : cart.length - 1
            : Math.max(0, Math.min(cart.length - 1, index + delta));
        patchState(store, { selectedProductId: cart[next].productId });
      },
      hideLastSale(): void {
        patchState(store, { lastBill: null });
      },
      reprint(): void {
        const bill = store.lastBill();
        if (bill) {
          void printBill(bill, false);
        }
      },

      /** Enter ở ô tìm: mã thì thêm ngay; tên thì thêm sản phẩm đầu tiên của kết quả tìm. */
      async searchEnter(text: string, kind: ProductKind | null): Promise<boolean> {
        const value = text.trim();
        if (value === '') {
          notifier.warn(
            store.hasCustomer()
              ? 'Vui lòng điền mã sản phẩm'
              : 'Bạn phải thêm thông tin khách hàng trước tiên',
          );
          return false;
        }
        if (looksLikeCode(value)) {
          addItem(value);
          return true;
        }
        if (!store.hasCustomer()) {
          notifier.warn('Bạn phải thêm thông tin khách hàng trước tiên');
          return false;
        }
        try {
          const page: PageResponseProductDto = await call(
            products.productSearch({ ...productQuery(value, kind), page: 0, size: 1 }, quiet()),
          );
          const first: ProductDto | undefined = page.content?.[0];
          if (!first?.productId) {
            notifier.info(`Không tìm thấy sản phẩm "${value}"`);
            return false;
          }
          addItem(first.productId);
          return true;
        } catch (error) {
          errorToast(null, toProblem(error));
          return false;
        }
      },

      // ------------------------------------------------------------ khách hàng

      lookupCustomer(phone: string): void {
        const current = epoch.value;
        requests.submit(async () => {
          if (current !== epoch.value || store.hasCustomer()) {
            return;
          }
          try {
            const found = (await call(
              customers.customerSearch({ phone }, quiet()),
            )) as CustomerDto | null;
            if (current !== epoch.value || store.hasCustomer()) {
              return;
            }
            if (!found?.customerId) {
              notifier.info(`Không tìm thấy khách hàng có số điện thoại "${phone}"`);
            } else {
              notifier.info(`Đã thêm khách hàng ${found.name}`);
              setOrderCustomer(found);
            }
          } catch (error) {
            const problem = toProblem(error);
            if (problem.code === 'CUSTOMER_NOT_FOUND' || problem.status === 404) {
              notifier.info(`Không tìm thấy khách hàng có số điện thoại "${phone}"`);
            } else {
              errorToast('Không thể tìm khách hàng', problem);
            }
          }
        });
      },
      selectDefaultCustomer(): void {
        if (store.hasCustomer()) {
          return;
        }
        const current = epoch.value;
        requests.submit(async () => {
          if (current !== epoch.value || store.hasCustomer()) {
            return;
          }
          try {
            const found = await call(customers.customerDefaultCustomer(quiet()));
            if (current === epoch.value && !store.hasCustomer()) {
              setOrderCustomer(found);
            }
          } catch (error) {
            errorToast('Không thể chọn khách hàng mặc định', toProblem(error));
          }
        });
      },
      customerCreated(customer: CustomerDto): void {
        if (!store.hasCustomer()) {
          notifier.success(`Đã thêm khách hàng ${customer.name}`);
          setOrderCustomer(customer);
        }
      },
      /** Bỏ khách (chỉ khi giỏ còn trống). */
      changeCustomer(): void {
        if (!store.isEmpty()) {
          notifier.info('Chỉ đổi khách được khi giỏ hàng còn trống');
          return;
        }
        const draftId = store.draftId();
        requests.clearPending();
        epoch.value++;
        resetState();
        patchState(store, { draftId });
        focus('phone');
      },
      focusPhone(): void {
        if (store.hasCustomer()) {
          notifier.info('Đơn đã có khách hàng. Đổi khách được khi giỏ còn trống');
          return;
        }
        focus('phone');
      },

      // ------------------------------------------------------------ giỏ hàng

      step(delta: number): void {
        const id = store.selectedProductId();
        const line = store.lines().find((l) => l.productId === id);
        if (line) {
          void changeQuantity(
            line.productId ?? '',
            line.quantity,
            line.productName ?? '',
            line.quantity + delta,
          );
        }
      },
      removeSelected(): void {
        const id = store.selectedProductId();
        if (id && store.cart().some((item) => item.productId === id)) {
          removeLine(id);
        }
      },
      removeLine,
      changeQuantity,

      // ------------------------------------------------------------ khuyến mãi, voucher

      showPromotions(): void {
        if (!store.hasCustomer()) {
          notifier.info('Bạn phải thêm thông tin khách hàng để làm hành động này');
          return;
        }
        if (store.customer()?.defaultCustomer) {
          notifier.info('Khách hàng mặc định không thể sử dụng khuyến mãi trên hóa đơn');
          return;
        }
        patchState(store, { promotionPickerOpen: true });
      },
      closePromotions(): void {
        patchState(store, { promotionPickerOpen: false });
      },
      /** Chọn khuyến mãi hoá đơn; `null` = để máy chủ tự chọn tốt nhất. */
      choosePromotion(promotionId: string | null): void {
        patchState(store, { promotionPickerOpen: false, selectedPromotionId: promotionId });
        refreshQuote();
      },
      /** Enter ở ô voucher hoặc "Áp dụng": kiểm tra định dạng rồi nhờ máy chủ báo giá kèm mã. */
      applyVoucher(): void {
        const text = store.voucherText();
        if (store.voucherCode() !== null) {
          notifier.info(
            `Hoá đơn đã có mã voucher ${store.voucherCode()}. Mỗi hoá đơn tối đa một mã: bấm "Bỏ" để đổi mã khác`,
          );
          return;
        }
        if (!store.hasCustomer()) {
          notifier.warn('Bạn phải thêm thông tin khách hàng trước tiên');
          return;
        }
        if (store.isEmpty()) {
          notifier.warn('Hãy thêm sản phẩm trước khi áp dụng voucher');
          return;
        }
        const check = checkVoucherInput(text);
        if (!voucherSendable(check)) {
          notifier.warn(VOUCHER_INPUT_MESSAGES[check]);
          focus('voucher');
          return;
        }
        if (check === 'PROBABLY_MISTYPED') {
          // Mã của đối tác có thể có dạng này: vẫn gửi máy chủ kiểm tra
          notifier.warn(VOUCHER_INPUT_MESSAGES[check]);
        }
        requestQuote(
          (cart) => cart,
          (result) => {
            const applied = result.voucher;
            if (!applied) {
              return;
            }
            patchState(store, { voucherText: '' });
            notifier.success(
              `Đã áp dụng voucher ${applied.code}: giảm ${formatMoney(applied.discountAmount)}`,
            );
            const better = betterPromotionHint(result);
            if (better) {
              notifier.info(better);
            }
            focus('search');
          },
          text.trim(),
        );
      },
      removeVoucher(): void {
        const removed = store.voucherCode();
        patchState(store, { voucherText: '' });
        if (removed === null) {
          return;
        }
        // Số tiền đang hiện còn của báo giá cũ cho tới khi báo giá lại xong (thanh toán bị chặn)
        patchState(store, { voucherCode: null });
        requestQuote(
          (cart) => cart,
          () => notifier.info(`Đã bỏ mã voucher ${removed}`),
          null,
        );
      },

      // ------------------------------------------------------------ thanh toán

      /** F9, Ctrl+Enter hoặc nút "Thanh toán": mở bảng thanh toán. */
      openCheckout(): void {
        if (store.checkoutPending() || checkout.open() || !orderValidate()) {
          return;
        }
        if (store.voucherText().trim() !== '' && store.voucherCode() === null) {
          // Thu ngân gõ mã nhưng chưa áp dụng: không thanh toán khi khách tưởng đã được giảm
          notifier.warn(
            'Mã voucher trong ô chưa được áp dụng: bấm "Áp dụng" hoặc "Bỏ" trước khi thanh toán',
          );
          focus('voucher');
          return;
        }
        const problem = cash.deviceProblem();
        if (problem) {
          notifier.warn('Máy này chưa thu tiền được', problem);
          return;
        }
        checkout.openPanel(store.totalDue(), store.quoteVersion(), checkoutSummary());
      },
      confirmCheckout,
      onCheckoutCompleted,
      onCheckoutFailed,
      checkoutSummary,

      // ------------------------------------------------------------ huỷ, lưu tạm, đơn tạm

      async cancelOrder(): Promise<void> {
        if (!store.hasCustomer() && store.isEmpty() && store.draftId() === null) {
          resetOrder();
          return;
        }
        if (
          !(await ask('Xác nhận hủy hóa đơn', cancelQuestion(store.draftId()), 'Huỷ đơn', true))
        ) {
          return;
        }
        const id = store.draftId();
        if (id === null) {
          notifier.info('Đã hủy thành công hóa đơn');
          resetOrder();
          return;
        }
        const current = epoch.value;
        requests.submit(async () => {
          if (current !== epoch.value) {
            return;
          }
          try {
            await call(sales.salesDeleteDraft(id, quiet()));
            notifier.info('Đã hủy thành công hóa đơn lưu tạm');
            resetOrder();
            void reloadDrafts();
          } catch (error) {
            const problem = toProblem(error);
            if (problem.code === 'DRAFT_NOT_FOUND') {
              notifier.info(`Đơn lưu tạm ${id} đã không còn, đã hủy hóa đơn hiện tại`);
              resetOrder();
              void reloadDrafts();
            } else {
              errorToast('Không thể hủy đơn lưu tạm', problem);
            }
          }
        });
      },
      saveDraft: () => saveDraft(null),
      /** Bấm tab đơn tạm (hoặc "Đơn mới"): giỏ đang có hàng thì hỏi lưu tạm đơn hiện tại trước. */
      async switchTo(draftId: string | null): Promise<void> {
        if (draftId === store.draftId()) {
          focus('search');
          return;
        }
        if (store.isEmpty()) {
          open(draftId);
          return;
        }
        const target = draftId === null ? 'một đơn mới' : `đơn tạm ${draftId}`;
        if (
          !(await ask(
            'Chuyển đơn',
            `Đơn hiện tại chưa xử lí xong. Lưu tạm đơn này rồi mở ${target}? Đơn hiện tại được lưu vào danh sách đơn tạm.`,
            'Lưu tạm và chuyển',
          ))
        ) {
          return;
        }
        await saveDraft(() => open(draftId));
      },
      async deleteDraft(id: string): Promise<void> {
        if (
          !(await ask(
            'Xóa đơn lưu tạm',
            `Bạn có muốn xóa đơn hàng đã lưu tạm này? (${id})`,
            'Xoá',
            true,
          ))
        ) {
          return;
        }
        requests.submit(async () => {
          try {
            await call(sales.salesDeleteDraft(id, quiet()));
            notifier.success(`Đã xóa thành công đơn lưu tạm ${id}`);
            if (store.draftId() === id) {
              patchState(store, { draftId: null });
            }
            void reloadDrafts();
          } catch (error) {
            errorToast(`Không thể xóa đơn lưu tạm ${id}`, toProblem(error));
          }
        });
      },
      async deleteMyDrafts(): Promise<void> {
        if (
          !(await ask(
            'Xóa đơn lưu tạm',
            'Bạn có muốn xóa toàn bộ đơn lưu tạm do bạn tạo (Không thể phục hồi)?',
            'Xoá tất cả',
            true,
          ))
        ) {
          return;
        }
        requests.submit(async () => {
          try {
            const result = await call(sales.salesDeleteMyDrafts(quiet()));
            const deleted = (result as Record<string, unknown>)['deleted'] ?? 0;
            notifier.success(`Đã xóa ${deleted} đơn lưu tạm của bạn`);
            void reloadDrafts();
          } catch (error) {
            errorToast('Không thể xóa đơn lưu tạm', toProblem(error));
          }
        });
      },

      // ------------------------------------------------------------ lưu trong thẻ

      snapshot,
      persist(attemptId: string | null): void {
        saveSnapshot(storage, auth.employee()?.employeeId, snapshot(attemptId));
      },
      /** Tải lại trang: lấy lại đơn đang lập rồi báo giá lại theo giá hiện tại. */
      restore(): void {
        const snapshot = loadSnapshot(storage, auth.employee()?.employeeId);
        if (!snapshot) {
          return;
        }
        patchState(store, {
          restoring: true,
          customer: snapshot.customer,
          draftId: snapshot.draftId,
          selectedPromotionId: snapshot.selectedPromotionId,
          voucherCode: snapshot.voucherCode,
        });
        if (snapshot.items.length === 0) {
          patchState(store, { restoring: false });
          return;
        }
        requestQuote(
          () => snapshot.items.map((item) => ({ ...item })),
          () => {
            notifier.info('Đã lấy lại đơn đang lập trước khi tải lại trang');
          },
          null,
        );
        requests.submit(async () => {
          await restoreAttempt(snapshot);
          patchState(store, { restoring: false });
        });
      },
    };
  }),
  withHooks({
    onInit(store) {
      const checkout = inject(CheckoutStore);
      let attemptId: string | null = null;
      checkout.connect({
        confirm: (method, given) => store.confirmCheckout(method, given),
        paid: (bill, fromDraft) => store.onCheckoutCompleted(bill, fromDraft),
        failed: (problem) => store.onCheckoutFailed(problem),
        attemptChanged: (id) => {
          attemptId = id;
          store.persist(id);
        },
      });
      // Bảng thanh toán đang mở: báo giá đổi thì cập nhật số tiền (như render() của máy quầy).
      effect(() => {
        const version = store.quoteVersion();
        const total = store.totalDue();
        untracked(() => checkout.update(total, version, store.checkoutSummary()));
      });
      effect(() => checkout.setBusy(store.requests.busy()));
      // Giữ đơn đang lập trong thẻ trình duyệt mỗi khi đơn đổi.
      effect(() => {
        store.customer();
        store.cart();
        store.voucherCode();
        store.draftId();
        store.selectedPromotionId();
        if (!store.restoring()) {
          untracked(() => store.persist(attemptId));
        }
      });
    },
  }),
);
