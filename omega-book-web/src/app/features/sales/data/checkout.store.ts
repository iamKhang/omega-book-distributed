import { InjectionToken, computed, inject } from '@angular/core';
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

import { PaymentAttemptControllerService } from '../../../core/api/endpoints/payment-attempt-controller/payment-attempt-controller.service';
import type {
  BillDto,
  CheckoutRequest,
  ManualConfirmRequest,
  PaymentAttemptDto,
  PaymentMethod,
  PaymentProviderDto,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { Problem, toProblem } from '../../../core/errors/problem';
import {
  addNotes,
  cashProblem,
  changeBreakdown,
  changeOf,
  emptyCounts,
  notesTotal,
} from '../../../shared/utils/cash-notes';
import { formatMoney } from '../../../shared/pipes/format';
import { providerName } from './sales-text';

/** Khoảng hỏi trạng thái mã QR (mili giây); test đặt nhỏ hơn. */
export const PAYMENT_POLL_MS = new InjectionToken<number>('PAYMENT_POLL_MS', {
  providedIn: 'root',
  factory: () => 2000,
});

/** Đồng hồ cho đếm ngược mã QR; test thay bằng đồng hồ giả. */
export const CHECKOUT_CLOCK = new InjectionToken<() => number>('CHECKOUT_CLOCK', {
  providedIn: 'root',
  factory: () => () => Date.now(),
});

/** Việc của màn hình Bán hàng mà bảng thanh toán gọi tới. */
export interface CheckoutListener {
  /** Thu ngân xác nhận (đã kiểm tiền khách đưa); màn hình kiểm lại báo giá rồi gửi. */
  confirm(method: PaymentMethod, given: number | null): void;
  /** Đã nhận tiền và máy chủ đã tạo hoá đơn. */
  paid(bill: BillDto, fromDraft: boolean): void;
  /** Không tạo được mã vì lỗi chung (hết hàng, chưa mở ca...). */
  failed(problem: Problem): void;
  /** Mã QR đang chờ thay đổi (để lưu vào bản lưu tạm của thẻ). */
  attemptChanged(attemptId: string | null): void;
}

interface CheckoutState {
  open: boolean;
  method: PaymentMethod;
  counts: number[];
  problem: string | null;
  submitting: boolean;
  busy: boolean;
  totalDue: number;
  version: number;
  summary: string[];
  providers: PaymentProviderDto[];
  attempt: PaymentAttemptDto | null;
  creating: boolean;
  offline: boolean;
  working: boolean;
  deadline: number;
  now: number;
  manualOpen: boolean;
}

export function isGateway(method: PaymentMethod): boolean {
  return method === 'PAYOS' || method === 'MOMO';
}

/** "Đã nhận tiền nhưng chưa tạo được hoá đơn..." (GatewayPane.paidWithoutBill). */
export function paidWithoutBill(attempt: PaymentAttemptDto): string {
  return `Đã nhận tiền nhưng chưa tạo được hoá đơn${attempt.issueDetail ? ': ' + attempt.issueDetail : ''}. Không thu thêm tiền của khách; báo quản lí xử lí ở màn hình Đối soát thanh toán (mã ${attempt.attemptId})`;
}

/** Trạng thái mã QR như GatewayPane của máy quầy. */
export function gatewayStatusText(
  attempt: PaymentAttemptDto | null,
  method: PaymentMethod,
): string {
  if (!attempt) {
    return 'Bấm Enter hoặc "Tạo mã QR" để tạo mã cho đúng số tiền của đơn';
  }
  const name = providerName(attempt.provider ?? method);
  switch (attempt.status) {
    case 'PENDING':
      return 'Đang chờ khách thanh toán…';
    case 'PAID':
      return attempt.bill ? 'Đã nhận tiền, đang in hoá đơn' : paidWithoutBill(attempt);
    case 'EXPIRED':
      return `Mã đã hết hạn, khách chưa trả. Bấm "Tạo lại mã" (Alt+R) nếu khách vẫn muốn trả qua ${name}, hoặc chọn hình thức khác`;
    case 'CANCELLED':
      return 'Đã huỷ mã. Có thể tạo lại mã hoặc chọn hình thức khác';
    default:
      return `Cổng ${name} báo lỗi, chưa thu tiền. Tạo lại mã hoặc chọn hình thức khác`;
  }
}

export function countdownText(secondsLeft: number): string {
  const left = Math.max(0, Math.floor(secondsLeft));
  if (left === 0) {
    return 'Mã sắp hết hạn, đang kiểm tra lần cuối…';
  }
  const mm = String(Math.floor(left / 60)).padStart(2, '0');
  const ss = String(left % 60).padStart(2, '0');
  return `Mã hết hạn sau ${mm}:${ss}`;
}

/**
 * Bảng thanh toán (ngăn kéo bên phải) và thanh toán qua cổng PayOS / MoMo: hình thức, số tờ khách
 * đưa, tiền thối, mã QR (tạo, hỏi trạng thái mỗi 2 giây, đếm ngược theo `secondsLeft` của máy chủ,
 * huỷ, tạo lại, xác nhận tay). Chép CheckoutPanel + GatewayCheckout + GatewayPane của máy quầy.
 * Một bảng cho một màn hình Bán hàng (cấp ở thành phần trang).
 */
export const CheckoutStore = signalStore(
  withState<CheckoutState>({
    open: false,
    method: 'CASH',
    counts: emptyCounts(),
    problem: null,
    submitting: false,
    busy: false,
    totalDue: 0,
    version: 0,
    summary: [],
    providers: [],
    attempt: null,
    creating: false,
    offline: false,
    working: false,
    deadline: 0,
    now: 0,
    manualOpen: false,
  }),
  withProps(() => ({
    _listener: { current: null as CheckoutListener | null },
    _request: { current: null as CheckoutRequest | null },
    _timers: {
      poll: 0 as ReturnType<typeof setInterval> | 0,
      tick: 0 as ReturnType<typeof setInterval> | 0,
    },
    _polling: { current: false },
  })),
  withComputed((store) => {
    const given = computed(() => {
      const total = notesTotal(store.counts());
      return total > 0 ? total : null;
    });
    const change = computed(() => {
      const value = given();
      return value === null ? 0 : changeOf(value, store.totalDue());
    });
    const pending = computed(() => store.attempt()?.status === 'PENDING');
    return {
      given,
      change,
      changeText: computed(() => (given() === null ? '—' : formatMoney(Math.abs(change())))),
      changeLabel: computed(() => (change() < 0 ? 'Khách còn thiếu' : 'Tiền thối lại')),
      changeNotes: computed(() => {
        const breakdown = change() > 0 ? changeBreakdown(change()) : '';
        return breakdown === '' ? '' : `Thối: ${breakdown}`;
      }),
      pending,
      /** Đang có mã chờ khách trả: khoá đổi hình thức, khoá nút xác nhận. */
      locked: pending,
      offers: computed(() => {
        const enabled = (method: PaymentMethod) =>
          store.providers().some((p) => p.method === method && p.enabled);
        return { CASH: true, ATM: true, PAYOS: enabled('PAYOS'), MOMO: enabled('MOMO') };
      }),
      confirmText: computed(() => {
        if (!isGateway(store.method())) {
          return 'Xác nhận thanh toán';
        }
        if (pending()) {
          return 'Đang chờ khách thanh toán…';
        }
        return store.attempt() ? 'Tạo lại mã QR' : 'Tạo mã QR';
      }),
      statusText: computed(() => {
        if (store.creating()) {
          return 'Đang tạo mã thanh toán…';
        }
        if (store.offline() && pending()) {
          return 'Mất kết nối tới máy chủ, đang thử lại… Không thu tiền khác của khách khi chưa rõ kết quả';
        }
        return gatewayStatusText(store.attempt(), store.method());
      }),
      countdown: computed(() =>
        pending() ? countdownText((store.deadline() - store.now()) / 1000) : '',
      ),
    };
  }),
  withMethods((store) => {
    const api = inject(PaymentAttemptControllerService);
    const notifier = inject(Notifier);
    const pollMs = inject(PAYMENT_POLL_MS);
    const clock = inject(CHECKOUT_CLOCK);

    const listener = () => store._listener.current;

    function stopTimers(): void {
      if (store._timers.poll) clearInterval(store._timers.poll);
      if (store._timers.tick) clearInterval(store._timers.tick);
      store._timers.poll = 0;
      store._timers.tick = 0;
    }

    function startTimers(): void {
      if (!store._timers.poll) {
        store._timers.poll = setInterval(() => void poll(), Math.max(100, pollMs));
      }
      if (!store._timers.tick) {
        store._timers.tick = setInterval(() => patchState(store, { now: clock() }), 1000);
      }
    }

    function show(value: PaymentAttemptDto): void {
      const current = store.attempt();
      if (current && current.attemptId !== value.attemptId && current.status === 'PAID') {
        return; // kết quả cũ tới muộn
      }
      const now = clock();
      patchState(store, {
        attempt: value,
        creating: false,
        offline: false,
        deadline: now + value.secondsLeft * 1000,
        now,
      });
      if (value.status === 'PENDING') {
        startTimers();
        listener()?.attemptChanged(value.attemptId ?? null);
        return;
      }
      stopTimers();
      listener()?.attemptChanged(null);
      if (value.status === 'PAID') {
        if (value.bill) {
          listener()?.paid(value.bill, !!store._request.current?.draftId);
        } else {
          patchState(store, { problem: paidWithoutBill(value) });
        }
      }
    }

    async function poll(): Promise<void> {
      const current = store.attempt();
      if (!current?.attemptId || store._polling.current || store.working() || !store.pending()) {
        return;
      }
      store._polling.current = true;
      const id = current.attemptId;
      try {
        const result = await firstValueFrom(api.paymentAttemptGet(id, { context: silentErrors() }));
        if (store.attempt()?.attemptId === id && store.pending()) {
          show(result);
        }
      } catch {
        patchState(store, { offline: true });
      } finally {
        store._polling.current = false;
      }
    }

    /** Tạo mã thất bại; `true` nếu đã báo ngay trên bảng. */
    function startFailed(problem: Problem): void {
      patchState(store, { submitting: false, creating: false });
      if (
        problem.code === 'PAYMENT_GATEWAY_ERROR' ||
        problem.code === 'PAYMENT_PROVIDER_DISABLED' ||
        problem.code === 'PAYMENT_PENDING' ||
        problem.code === 'PAYMENT_METHOD_NOT_SUPPORTED'
      ) {
        patchState(store, { problem: `Không tạo được mã thanh toán: ${problem.message}` });
        return;
      }
      listener()?.failed(problem);
    }

    async function create(request: CheckoutRequest): Promise<void> {
      store._request.current = request;
      patchState(store, { creating: true, working: true });
      try {
        const created = await firstValueFrom(
          api.paymentAttemptStart(request, { context: silentErrors() }),
        );
        patchState(store, { working: false, submitting: false });
        show(created);
      } catch (error) {
        patchState(store, { working: false });
        startFailed(toProblem(error));
      }
    }

    async function cancel(closing: boolean): Promise<void> {
      const current = store.attempt();
      if (!current?.attemptId || !store.pending() || store.working()) {
        return;
      }
      patchState(store, { working: true });
      stopTimers();
      try {
        const result = await firstValueFrom(
          api.paymentAttemptCancel(
            current.attemptId,
            { reason: 'Thu ngân huỷ mã' },
            { context: silentErrors() },
          ),
        );
        patchState(store, { working: false });
        if (closing && result.status === 'PAID') {
          notifier.info(`Khách đã trả trước khi huỷ mã ${current.attemptId}`);
        }
        show(result);
      } catch (error) {
        patchState(store, { working: false });
        const problem = toProblem(error);
        if (closing) {
          notifier.error(
            `Chưa huỷ được mã ${current.attemptId}, mã sẽ tự hết hạn`,
            problem.message,
          );
        } else {
          notifier.error('Không huỷ được mã', problem.message);
          show(current);
        }
      }
    }

    return {
      connect(value: CheckoutListener): void {
        store._listener.current = value;
      },
      setProviders(providers: PaymentProviderDto[]): void {
        patchState(store, { providers });
        const offers = store.offers();
        if (!offers[store.method()]) {
          patchState(store, { method: 'CASH' });
        }
      },
      setBusy(busy: boolean): void {
        patchState(store, { busy });
      },
      /** Mở bảng cho báo giá đang hiện. */
      openPanel(totalDue: number, version: number, summary: string[]): void {
        stopTimers();
        store._request.current = null;
        patchState(store, {
          open: true,
          method: 'CASH',
          counts: emptyCounts(),
          problem: null,
          submitting: false,
          totalDue,
          version,
          summary,
          attempt: null,
          creating: false,
          offline: false,
          working: false,
        });
      },
      /**
       * Báo giá đổi khi bảng đang mở: số tiền phải trả khác trước thì xoá tiền khách đưa và báo để
       * thu ngân kiểm tra lại.
       */
      update(totalDue: number, version: number, summary: string[]): void {
        if (!store.open()) {
          return;
        }
        const changed = Math.abs(totalDue - store.totalDue()) > 0.5;
        patchState(store, { totalDue, version, summary });
        if (changed) {
          patchState(store, {
            counts: emptyCounts(),
            problem: 'Số tiền phải trả vừa thay đổi, kiểm tra lại với khách trước khi thanh toán',
          });
        }
      },
      select(method: PaymentMethod): void {
        if (store.locked() || !store.offers()[method] || store.method() === method) {
          return;
        }
        patchState(store, { method, attempt: null, problem: null });
      },
      addNote(index: number, delta: number): void {
        if (store.method() !== 'CASH') {
          return;
        }
        patchState(store, { counts: addNotes(store.counts(), index, delta), problem: null });
      },
      clearNotes(): void {
        patchState(store, { counts: emptyCounts() });
      },
      showProblem(problem: string): void {
        patchState(store, { problem });
      },
      /** Gửi xong mà không thành công (hoặc bị chặn trước khi gửi): cho bấm lại. */
      submitFinished(): void {
        patchState(store, { submitting: false, creating: false });
      },
      /** Enter hoặc "Xác nhận thanh toán" / "Tạo mã QR". */
      submit(): void {
        if (store.busy() || store.submitting() || store.locked() || store.working()) {
          return;
        }
        const method = store.method();
        const given = method === 'CASH' ? store.given() : null;
        if (method === 'CASH') {
          const error = cashProblem(given, store.totalDue());
          if (error) {
            patchState(store, { problem: error });
            return;
          }
        }
        patchState(store, { problem: null, submitting: true, creating: isGateway(method) });
        listener()?.confirm(method, given);
      },
      /** Màn hình đã kiểm báo giá: tạo mã QR cho đơn này. */
      create,
      /** Mở lại mã đang chờ sau khi tải lại trang. */
      resume(
        attempt: PaymentAttemptDto,
        totalDue: number,
        version: number,
        summary: string[],
      ): void {
        const method: PaymentMethod = attempt.provider === 'MOMO' ? 'MOMO' : 'PAYOS';
        patchState(store, {
          open: true,
          method,
          counts: emptyCounts(),
          problem: null,
          submitting: false,
          totalDue,
          version,
          summary,
          attempt: null,
        });
        show(attempt);
      },
      setRequest(request: CheckoutRequest): void {
        store._request.current = request;
      },
      poll,
      cancel: () => cancel(false),
      async regenerate(): Promise<void> {
        const current = store.attempt();
        const request = store._request.current;
        if (!current?.attemptId || !request || store.working()) {
          return;
        }
        if (store.pending()) {
          // Huỷ mã cũ trước: khách đã trả mã cũ thì hoàn tất đơn, không tạo mã mới
          patchState(store, { working: true });
          stopTimers();
          try {
            const result = await firstValueFrom(
              api.paymentAttemptCancel(
                current.attemptId,
                { reason: 'Tạo lại mã' },
                { context: silentErrors() },
              ),
            );
            patchState(store, { working: false });
            if (result.status === 'PAID') {
              show(result);
              return;
            }
            show(result);
          } catch (error) {
            patchState(store, { working: false });
            notifier.error('Không huỷ được mã cũ', toProblem(error).message);
            show(current);
            return;
          }
        }
        await create(request);
      },
      openManual(): void {
        const current = store.attempt();
        if (!current || store.working() || current.status === 'PAID') {
          return;
        }
        stopTimers();
        patchState(store, { manualOpen: true });
      },
      closeManual(): void {
        patchState(store, { manualOpen: false });
        if (store.pending()) {
          startTimers();
          void poll();
        }
      },
      /** Xác nhận tay đã nhận tiền; trả lỗi để hộp thoại hiện, `null` nếu xong. */
      async manualConfirm(body: ManualConfirmRequest): Promise<Problem | null> {
        const current = store.attempt();
        if (!current?.attemptId) {
          return null;
        }
        patchState(store, { working: true });
        try {
          const result = await firstValueFrom(
            api.paymentAttemptManualConfirm(current.attemptId, body, { context: silentErrors() }),
          );
          patchState(store, { working: false, manualOpen: false });
          show(result);
          return null;
        } catch (error) {
          patchState(store, { working: false });
          return toProblem(error);
        }
      },
      /** Đóng bảng: mã đang chờ thì huỷ (khách đã trả đúng lúc đó vẫn hoàn tất đơn). */
      async close(): Promise<void> {
        if (!store.open()) {
          return;
        }
        patchState(store, { open: false, manualOpen: false });
        if (store.pending()) {
          await cancel(true);
        } else {
          stopTimers();
        }
      },
      /** Đóng bảng sau khi thanh toán xong (không huỷ gì). */
      finish(): void {
        stopTimers();
        store._request.current = null;
        patchState(store, { open: false, manualOpen: false, attempt: null, submitting: false });
      },
      /** Dừng hỏi trạng thái và đếm ngược (khi huỷ màn hình). */
      stopTimers,
    };
  }),
  withHooks({
    onDestroy(store) {
      store.stopTimers();
    },
  }),
);
