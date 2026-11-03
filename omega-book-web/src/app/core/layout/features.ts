import type { Permission } from '../api/model';

/** Nhóm menu, như Feature.Area của máy quầy. */
export type Area =
  'SALES' | 'CATALOG' | 'PURCHASING' | 'INVENTORY' | 'CASH' | 'REPORTS' | 'STAFF' | 'SYSTEM';

export interface AreaInfo {
  readonly key: Area;
  readonly title: string;
  readonly icon: string;
  /** Đường dẫn gốc của nhóm (thư mục features/<path>). */
  readonly path: string;
}

export const AREAS: readonly AreaInfo[] = [
  { key: 'SALES', title: 'Bán hàng', icon: 'pi-shopping-cart', path: 'sales' },
  { key: 'CATALOG', title: 'Hàng hoá', icon: 'pi-book', path: 'catalog' },
  { key: 'PURCHASING', title: 'Nhập hàng', icon: 'pi-truck', path: 'purchasing' },
  { key: 'INVENTORY', title: 'Kho', icon: 'pi-box', path: 'inventory' },
  { key: 'CASH', title: 'Quỹ tiền mặt', icon: 'pi-wallet', path: 'cash' },
  { key: 'REPORTS', title: 'Thống kê', icon: 'pi-chart-bar', path: 'reports' },
  { key: 'STAFF', title: 'Nhân sự', icon: 'pi-users', path: 'staff' },
  { key: 'SYSTEM', title: 'Quản trị hệ thống', icon: 'pi-cog', path: 'admin' },
];

/** Màn hình của nhóm Bán hàng nằm ở thư mục features/orders (Đơn bán, đổi trả, hoàn tiền). */
export const ORDER_FEATURES: readonly string[] = ['BILLS', 'RETURN_CREATE', 'RETURNS', 'REFUNDS'];

/** Màn hình của nhóm Hàng hoá nằm ở thư mục features/promotions (khuyến mãi, voucher). */
export const PROMOTION_FEATURES: readonly string[] = ['PROMOTIONS', 'VOUCHERS'];

export interface FeatureInfo {
  /** Tên trong enum Feature của máy quầy (DEVICES chỉ có ở web). */
  readonly key: string;
  readonly area: Area;
  readonly title: string;
  /** Đường dẫn trong nhóm. */
  readonly path: string;
  /** Có một trong các quyền này là vào được (rỗng: ai đăng nhập cũng được). */
  readonly anyOf: readonly Permission[];
  readonly icon: string;
}

/**
 * Các màn hình, theo đúng thứ tự thanh menu của máy quầy JavaFX (Feature.SIDEBAR_ORDER), cùng quyền
 * mở (Feature.anyOf). Thêm màn hình web thì sửa ở đây: menu, tìm nhanh (Ctrl+K), route, guard đều
 * đọc bảng này; trang của nó khai báo trong `features/<nhóm>/<nhóm>.routes.ts` (thiếu là lỗi).
 */
export const FEATURES: readonly FeatureInfo[] = [
  f('SALES', 'SALES', 'Bán hàng', 'pos', ['SALE_CREATE'], 'pi-shopping-cart'),
  f('BILLS', 'SALES', 'Quản lí đơn bán', 'bills', ['BILL_VIEW'], 'pi-receipt'),
  f('RETURN_CREATE', 'SALES', 'Tạo đơn đổi trả', 'returns/new', ['RETURN_CREATE'], 'pi-replay'),
  f('RETURNS', 'SALES', 'Quản lí đơn đổi trả', 'returns', ['RETURN_VIEW'], 'pi-history'),
  f('REFUNDS', 'SALES', 'Hoàn tiền', 'refunds', ['REFUND_PROCESS'], 'pi-money-bill'),
  f('CUSTOMERS', 'SALES', 'Khách hàng', 'customers', [], 'pi-id-card'),
  f('PRODUCTS', 'CATALOG', 'Sản phẩm', 'products', [], 'pi-book'),
  f('PROMOTIONS', 'CATALOG', 'Chương trình khuyến mãi', 'promotions', [], 'pi-percentage'),
  f(
    'VOUCHERS',
    'CATALOG',
    'Voucher',
    'vouchers',
    ['VOUCHER_MANAGE', 'VOUCHER_EXPORT'],
    'pi-ticket',
  ),
  f('SUPPLIERS', 'CATALOG', 'Nhà cung cấp', 'suppliers', [], 'pi-building'),
  f('BRANDS', 'CATALOG', 'Thương hiệu', 'brands', [], 'pi-tag'),
  f(
    'PURCHASE_ORDERS',
    'PURCHASING',
    'Đơn đặt hàng',
    'orders',
    ['PURCHASE_ORDER_VIEW'],
    'pi-file-edit',
  ),
  f(
    'GOODS_RECEIPTS',
    'PURCHASING',
    'Phiếu nhập kho',
    'receipts',
    ['GOODS_RECEIPT_VIEW'],
    'pi-download',
  ),
  f(
    'SUPPLIER_RETURNS',
    'PURCHASING',
    'Trả hàng nhà cung cấp',
    'supplier-returns',
    ['SUPPLIER_RETURN_VIEW'],
    'pi-upload',
  ),
  f(
    'PAYABLES',
    'PURCHASING',
    'Công nợ nhà cung cấp',
    'payables',
    ['PAYABLE_VIEW'],
    'pi-credit-card',
  ),
  f('STOCK_LEVELS', 'INVENTORY', 'Tồn kho', 'stock', ['STOCK_VIEW'], 'pi-box'),
  f('STOCK_CARD', 'INVENTORY', 'Thẻ kho', 'stock-card', ['STOCK_VIEW'], 'pi-list'),
  f(
    'TRANSFERS',
    'INVENTORY',
    'Chuyển kho',
    'transfers',
    ['TRANSFER_VIEW'],
    'pi-arrow-right-arrow-left',
  ),
  f('STOCKTAKES', 'INVENTORY', 'Kiểm kê', 'stocktakes', ['STOCKTAKE_VIEW'], 'pi-check-square'),
  f('WRITE_OFFS', 'INVENTORY', 'Xuất huỷ', 'write-offs', ['WRITE_OFF_VIEW'], 'pi-trash'),
  f('CASH_SESSIONS', 'CASH', 'Ca thu ngân', 'sessions', ['CASH_VIEW'], 'pi-wallet'),
  f('PETTY_CASH', 'CASH', 'Phiếu thu chi', 'petty-cash', ['PETTY_CASH_VIEW'], 'pi-money-bill'),
  f('DAY_CLOSE', 'CASH', 'Kết toán ngày', 'day-close', ['CASH_VIEW'], 'pi-calendar'),
  f('REGISTERS', 'CASH', 'Quầy thu ngân', 'registers', ['CASH_VIEW', 'CASH_MANAGE'], 'pi-desktop'),
  f(
    'PAYMENT_TRANSACTIONS',
    'CASH',
    'Đối soát thanh toán',
    'payments',
    ['PAYMENT_RECONCILE'],
    'pi-qrcode',
  ),
  f('LEGACY_CASH', 'CASH', 'Phiếu hệ thống cũ', 'legacy', ['CASH_VIEW'], 'pi-folder'),
  f('SALES_REPORT', 'REPORTS', 'Doanh thu', 'sales', ['REPORT_VIEW'], 'pi-chart-line'),
  f('PRODUCT_REPORT', 'REPORTS', 'Hàng hoá', 'products', ['REPORT_VIEW'], 'pi-chart-bar'),
  f('PROMOTION_REPORT', 'REPORTS', 'Khuyến mãi', 'promotions', ['REPORT_VIEW'], 'pi-chart-pie'),
  f('VOUCHER_REPORT', 'REPORTS', 'Voucher', 'vouchers', ['REPORT_VIEW'], 'pi-ticket'),
  f('CUSTOMER_REPORT', 'REPORTS', 'Khách hàng', 'customers', ['REPORT_VIEW'], 'pi-users'),
  f('EMPLOYEE_REPORT', 'REPORTS', 'Nhân viên', 'employees', ['REPORT_VIEW'], 'pi-user'),
  f(
    'EMPLOYEES',
    'STAFF',
    'Quản lí nhân viên',
    'employees',
    ['EMPLOYEE_VIEW', 'ACCESS_ASSIGN'],
    'pi-users',
  ),
  f('ROLES', 'STAFF', 'Vai trò và quyền', 'roles', ['ROLE_MANAGE', 'ACCESS_ASSIGN'], 'pi-shield'),
  f('LOGIN_SESSIONS', 'STAFF', 'Phiên đăng nhập', 'sessions', ['SHIFT_VIEW'], 'pi-sign-in'),
  f('STORES', 'SYSTEM', 'Cửa hàng', 'stores', ['STORE_MANAGE'], 'pi-shop'),
  f('DEVICES', 'SYSTEM', 'Máy quầy web', 'devices', ['DEVICE_MANAGE'], 'pi-desktop'),
  f(
    'SYSTEM_SETTINGS',
    'SYSTEM',
    'Cài đặt hệ thống',
    'settings',
    ['SYSTEM_SETTINGS'],
    'pi-sliders-h',
  ),
  f(
    'COMPANY_INFO',
    'SYSTEM',
    'Thông tin doanh nghiệp',
    'company',
    ['SYSTEM_SETTINGS'],
    'pi-briefcase',
  ),
  f(
    'CLIENT_RELEASES',
    'SYSTEM',
    'Phiên bản máy quầy',
    'releases',
    ['CLIENT_RELEASE_MANAGE'],
    'pi-cloud-download',
  ),
];

function f(
  key: string,
  area: Area,
  title: string,
  path: string,
  anyOf: readonly Permission[],
  icon: string,
): FeatureInfo {
  return { key, area, title, path, anyOf, icon };
}

export function areaOf(key: Area): AreaInfo {
  const area = AREAS.find((a) => a.key === key);
  if (!area) {
    throw new Error(`Không có nhóm ${key}`);
  }
  return area;
}

/** Đường dẫn đầy đủ của màn hình: /<nhóm>/<màn hình>. */
export function featureUrl(feature: FeatureInfo): string {
  return `/${areaOf(feature.area).path}/${feature.path}`;
}

/** Tiêu đề đầy đủ (Thống kê · Doanh thu), như Feature.fullTitle. */
export function fullTitle(feature: FeatureInfo): string {
  return feature.area === 'REPORTS' ? `Thống kê · ${feature.title}` : feature.title;
}

export function featureByKey(key: string): FeatureInfo {
  const feature = FEATURES.find((item) => item.key === key);
  if (!feature) {
    throw new Error(`Không có màn hình ${key}`);
  }
  return feature;
}

/**
 * Vị trí của một đường dẫn để hiện trên thanh trên: ["Kho", "Tồn kho"], ["Trang chủ"]. Màn hình con
 * (/sales/returns/new trong /sales/returns) lấy màn hình có đường dẫn dài nhất khớp.
 */
export function routeTrail(url: string): string[] {
  const path = url.split(/[?#]/)[0].replace(/\/+$/, '') || '/';
  if (path === '/') {
    return ['Trang chủ'];
  }
  if (path === '/appearance' || path.startsWith('/appearance/')) {
    return ['Cài đặt', 'Giao diện'];
  }
  let best: FeatureInfo | null = null;
  for (const feature of FEATURES) {
    const at = featureUrl(feature);
    if (
      (path === at || path.startsWith(at + '/')) &&
      (!best || at.length > featureUrl(best).length)
    ) {
      best = feature;
    }
  }
  return best ? [areaOf(best.area).title, best.title] : [];
}
