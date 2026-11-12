import { computed, inject } from '@angular/core';
import { patchState, signalStore, withComputed, withMethods, withState } from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AccessService } from '../access/access.service';
import { CashSessionControllerService } from '../api/endpoints/cash-session-controller/cash-session-controller.service';
import { PettyCashControllerService } from '../api/endpoints/petty-cash-controller/petty-cash-controller.service';
import { RegisterControllerService } from '../api/endpoints/register-controller/register-controller.service';
import type {
  CashDropDto,
  CashSessionDto,
  CloseCashSessionRequest,
  Confirmation,
  PettyCashDto,
  PettyCashKind,
  PettyCashPolicyDto,
  PettyCashRequest,
} from '../api/model';
import { AuthService } from '../auth/auth.service';
import { DeviceService } from '../device/device.service';
import { silentErrors } from '../errors/http-context';
import { Notifier } from '../errors/notifier';
import { Problem, describe, toProblem } from '../errors/problem';
import { PdfPrinter } from '../../shared/utils/pdf-printer';
import { CountLine } from '../../shared/utils/cash-notes';
import { formatDate, formatMoney } from '../../shared/pipes/format';
import { kindLabel, pettyPdfUrl, pettyTotalLines } from './petty-cash-rules';

/** Hộp thoại ca đang mở trên thanh ca (một lúc một hộp thoại). */
export type CashDialog =
  'open' | 'actions' | 'drop' | 'petty' | 'close' | 'result' | 'explain' | null;

/** Kết quả gửi phiếu thu / chi: phiếu đã lập, hoặc lỗi (hộp thoại hiện theo ô). */
export type PettyResult =
  | { readonly slip: PettyCashDto; readonly problem?: undefined }
  | { readonly slip?: undefined; readonly problem: Problem };

interface CashState {
  /** Ca đang mở của quầy của máy này (đã tải chi tiết), `null` nếu chưa mở hoặc chưa tải. */
  session: CashSessionDto | null;
  /** Ca vừa kết (hiện kết quả, giải trình, in phiếu). */
  closed: CashSessionDto | null;
  loading: boolean;
  /** Lỗi tải trạng thái ca (mạng, quyền). */
  error: string | null;
  dialog: CashDialog;
  /** Tiền để lại mặc định cho ca sau (cài đặt quỹ của cửa hàng), `null` khi chưa tải được. */
  defaultFloat: number | null;
  /**
   * Ca đang kết từ màn hình Ca thu ngân (kết ca hộ, hoặc ca của mình ở quầy khác), `null` khi kết ca
   * của quầy máy này từ thanh ca.
   */
  target: CashSessionDto | null;
  /** Hạn mức duyệt chi, khoản mục (tải khi mở hộp thoại phiếu thu / chi). */
  pettyPolicy: PettyCashPolicyDto | null;
  /** Loại phiếu chọn sẵn khi mở hộp thoại. */
  pettyKind: PettyCashKind;
  /** Phiếu vừa lập (hỏi in phiếu), `null` khi đang nhập. */
  pettyCreated: PettyCashDto | null;
  /** Tăng mỗi lần lập được phiếu: màn hình Phiếu thu chi tải lại danh sách. */
  pettyVersion: number;
}

const EPSILON = 0.5;

export function varianceText(variance: number | null | undefined): string {
  if (variance === null || variance === undefined) {
    return '';
  }
  if (Math.abs(variance) < EPSILON) {
    return 'Khớp';
  }
  return (variance > 0 ? 'Thừa ' : 'Thiếu ') + formatMoney(Math.abs(variance));
}

export function signedMoney(value: number): string {
  return (value > 0 ? '+' : '-') + formatMoney(Math.abs(value));
}

export function hasVariance(session: CashSessionDto | null | undefined): boolean {
  return (
    session?.variance !== null &&
    session?.variance !== undefined &&
    Math.abs(session.variance) >= EPSILON
  );
}

/** Các dòng kết quả kết ca như máy quầy JavaFX (CashDialogs.closeSummary). */
export function closeSummary(closed: CashSessionDto): string[] {
  const lines = [`Tiền đếm được: ${formatMoney(closed.counted)}`];
  if (closed.expected !== null && closed.expected !== undefined) {
    lines.push(`Tiền phải có: ${formatMoney(closed.expected)}`);
  }
  if (closed.variance !== null && closed.variance !== undefined) {
    lines.push(`Chênh lệch: ${varianceText(closed.variance)}`);
  }
  lines.push(...pettyTotalLines(closed.totals));
  lines.push(
    `Để lại cho ca sau: ${formatMoney(closed.keptFloat)}, nộp: ${formatMoney(closed.handedOver)}`,
  );
  if (closed.needsReview && !closed.reviewedByName) {
    lines.push('Chênh lệch vượt ngưỡng: cần quản lí xác nhận trước khi kết toán ngày.');
  }
  return lines;
}

/** "Quầy 2 · ca CA... của Nguyễn A, mở lúc 22/12/2026 08:30" (CashDialogs.SessionRef.describe). */
export function describeSession(session: CashSessionDto): string {
  return `${session.registerName} · ca ${session.sessionId} của ${session.openedByName}, mở lúc ${formatDate(session.openedAt, 'datetime')}`;
}

/**
 * Ca thu ngân của quầy gắn với máy này (kế hoạch mục 6.3): trạng thái máy (đã đăng kí, bị thu hồi),
 * ca đang mở, mở ca, nộp tiền giữa ca, kết ca (đếm mù, đồng kiểm), giải trình chênh lệch, in phiếu
 * kết ca. Quầy luôn lấy theo cookie mã máy ở máy chủ, trình duyệt không chọn quầy. Dùng chung cho
 * thanh ca ở khung ứng dụng và màn hình Bán hàng.
 */
export const CashRegisterStore = signalStore(
  { providedIn: 'root' },
  withState<CashState>({
    session: null,
    closed: null,
    loading: false,
    error: null,
    dialog: null,
    defaultFloat: null,
    target: null,
    pettyPolicy: null,
    pettyKind: 'CASH_OUT',
    pettyCreated: null,
    pettyVersion: 0,
  }),
  withComputed((store) => {
    const devices = inject(DeviceService);
    const auth = inject(AuthService);
    const access = inject(AccessService);
    const device = computed(() => devices.device());
    const registered = computed(() => devices.status() === 'ACTIVE');
    const openSessionId = computed(() =>
      registered() ? (devices.current()?.openSessionId ?? null) : null,
    );
    const mine = computed(() => {
      const session = store.session();
      const me = auth.employee()?.employeeId;
      return !!session && !!me && session.openedById === me;
    });
    /** Ca của hộp thoại kết ca: ca chọn ở màn hình Ca thu ngân, không thì ca của quầy máy này. */
    const closing = computed(() => store.target() ?? store.session());
    return {
      device,
      closing,
      /** Người đăng nhập là người mở ca đang kết (không phải kết hộ). */
      closingMine: computed(() => {
        const me = auth.employee()?.employeeId;
        return !!me && closing()?.openedById === me;
      }),
      registered,
      openSessionId,
      isOpen: computed(() => openSessionId() !== null),
      mine,
      /** Kết được ca: người mở ca hoặc người có quyền quản lý quỹ tại cửa hàng. */
      canClose: computed(
        () =>
          openSessionId() !== null &&
          (mine() || access.canAt('CASH_MANAGE', device()?.storeId ?? null)),
      ),
      /** Lập được phiếu thu / chi ở quầy của máy (quyền tại cửa hàng gốc là cửa hàng của quầy). */
      canPetty: computed(() => access.canAt('PETTY_CASH_CREATE', device()?.storeId ?? null)),
      /** Câu báo khi máy chưa bán được (chưa đăng kí, thu hồi, quầy ngưng), `null` nếu được. */
      deviceProblem: computed<string | null>(() => {
        switch (devices.status()) {
          case 'ACTIVE':
            return null;
          case 'REVOKED':
            return 'Máy này đã bị thu hồi khỏi quầy. Nhờ quản lí đăng kí lại máy ở Quản trị hệ thống › Máy quầy.';
          case 'REGISTER_INACTIVE':
            return 'Quầy của máy này đã ngưng dùng. Nhờ quản lí đăng kí máy vào quầy khác.';
          case 'NOT_REGISTERED':
            return 'Máy này chưa được đăng kí làm quầy thu ngân. Nhờ quản lí đăng kí ở Quản trị hệ thống › Máy quầy.';
          default:
            return devices.unavailable() ? 'Không kiểm tra được máy quầy, kiểm tra mạng.' : null;
        }
      }),
      /** Chữ trên thanh ca. */
      label: computed(() => {
        if (!registered()) {
          return 'Chưa có quầy';
        }
        const id = openSessionId();
        return id ? `Ca ${id}` : 'Chưa mở ca';
      }),
    };
  }),
  withMethods((store) => {
    const devices = inject(DeviceService);
    const api = inject(CashSessionControllerService);
    const registers = inject(RegisterControllerService);
    const petty = inject(PettyCashControllerService);
    const notifier = inject(Notifier);
    const printer = inject(PdfPrinter);

    const fail = (prefix: string, error: unknown): Problem => {
      const problem = toProblem(error);
      notifier.error(prefix, problem.message);
      return problem;
    };

    async function loadSession(): Promise<void> {
      const id = store.openSessionId();
      if (!id) {
        patchState(store, { session: null, error: null });
        return;
      }
      if (store.session()?.sessionId === id) {
        return;
      }
      try {
        const session = await firstValueFrom(api.cashSessionGet(id, { context: silentErrors() }));
        patchState(store, { session, error: null });
      } catch (error) {
        patchState(store, { session: null, error: describe(toProblem(error)) });
      }
    }

    /** Hỏi lại máy chủ: quầy của máy, ca đang mở. */
    async function refresh(): Promise<void> {
      patchState(store, { loading: true });
      try {
        await devices.refresh();
        patchState(store, { session: null });
        await loadSession();
      } finally {
        patchState(store, { loading: false });
      }
    }

    async function loadDefaultFloat(storeId: string | null | undefined): Promise<void> {
      if (!storeId) {
        return;
      }
      try {
        const settings = await firstValueFrom(
          registers.registerSettings(storeId, { context: silentErrors() }),
        );
        patchState(store, { defaultFloat: settings.openingFloat });
      } catch (error) {
        patchState(store, { defaultFloat: null });
        fail('Không tải được tiền lẻ đầu ca mặc định', error);
      }
    }

    return {
      refresh,
      loadSession,
      closeDialog(): void {
        patchState(store, { dialog: null, target: null });
      },
      /**
       * Alt+C (F10 của máy quầy): chưa mở ca thì mở hộp thoại mở ca, đang mở ca thì chọn nộp tiền
       * hoặc kết ca. Máy chưa đăng kí thì báo.
       */
      showActions(): void {
        const problem = store.deviceProblem();
        if (problem) {
          notifier.warn('Chưa dùng được quầy', problem);
          return;
        }
        patchState(store, { dialog: store.isOpen() ? 'actions' : 'open' });
      },
      showOpen(): void {
        const problem = store.deviceProblem();
        if (problem) {
          notifier.warn('Chưa dùng được quầy', problem);
          return;
        }
        patchState(store, { dialog: 'open' });
      },
      async showDrop(): Promise<void> {
        await loadSession();
        if (store.session()) {
          patchState(store, { dialog: 'drop' });
        }
      },
      async showClose(): Promise<void> {
        await loadSession();
        if (!store.session()) {
          return;
        }
        if (!store.canClose()) {
          notifier.warn(
            'Không kết được ca',
            'Chỉ người mở ca hoặc quản lí quỹ mới kết được ca này',
          );
          return;
        }
        patchState(store, { dialog: 'close', target: null });
        await loadDefaultFloat(store.device()?.storeId);
      },

      /**
       * Kết ca từ màn hình Ca thu ngân (CashSessionsView.close → CashDialogs.close): ca của người khác
       * là kết hộ (máy chủ kiểm quyền quản lý quỹ tại cửa hàng, máy nào cũng được). Cùng hộp thoại
       * đếm mù, đồng kiểm, kết quả và giải trình với thanh ca.
       */
      async showCloseFor(session: CashSessionDto): Promise<void> {
        if (store.dialog() !== null) {
          return;
        }
        patchState(store, { target: session, closed: null, dialog: 'close' });
        await loadDefaultFloat(session.storeId);
      },
      /**
       * Hộp thoại lập phiếu thu / chi (từ thanh ca, hộp chọn việc hoặc màn hình Phiếu thu chi): máy
       * phải là quầy đang mở ca. Tải hạn mức duyệt chi mỗi lần mở (cài đặt có thể vừa đổi).
       */
      async showPetty(kind: PettyCashKind = 'CASH_OUT'): Promise<void> {
        const problem = store.deviceProblem();
        if (problem) {
          notifier.warn('Chưa dùng được quầy', problem);
          return;
        }
        if (!store.isOpen()) {
          notifier.warn(
            `${store.device()?.registerName ?? 'Quầy'} chưa mở ca`,
            'Mở ca trước khi lập phiếu thu / chi',
          );
          patchState(store, { dialog: 'open' });
          return;
        }
        try {
          const policy = await firstValueFrom(petty.pettyCashPolicy({ context: silentErrors() }));
          patchState(store, {
            pettyPolicy: policy,
            pettyKind: kind,
            pettyCreated: null,
            dialog: 'petty',
          });
        } catch (error) {
          fail('Không tải được hạn mức phiếu chi', error);
        }
      },

      /** Lập phiếu ở quầy của máy (máy chủ lấy quầy, ca theo cookie mã máy). */
      async createPetty(request: PettyCashRequest): Promise<PettyResult> {
        try {
          const slip = await firstValueFrom(
            petty.pettyCashCreate(request, { context: silentErrors() }),
          );
          notifier.success(
            `Đã lập ${kindLabel(slip.kind).toLowerCase()} ${slip.pettyCashId}: ${formatMoney(slip.amount)}`,
          );
          patchState(store, {
            pettyCreated: slip,
            pettyVersion: store.pettyVersion() + 1,
          });
          return { slip };
        } catch (error) {
          const problem = toProblem(error);
          if (problem.code === 'CASH_SESSION_REQUIRED' || problem.code?.startsWith('DEVICE_')) {
            notifier.error('Không lập được phiếu', problem.message);
            patchState(store, { dialog: null });
            void refresh();
          }
          // Lỗi khác (ô nhập, hạn mức, người duyệt, két không đủ): hộp thoại hiện ngay tại chỗ.
          return { problem };
        }
      },

      /** In phiếu thu / chi (PDF của máy chủ). */
      async printPetty(id: string): Promise<void> {
        try {
          await printer.print(pettyPdfUrl(id));
        } catch (error) {
          fail('Không thể xuất phiếu', error);
        }
      },

      showResult(): void {
        if (store.closed() && store.dialog() === 'explain') {
          patchState(store, { dialog: 'result' });
        }
      },
      showExplain(): void {
        if (store.closed()) {
          patchState(store, { dialog: 'explain' });
        }
      },

      /**
       * Thanh toán bị từ chối vì quầy chưa mở ca: hỏi lại máy chủ rồi mở hộp thoại mở ca (FX
       * CashBar.requireOpenSession).
       */
      async requireOpenSession(): Promise<void> {
        await refresh();
        const name = store.device()?.registerName ?? 'Quầy';
        const problem = store.deviceProblem();
        if (problem) {
          notifier.warn('Chưa dùng được quầy', problem);
        } else if (store.isOpen()) {
          notifier.info(`${name} đã có ca đang mở, vui lòng thanh toán lại`);
        } else {
          notifier.warn(`${name} chưa mở ca. Vui lòng mở ca trước khi thanh toán`);
          patchState(store, { dialog: 'open' });
        }
      },

      /** Mở ca ở quầy của máy (máy chủ lấy quầy theo cookie mã máy). */
      async open(counts: CountLine[], note: string | null): Promise<CashSessionDto | null> {
        const name = store.device()?.registerName ?? 'quầy';
        try {
          const session = await firstValueFrom(
            api.cashSessionOpen({ counts, note: note || undefined }, { context: silentErrors() }),
          );
          notifier.success(
            `Đã mở ca ${session.sessionId} tại ${name}, tiền đầu ca ${formatMoney(session.openingCounted)}`,
          );
          if (
            session.openingExpected !== null &&
            session.openingExpected !== undefined &&
            Math.abs(session.openingCounted - session.openingExpected) >= EPSILON
          ) {
            notifier.warn(
              `Tiền đầu ca lệch ${signedMoney(session.openingCounted - session.openingExpected)} so với số ca trước để lại (${formatMoney(session.openingExpected)})`,
            );
          }
          patchState(store, { dialog: null });
          await devices.refresh();
          patchState(store, { session });
          return session;
        } catch (error) {
          fail('Không mở được ca', error);
          void refresh();
          return null;
        }
      },

      async drop(
        counts: CountLine[],
        note: string | null,
        approver: Confirmation,
      ): Promise<CashDropDto | null> {
        const session = store.session();
        if (!session?.sessionId) {
          return null;
        }
        try {
          const drop = await firstValueFrom(
            api.cashSessionDrop(
              session.sessionId,
              { counts, note: note || undefined, approver },
              { context: silentErrors() },
            ),
          );
          notifier.success(
            `Đã nộp ${formatMoney(drop.amount)} (phiếu ${drop.dropId}), ${drop.approvedByName} xác nhận`,
          );
          patchState(store, { dialog: null });
          return drop;
        } catch (error) {
          fail('Không nộp được tiền', error);
          return null;
        }
      },

      async close(request: CloseCashSessionRequest): Promise<CashSessionDto | null> {
        const session = store.closing();
        if (!session?.sessionId) {
          return null;
        }
        try {
          const closed = await firstValueFrom(
            api.cashSessionClose(session.sessionId, request, { context: silentErrors() }),
          );
          const own =
            store.target() === null || store.target()?.sessionId === store.session()?.sessionId;
          patchState(store, {
            closed,
            dialog: 'result',
            target: null,
            session: own ? null : store.session(),
          });
          await devices.refresh();
          return closed;
        } catch (error) {
          fail('Không kết được ca', error);
          return null;
        }
      },

      async explain(text: string): Promise<CashSessionDto | null> {
        const closed = store.closed();
        if (!closed?.sessionId) {
          return null;
        }
        try {
          const saved = await firstValueFrom(
            api.cashSessionExplain(closed.sessionId, { note: text }, { context: silentErrors() }),
          );
          patchState(store, { closed: saved, dialog: 'result' });
          notifier.success('Đã lưu giải trình chênh lệch');
          return saved;
        } catch (error) {
          fail('Không lưu được giải trình', error);
          return null;
        }
      },

      /** In phiếu kết ca (PDF của máy chủ). */
      async print(sessionId: string): Promise<void> {
        try {
          await printer.print(`/api/cash-sessions/${encodeURIComponent(sessionId)}/pdf`);
        } catch (error) {
          fail('Không thể xuất phiếu kết ca', error);
        }
      },

      finishClose(): void {
        patchState(store, { dialog: null, closed: null, target: null });
      },
    };
  }),
);
