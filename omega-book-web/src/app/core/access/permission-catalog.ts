import type { Permission } from '../api/model';
import { PERMISSION_SCOPES, type PermissionScope } from './permission-scopes';

/**
 * Tên, nhóm của từng quyền như enum Permission của Java (displayName, group): màn hình Vai trò và
 * quyền, Phân quyền nhân viên hiện theo đây. Test so với `x-omega-permissions` của openapi.json.
 */
export type PermissionGroup =
  | 'SALES'
  | 'ORDERS'
  | 'CATALOG'
  | 'PROMOTION'
  | 'PURCHASING'
  | 'INVENTORY'
  | 'CASH'
  | 'REPORTS'
  | 'STAFF'
  | 'SYSTEM';

export const PERMISSION_GROUPS: readonly {
  readonly group: PermissionGroup;
  readonly label: string;
}[] = [
  { group: 'SALES', label: 'Bán hàng' },
  { group: 'ORDERS', label: 'Hoá đơn, đổi trả' },
  { group: 'CATALOG', label: 'Danh mục' },
  { group: 'PROMOTION', label: 'Khuyến mãi' },
  { group: 'PURCHASING', label: 'Nhập hàng' },
  { group: 'INVENTORY', label: 'Kho' },
  { group: 'CASH', label: 'Quỹ tiền mặt' },
  { group: 'REPORTS', label: 'Thống kê' },
  { group: 'STAFF', label: 'Nhân sự, phân quyền' },
  { group: 'SYSTEM', label: 'Quản trị hệ thống' },
];

export const PERMISSION_INFO: Readonly<
  Record<Permission, { readonly group: PermissionGroup; readonly name: string }>
> = {
  SALE_CREATE: { group: 'SALES', name: 'Bán hàng, mở và kết ca thu ngân' },
  PAYMENT_MANUAL_CONFIRM: {
    group: 'SALES',
    name: 'Xác nhận tay đã nhận tiền chuyển khoản, ví điện tử',
  },
  BILL_VIEW: { group: 'ORDERS', name: 'Tra cứu hoá đơn' },
  RETURN_VIEW: { group: 'ORDERS', name: 'Xem đơn đổi trả' },
  RETURN_CREATE: { group: 'ORDERS', name: 'Lập đơn đổi trả' },
  RETURN_APPROVE: { group: 'ORDERS', name: 'Xác nhận, từ chối đơn đổi trả' },
  REFUND_PROCESS: { group: 'ORDERS', name: 'Hoàn tiền chuyển khoản cho khách' },
  PRODUCT_EDIT: { group: 'CATALOG', name: 'Thêm, sửa sản phẩm' },
  PRODUCT_IMPORT: { group: 'CATALOG', name: 'Nhập sản phẩm từ Excel' },
  CUSTOMER_EDIT: { group: 'CATALOG', name: 'Thêm, sửa khách hàng' },
  SUPPLIER_EDIT: { group: 'CATALOG', name: 'Thêm, sửa nhà cung cấp' },
  BRAND_EDIT: { group: 'CATALOG', name: 'Thêm, sửa thương hiệu' },
  PROMOTION_MANAGE: { group: 'PROMOTION', name: 'Tạo, sửa, dừng chương trình khuyến mãi' },
  VOUCHER_MANAGE: {
    group: 'PROMOTION',
    name: 'Tạo đợt voucher, sinh, nhập, phát hành, huỷ mã, dừng đợt, mở khoá nhập voucher',
  },
  VOUCHER_EXPORT: { group: 'PROMOTION', name: 'Xem toàn bộ mã voucher, xuất file, in phiếu' },
  PURCHASE_ORDER_VIEW: { group: 'PURCHASING', name: 'Xem đơn đặt hàng' },
  PURCHASE_ORDER_MANAGE: { group: 'PURCHASING', name: 'Lập, sửa, đặt, đóng, huỷ đơn đặt hàng' },
  GOODS_RECEIPT_VIEW: { group: 'PURCHASING', name: 'Xem phiếu nhập kho' },
  GOODS_RECEIPT_CREATE: { group: 'PURCHASING', name: 'Nhận hàng (lập phiếu nhập kho)' },
  SUPPLIER_RETURN_VIEW: { group: 'PURCHASING', name: 'Xem phiếu trả hàng nhà cung cấp' },
  SUPPLIER_RETURN_CREATE: { group: 'PURCHASING', name: 'Trả hàng nhà cung cấp' },
  PAYABLE_VIEW: { group: 'PURCHASING', name: 'Xem công nợ nhà cung cấp' },
  PAYABLE_PAY: { group: 'PURCHASING', name: 'Ghi nhận trả nợ nhà cung cấp' },
  STOCK_VIEW: { group: 'INVENTORY', name: 'Xem tồn kho, thẻ kho, báo cáo nhập - xuất - tồn' },
  STOCK_LEVEL_EDIT: { group: 'INVENTORY', name: 'Đặt tồn tối thiểu' },
  TRANSFER_VIEW: { group: 'INVENTORY', name: 'Xem phiếu chuyển kho' },
  TRANSFER_CREATE: { group: 'INVENTORY', name: 'Chuyển hàng đi' },
  TRANSFER_RECEIVE: { group: 'INVENTORY', name: 'Nhận hàng chuyển đến' },
  TRANSFER_CANCEL: { group: 'INVENTORY', name: 'Huỷ phiếu chuyển đang đi đường' },
  STOCKTAKE_VIEW: { group: 'INVENTORY', name: 'Xem phiếu kiểm kê' },
  STOCKTAKE_OPEN: { group: 'INVENTORY', name: 'Mở phiếu kiểm kê' },
  STOCKTAKE_COUNT: { group: 'INVENTORY', name: 'Nhập số đếm kiểm kê' },
  STOCKTAKE_BALANCE: { group: 'INVENTORY', name: 'Cân bằng kho, huỷ phiếu kiểm kê' },
  WRITE_OFF_VIEW: { group: 'INVENTORY', name: 'Xem phiếu xuất huỷ' },
  WRITE_OFF_CREATE: { group: 'INVENTORY', name: 'Xuất huỷ hàng' },
  CASH_VIEW: { group: 'CASH', name: 'Xem ca thu ngân, kết toán ngày' },
  CASH_MANAGE: {
    group: 'CASH',
    name: 'Duyệt nộp tiền và chênh lệch quỹ, kết ca hộ, kết toán ngày, cấu hình quầy',
  },
  PAYMENT_RECONCILE: { group: 'CASH', name: 'Đối soát thanh toán chuyển khoản, ví điện tử' },
  PETTY_CASH_VIEW: { group: 'CASH', name: 'Xem phiếu thu, phiếu chi quỹ tiền mặt' },
  PETTY_CASH_CREATE: { group: 'CASH', name: 'Lập phiếu thu, phiếu chi tại quầy' },
  PETTY_CASH_APPROVE: { group: 'CASH', name: 'Duyệt phiếu chi vượt hạn mức, huỷ phiếu thu chi' },
  REPORT_VIEW: { group: 'REPORTS', name: 'Xem thống kê' },
  REPORT_PROFIT_VIEW: { group: 'REPORTS', name: 'Xem giá vốn, lợi nhuận trong thống kê' },
  EMPLOYEE_VIEW: { group: 'STAFF', name: 'Xem nhân viên' },
  EMPLOYEE_MANAGE: { group: 'STAFF', name: 'Thêm, sửa, cho thôi việc, đặt lại mật khẩu nhân viên' },
  ACCESS_ASSIGN: { group: 'STAFF', name: 'Phân công vai trò, quyền lẻ' },
  ROLE_MANAGE: { group: 'STAFF', name: 'Tạo, sửa, xoá vai trò; xem nhật ký phân quyền' },
  SHIFT_VIEW: { group: 'STAFF', name: 'Xem phiên đăng nhập' },
  STORE_MANAGE: { group: 'SYSTEM', name: 'Thêm, sửa, ngừng hoạt động cửa hàng' },
  SYSTEM_SETTINGS: { group: 'SYSTEM', name: 'Cài đặt hệ thống, thông tin doanh nghiệp' },
  CLIENT_RELEASE_MANAGE: { group: 'SYSTEM', name: 'Phát hành phiên bản máy quầy' },
  DEVICE_MANAGE: { group: 'SYSTEM', name: 'Đăng kí, thu hồi máy quầy web' },
};

/** Mọi quyền theo thứ tự của enum Java (nhóm, rồi thứ tự khai báo). */
export const ALL_PERMISSIONS = Object.keys(PERMISSION_INFO) as Permission[];

export function permissionName(permission: Permission | null | undefined): string {
  return permission ? (PERMISSION_INFO[permission]?.name ?? permission) : '';
}

export function groupLabel(group: PermissionGroup): string {
  return PERMISSION_GROUPS.find((g) => g.group === group)?.label ?? group;
}

/** "Nhóm › Tên quyền" (ô chọn quyền lẻ). */
export function permissionLabel(permission: Permission): string {
  return `${groupLabel(PERMISSION_INFO[permission].group)} › ${permissionName(permission)}`;
}

export const SCOPE_LABELS: Readonly<Record<PermissionScope, string>> = {
  CHAIN: 'Toàn chuỗi',
  STORE: 'Theo cửa hàng',
  HOME: 'Tại cửa hàng gốc',
};

/** Giải thích phạm vi của một quyền (StaffParts.scopeHint). */
export function scopeHint(permission: Permission): string {
  switch (PERMISSION_SCOPES[permission]) {
    case 'CHAIN':
      return 'Toàn chuỗi: có ở một phân công bất kỳ là có';
    case 'STORE':
      return 'Theo cửa hàng: chỉ có hiệu lực tại cửa hàng được phân công (phân công toàn chuỗi: mọi cửa hàng)';
    case 'HOME':
      return 'Tại cửa hàng gốc: chỉ làm ở cửa hàng gốc của nhân viên, và phải được phân công tại đó';
  }
}

/** Quyền gắn cửa hàng (STORE, HOME), khác quyền toàn chuỗi. */
export function storeScoped(permission: Permission): boolean {
  return PERMISSION_SCOPES[permission] !== 'CHAIN';
}
