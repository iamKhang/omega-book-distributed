/**
 * Bảng phím tắt của bản web: một chỗ duy nhất, bảng phím tắt (F1) đọc từ đây. So với máy quầy
 * JavaFX, các phím trình duyệt giữ (F5 nạp lại, F6 thanh địa chỉ, F7 duyệt bằng con trỏ, F10 menu)
 * được đổi sang Alt+chữ (kế hoạch mục 6.5); phím so theo `event.code` (vị trí phím) nên Option+số
 * trên macOS, bàn phím tiếng Việt (Telex, VNI) vẫn đúng.
 */
export interface HotkeyDef {
  readonly id: string;
  /** KeyboardEvent.code: 'F1', 'KeyK', 'Digit1', 'Slash', 'Enter'... */
  readonly code: string;
  readonly ctrl?: boolean;
  readonly alt?: boolean;
  readonly shift?: boolean;
  readonly group: string;
  readonly label: string;
  /** Chạy cả khi con trỏ đang ở ô nhập chữ (Ctrl+K, F9...). Mặc định không. */
  readonly inInput?: boolean;
  /** Phím của máy quầy JavaFX, khi bản web phải đổi. */
  readonly fx?: string;
  /** Giai đoạn có màn hình dùng phím (W1...), chưa có thì bảng phím tắt ghi chú. */
  readonly phase?: string;
}

export const GROUP_GENERAL = 'Chung';
export const GROUP_ORDER = 'Đơn hàng';
export const GROUP_CUSTOMER = 'Khách hàng, giảm giá';
export const GROUP_CART = 'Sản phẩm, giỏ hàng';
export const GROUP_PAYMENT = 'Bảng thanh toán';

const NOTES = [
  '500.000',
  '200.000',
  '100.000',
  '50.000',
  '20.000',
  '10.000',
  '5.000',
  '2.000',
  '1.000',
  '500',
];

export const HOTKEYS: readonly HotkeyDef[] = [
  { id: 'help', code: 'F1', group: GROUP_GENERAL, label: 'Bảng phím tắt này', inInput: true },
  {
    id: 'help.question',
    code: 'Slash',
    shift: true,
    group: GROUP_GENERAL,
    label: 'Bảng phím tắt này (?)',
  },
  {
    id: 'palette',
    code: 'KeyK',
    ctrl: true,
    group: GROUP_GENERAL,
    label: 'Tìm nhanh màn hình, lệnh',
    inInput: true,
  },
  {
    id: 'sidebar',
    code: 'KeyB',
    ctrl: true,
    group: GROUP_GENERAL,
    label: 'Ẩn/hiện thanh menu',
    inInput: true,
  },

  {
    id: 'sales.checkout',
    code: 'F9',
    group: GROUP_ORDER,
    label: 'Thanh toán',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'sales.checkout.enter',
    code: 'Enter',
    ctrl: true,
    group: GROUP_ORDER,
    label: 'Thanh toán',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'sales.saveDraft',
    code: 'F2',
    group: GROUP_ORDER,
    label: 'Lưu tạm đơn',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'sales.drafts',
    code: 'F3',
    group: GROUP_ORDER,
    label: 'Danh sách đơn tạm',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'sales.cancel',
    code: 'F4',
    group: GROUP_ORDER,
    label: 'Huỷ đơn',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'sales.cash',
    code: 'KeyC',
    alt: true,
    group: GROUP_ORDER,
    label: 'Ca thu ngân: mở ca, nộp tiền, kết ca',
    inInput: true,
    fx: 'F10',
    phase: 'W1',
  },

  {
    id: 'sales.customerPhone',
    code: 'F8',
    group: GROUP_CUSTOMER,
    label: 'Nhập số điện thoại khách',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'sales.walkIn',
    code: 'KeyL',
    alt: true,
    group: GROUP_CUSTOMER,
    label: 'Khách lẻ (khách mặc định)',
    inInput: true,
    fx: 'F6',
    phase: 'W1',
  },
  {
    id: 'sales.orderPromotion',
    code: 'KeyK',
    alt: true,
    group: GROUP_CUSTOMER,
    label: 'Chọn khuyến mãi hoá đơn',
    inInput: true,
    fx: 'F5',
    phase: 'W1',
  },
  {
    id: 'sales.voucher',
    code: 'KeyV',
    alt: true,
    group: GROUP_CUSTOMER,
    label: 'Nhập mã voucher',
    inInput: true,
    fx: 'F7',
    phase: 'W1',
  },

  {
    id: 'sales.search',
    code: 'KeyF',
    ctrl: true,
    group: GROUP_CART,
    label: 'Ô tìm/quét (Esc cũng về đây)',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'sales.editQuantity',
    code: 'KeyQ',
    ctrl: true,
    group: GROUP_CART,
    label: 'Sửa số lượng dòng chọn',
    inInput: true,
    phase: 'W1',
  },

  ...NOTES.map<HotkeyDef>((note, index) => ({
    id: `payment.note.${index}`,
    code: `Digit${(index + 1) % 10}`,
    alt: true,
    group: GROUP_PAYMENT,
    label: `Thêm một tờ ${note}`,
    inInput: true,
    phase: 'W1',
  })),
  {
    id: 'payment.clearNotes',
    code: 'Backspace',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Xoá hết số tờ',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'payment.cash',
    code: 'KeyT',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Tiền mặt',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'payment.atm',
    code: 'KeyA',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'ATM',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'payment.payos',
    code: 'KeyP',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Chuyển khoản QR (PayOS)',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'payment.momo',
    code: 'KeyM',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Ví MoMo',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'payment.regenerate',
    code: 'KeyR',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Tạo lại mã QR',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'payment.cancelQr',
    code: 'KeyX',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Huỷ mã QR',
    inInput: true,
    phase: 'W1',
  },
  {
    id: 'payment.manualConfirm',
    code: 'KeyN',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Xác nhận tay đã nhận tiền chuyển khoản',
    inInput: true,
    phase: 'W1',
  },
];

/**
 * Tổ hợp trình duyệt giữ hoặc không chặn được, không được dùng trong bảng phím tắt
 * (hotkeys.spec.ts kiểm tra).
 */
export const RESERVED: readonly Pick<HotkeyDef, 'code' | 'ctrl' | 'alt' | 'shift'>[] = [
  { code: 'F5' },
  { code: 'F5', ctrl: true },
  { code: 'F6' },
  { code: 'F7' },
  { code: 'F10' },
  { code: 'F11' },
  { code: 'F12' },
  { code: 'KeyW', ctrl: true },
  { code: 'KeyN', ctrl: true },
  { code: 'KeyT', ctrl: true },
  { code: 'KeyN', ctrl: true, shift: true },
  { code: 'KeyT', ctrl: true, shift: true },
  { code: 'KeyR', ctrl: true },
  { code: 'KeyL', ctrl: true },
  { code: 'Tab', ctrl: true },
  { code: 'KeyD', alt: true },
  { code: 'KeyE', alt: true },
  { code: 'KeyF', alt: true },
  { code: 'ArrowLeft', alt: true },
  { code: 'ArrowRight', alt: true },
  { code: 'F4', alt: true },
];

const KEY_NAMES: Record<string, string> = {
  Slash: '?',
  Enter: 'Enter',
  Backspace: 'Backspace',
  Escape: 'Esc',
};

/** Tên phím để hiện: "Ctrl+K", "Alt+1", "F9". */
export function hotkeyLabel(def: Pick<HotkeyDef, 'code' | 'ctrl' | 'alt' | 'shift'>): string {
  const parts: string[] = [];
  if (def.ctrl) parts.push('Ctrl');
  if (def.alt) parts.push('Alt');
  if (def.shift && def.code !== 'Slash') parts.push('Shift');
  const code = def.code;
  const key =
    KEY_NAMES[code] ??
    (code.startsWith('Key') ? code.slice(3) : code.startsWith('Digit') ? code.slice(5) : code);
  parts.push(key);
  return parts.join('+');
}

/** Sự kiện bàn phím khớp phím tắt (Ctrl hoặc ⌘ trên macOS đều tính là Ctrl). */
export function matchesHotkey(
  def: Pick<HotkeyDef, 'code' | 'ctrl' | 'alt' | 'shift'>,
  event: Pick<KeyboardEvent, 'code' | 'ctrlKey' | 'metaKey' | 'altKey' | 'shiftKey'>,
): boolean {
  return (
    event.code === def.code &&
    (event.ctrlKey || event.metaKey) === !!def.ctrl &&
    event.altKey === !!def.alt &&
    event.shiftKey === !!def.shift
  );
}

export function sameCombination(
  a: Pick<HotkeyDef, 'code' | 'ctrl' | 'alt' | 'shift'>,
  b: Pick<HotkeyDef, 'code' | 'ctrl' | 'alt' | 'shift'>,
): boolean {
  return (
    a.code === b.code && !!a.ctrl === !!b.ctrl && !!a.alt === !!b.alt && !!a.shift === !!b.shift
  );
}
