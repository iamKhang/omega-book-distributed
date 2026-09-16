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
  /** Giai đoạn có màn hình dùng phím (W2...), chưa có thì bảng phím tắt ghi chú. */
  readonly phase?: string;
  /** Không có dòng riêng trong bảng phím tắt (phím phụ của một dòng khác: Ctrl+Enter, Num+...). */
  readonly hidden?: boolean;
}

export const GROUP_GENERAL = 'Chung';
export const GROUP_ORDER = 'Đơn hàng';
export const GROUP_CUSTOMER = 'Khách hàng, giảm giá';
export const GROUP_CART = 'Sản phẩm, giỏ hàng';
export const GROUP_PAYMENT = 'Bảng thanh toán';
export const GROUP_LIST = 'Danh sách (sản phẩm, khách hàng...)';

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
    id: 'search',
    code: 'KeyF',
    ctrl: true,
    group: GROUP_GENERAL,
    label: 'Về ô tìm (Bán hàng: ô tìm/quét, Esc cũng về đây)',
    inInput: true,
  },

  {
    id: 'list.refresh',
    code: 'KeyR',
    alt: true,
    shift: true,
    group: GROUP_LIST,
    label: 'Tải lại danh sách',
    inInput: true,
    fx: 'F5',
  },

  {
    id: 'sales.checkout',
    code: 'F9',
    group: GROUP_ORDER,
    label: 'Thanh toán',
    inInput: true,
  },
  {
    id: 'sales.checkout.enter',
    code: 'Enter',
    ctrl: true,
    group: GROUP_ORDER,
    label: 'Thanh toán',
    inInput: true,
  },
  {
    id: 'sales.saveDraft',
    code: 'F2',
    group: GROUP_ORDER,
    label: 'Lưu tạm đơn',
    inInput: true,
  },
  {
    id: 'sales.drafts',
    code: 'F3',
    group: GROUP_ORDER,
    label: 'Danh sách đơn tạm',
    inInput: true,
  },
  {
    id: 'sales.cancel',
    code: 'F4',
    group: GROUP_ORDER,
    label: 'Huỷ đơn',
    inInput: true,
  },
  {
    id: 'sales.cash',
    code: 'KeyC',
    alt: true,
    group: GROUP_ORDER,
    label: 'Ca thu ngân: mở ca, nộp tiền, kết ca',
    inInput: true,
    fx: 'F10',
  },

  {
    id: 'sales.customerPhone',
    code: 'F8',
    group: GROUP_CUSTOMER,
    label: 'Nhập số điện thoại khách',
    inInput: true,
  },
  {
    id: 'sales.walkIn',
    code: 'KeyL',
    alt: true,
    group: GROUP_CUSTOMER,
    label: 'Khách lẻ (khách mặc định)',
    inInput: true,
    fx: 'F6',
  },
  {
    id: 'sales.orderPromotion',
    code: 'KeyK',
    alt: true,
    group: GROUP_CUSTOMER,
    label: 'Chọn khuyến mãi hoá đơn',
    inInput: true,
    fx: 'F5',
  },
  {
    id: 'sales.voucher',
    code: 'KeyV',
    alt: true,
    group: GROUP_CUSTOMER,
    label: 'Nhập mã voucher',
    inInput: true,
    fx: 'F7',
  },

  // Esc và Enter (bảng thanh toán) do màn hình tự nghe ở pha nổi bọt để không cướp phím của hộp
  // thoại, nút đang có con trỏ; hai dòng này chỉ để bảng phím tắt liệt kê.
  {
    id: 'sales.escape',
    code: 'Escape',
    group: GROUP_CART,
    label: 'Về ô tìm/quét',
    inInput: true,
    hidden: true,
  },
  {
    id: 'sales.cartUp',
    code: 'ArrowUp',
    ctrl: true,
    group: GROUP_CART,
    label: 'Chọn dòng giỏ hàng trên/dưới',
    inInput: true,
  },
  {
    id: 'sales.cartDown',
    code: 'ArrowDown',
    ctrl: true,
    group: GROUP_CART,
    label: 'Chọn dòng giỏ hàng dưới',
    inInput: true,
    hidden: true,
  },
  {
    id: 'sales.increase',
    code: 'Equal',
    shift: true,
    group: GROUP_CART,
    label: 'Tăng/giảm một số lượng của dòng chọn',
  },
  {
    id: 'sales.increase.numpad',
    code: 'NumpadAdd',
    group: GROUP_CART,
    label: 'Tăng số lượng dòng chọn',
    hidden: true,
  },
  {
    id: 'sales.decrease',
    code: 'Minus',
    group: GROUP_CART,
    label: 'Giảm số lượng dòng chọn',
    hidden: true,
  },
  {
    id: 'sales.decrease.numpad',
    code: 'NumpadSubtract',
    group: GROUP_CART,
    label: 'Giảm số lượng dòng chọn',
    hidden: true,
  },
  {
    id: 'sales.removeLine',
    code: 'Delete',
    group: GROUP_CART,
    label: 'Bỏ dòng chọn khỏi giỏ',
  },
  {
    id: 'sales.editQuantity',
    code: 'KeyQ',
    ctrl: true,
    group: GROUP_CART,
    label: 'Sửa số lượng dòng chọn',
    inInput: true,
  },

  ...NOTES.map<HotkeyDef>((note, index) => ({
    id: `payment.note.${index}`,
    code: `Digit${(index + 1) % 10}`,
    alt: true,
    group: GROUP_PAYMENT,
    label: `Thêm một tờ ${note}`,
    inInput: true,
  })),
  ...NOTES.map<HotkeyDef>((note, index) => ({
    id: `payment.removeNote.${index}`,
    code: `Digit${(index + 1) % 10}`,
    alt: true,
    shift: true,
    group: GROUP_PAYMENT,
    label: `Bớt một tờ ${note}`,
    inInput: true,
  })),
  {
    id: 'payment.clearNotes',
    code: 'Backspace',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Xoá hết số tờ',
    inInput: true,
  },
  {
    id: 'payment.cash',
    code: 'KeyT',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Tiền mặt',
    inInput: true,
  },
  {
    id: 'payment.atm',
    code: 'KeyA',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'ATM',
    inInput: true,
  },
  {
    id: 'payment.payos',
    code: 'KeyP',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Chuyển khoản QR (PayOS)',
    inInput: true,
  },
  {
    id: 'payment.momo',
    code: 'KeyM',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Ví MoMo',
    inInput: true,
  },
  {
    id: 'payment.regenerate',
    code: 'KeyR',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Tạo lại mã QR',
    inInput: true,
  },
  {
    id: 'payment.cancelQr',
    code: 'KeyX',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Huỷ mã QR',
    inInput: true,
  },
  {
    id: 'payment.manualConfirm',
    code: 'KeyN',
    alt: true,
    group: GROUP_PAYMENT,
    label: 'Xác nhận tay đã nhận tiền chuyển khoản',
    inInput: true,
  },
  {
    id: 'payment.confirm',
    code: 'Enter',
    group: GROUP_PAYMENT,
    label: 'Xác nhận thanh toán (PayOS, MoMo: tạo mã QR)',
    inInput: true,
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
  Delete: 'Delete',
  ArrowUp: '↑',
  ArrowDown: '↓',
  Equal: '+',
  Minus: '−',
  NumpadAdd: 'Num +',
  NumpadSubtract: 'Num −',
};

/** Tên phím để hiện: "Ctrl+K", "Alt+1", "F9". */
export function hotkeyLabel(def: Pick<HotkeyDef, 'code' | 'ctrl' | 'alt' | 'shift'>): string {
  const parts: string[] = [];
  if (def.ctrl) parts.push('Ctrl');
  if (def.alt) parts.push('Alt');
  if (def.shift && def.code !== 'Slash' && def.code !== 'Equal') parts.push('Shift');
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
