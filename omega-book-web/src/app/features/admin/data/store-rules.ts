import type {
  StoreAdminDto,
  StoreAuditAction,
  StoreBlocker,
  StoreDeactivationDto,
  StoreRequest,
} from '../../../core/api/model';
import { phone, text, textOrNull } from '../../../shared/utils/inputs';
import { fold } from '../../../shared/utils/text';
import type { Tone } from '../../../shared/utils/tone';

/** Lỗi theo khoá trường của máy chủ (`storeId`, `name`, `address`, `phoneNumber`). */
export type FieldErrors = Partial<Record<string, string>>;

/** Mã cửa hàng khi thêm (StoreForm.ID_PATTERN): để trống thì máy chủ cấp mã STxxx kế tiếp. */
export const STORE_ID = /^[A-Za-z0-9]{2,20}$/;
/** Số điện thoại cửa hàng (StoreForm.PHONE_PATTERN). */
export const STORE_PHONE = /^0\d{9,10}$/;

export const STORE_FIELDS = ['storeId', 'name', 'address', 'phoneNumber'] as const;

export function storeStatusText(active: boolean): string {
  return active ? 'Đang hoạt động' : 'Ngừng hoạt động';
}

export function storeStatusTone(active: boolean): Tone {
  return active ? 'success' : 'secondary';
}

/** "2/3": quầy đang dùng / tổng số quầy. */
export function registersText(store: Pick<StoreAdminDto, 'activeRegisters' | 'registers'>): string {
  return `${store.activeRegisters}/${store.registers}`;
}

/**
 * Lọc danh sách cửa hàng trên máy như StoresView.search: trạng thái, mã / tên / địa chỉ (bản web
 * không phân biệt dấu, như các ô tìm khác của web).
 */
export function filterStores(
  stores: readonly StoreAdminDto[],
  query: string | null,
  active: boolean | null,
): StoreAdminDto[] {
  const q = fold((query ?? '').trim());
  const has = (value: string | undefined) => !!value && fold(value).includes(q);
  return stores.filter(
    (s) =>
      (active === null || s.active === active) &&
      (q === '' || has(s.storeId) || has(s.name) || has(s.address)),
  );
}

// ---------------------------------------------------------------- biểu mẫu (StoreForm)

export interface StoreFormValue {
  storeId: string;
  name: string;
  address: string;
  phone: string;
}

export function storeFormOf(store: StoreAdminDto | null): StoreFormValue {
  return {
    storeId: '',
    name: store?.name ?? '',
    address: store?.address ?? '',
    phone: store?.phoneNumber ?? '',
  };
}

/** Kiểm như StoreForm (mã chỉ khi thêm); rỗng là hợp lệ. */
export function validateStore(value: StoreFormValue, creating: boolean): FieldErrors {
  const errors: FieldErrors = {};
  const id = text(value.storeId);
  if (creating && id !== '' && !STORE_ID.test(id)) {
    errors['storeId'] = 'Mã gồm 2 đến 20 chữ cái, chữ số, không dấu, không khoảng trắng';
  }
  const name = text(value.name);
  if (name === '') {
    errors['name'] = 'Tên cửa hàng không được để trống';
  } else if (name.length > 100) {
    errors['name'] = 'Tên tối đa 100 kí tự';
  }
  const address = text(value.address);
  if (address === '') {
    errors['address'] = 'Địa chỉ không được để trống';
  } else if (address.length > 255) {
    errors['address'] = 'Địa chỉ tối đa 255 kí tự';
  }
  const tel = phone(value.phone);
  if (tel !== '' && !STORE_PHONE.test(tel)) {
    errors['phoneNumber'] = 'Số điện thoại gồm 10 hoặc 11 chữ số, bắt đầu bằng 0';
  }
  return errors;
}

/** Yêu cầu gửi máy chủ (StoreForm.request): mã trống là `null`, số điện thoại bỏ khoảng trắng. */
export function storeRequest(value: StoreFormValue, creating: boolean): StoreRequest {
  const request: StoreRequest = { name: text(value.name), address: text(value.address) };
  const id = creating ? textOrNull(value.storeId) : null;
  const tel = textOrNull(phone(value.phone));
  return {
    ...request,
    storeId: id ?? undefined,
    phoneNumber: tel ?? undefined,
  };
}

// ---------------------------------------------------------------- ngừng hoạt động

/** Tên và cách xử lí từng loại việc còn dở (StoreBlocker của máy chủ). */
export const BLOCKERS: Record<StoreBlocker, { readonly name: string; readonly howTo: string }> = {
  OPEN_CASH_SESSION: {
    name: 'Ca thu ngân chưa kết',
    howTo: 'Kết ca (hoặc quản lý kết ca hộ) ở Quỹ tiền mặt › Ca thu ngân.',
  },
  UNCLOSED_DAY: {
    name: 'Ngày chưa kết toán',
    howTo: 'Kết toán các ngày này ở Quỹ tiền mặt › Kết toán ngày.',
  },
  TRANSFER_IN_TRANSIT: {
    name: 'Phiếu chuyển kho đang đi đường',
    howTo: 'Cửa hàng nhận xác nhận nhận hàng, hoặc cửa hàng gửi huỷ phiếu, ở Kho › Chuyển kho.',
  },
  PURCHASE_ORDER_OPEN: {
    name: 'Đơn đặt hàng chưa xong',
    howTo: 'Nhận nốt hàng, đóng hoặc huỷ đơn ở Nhập hàng › Đơn đặt hàng.',
  },
  STOCKTAKE_OPEN: {
    name: 'Phiếu kiểm kê đang mở',
    howTo: 'Cân bằng hoặc huỷ phiếu ở Kho › Kiểm kê.',
  },
  RETURN_PENDING: {
    name: 'Đơn đổi trả chờ xác nhận',
    howTo: 'Xác nhận hoặc từ chối đơn ở Đổi trả › Quản lí đơn đổi trả.',
  },
};

/** Danh sách việc còn dở và cách xử lí (StoresView.blockersText). */
export function blockersText(preview: StoreDeactivationDto): string {
  let text = 'Hãy xử lí xong các việc sau rồi thử lại:';
  for (const blocker of preview.blockers ?? []) {
    const info = blocker.kind ? BLOCKERS[blocker.kind] : null;
    const refs = blocker.references ?? [];
    text += `\n\n• ${info?.name ?? blocker.kind ?? ''} (${blocker.count})`;
    if (refs.length > 0) {
      text += `: ${refs.join(', ')}`;
      if (blocker.count > refs.length) {
        text += ', …';
      }
    }
    if (info) {
      text += `\n  ${info.howTo}`;
    }
  }
  return text;
}

/** Ảnh hưởng khi ngừng hoạt động (StoresView.effectsText). */
export function effectsText(preview: StoreDeactivationDto): string {
  let text =
    'Cửa hàng sẽ không mở ca, không bán hàng, không nhận hàng chuyển tới và không chọn được cho ' +
    'chứng từ, khuyến mãi, voucher mới. Hoá đơn, chứng từ cũ và thống kê vẫn giữ.';
  if (preview.activeRegisters > 0) {
    text += `\n\n${preview.activeRegisters} quầy thu ngân không mở ca được nữa.`;
  }
  if (preview.activeEmployees > 0) {
    text += `\n\n${preview.activeEmployees} nhân viên có cửa hàng gốc ở đây`;
    if (preview.employeesLosingLogin > 0) {
      text +=
        `, trong đó ${preview.employeesLosingLogin} người không có phân công ở nơi khác sẽ không ` +
        'đăng nhập được: hãy chuyển họ sang cửa hàng khác ở Nhân sự › Quản lí nhân viên';
    }
    text += '.';
  }
  return text;
}

export const DEACTIVATE_NOTE = 'Cho hoạt động lại được bất cứ lúc nào; dữ liệu cũ không mất.';

export const REACTIVATE_TEXT =
  'Cửa hàng lại mở ca, bán hàng, nhận hàng chuyển tới và chọn được cho chứng từ mới. Nhân viên ' +
  'có cửa hàng gốc ở đây đăng nhập lại được.';

/** Lời nhắc trên chi tiết cửa hàng đã ngừng (`lúc` đã định dạng). */
export function inactiveText(at: string): string {
  return (
    `Ngừng hoạt động từ ${at}: không mở ca, không bán, không nhận hàng chuyển tới, không chọn ` +
    'được cho chứng từ, khuyến mãi, voucher mới. Hoá đơn, chứng từ cũ và thống kê vẫn xem được.'
  );
}

export const AUDIT_ACTIONS: Record<
  StoreAuditAction,
  { readonly label: string; readonly tone: Tone }
> = {
  CREATED: { label: 'Thêm cửa hàng', tone: 'info' },
  UPDATED: { label: 'Sửa thông tin', tone: 'secondary' },
  DEACTIVATED: { label: 'Ngừng hoạt động', tone: 'warn' },
  REACTIVATED: { label: 'Hoạt động lại', tone: 'success' },
};
