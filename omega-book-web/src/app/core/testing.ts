import type { AccessDto, LoginResponse, Permission } from './api/model';

/** Dữ liệu mẫu cho test (giống test-data.sql của máy chủ). */
export function accessOf(
  stores: Record<string, Permission[]>,
  chain: Permission[] = [],
  homeStoreId = 'ST001',
  admin = false,
): AccessDto {
  return { admin, homeStoreId, chain, stores };
}

/** Đăng nhập bản web: máy chủ không trả token (token chỉ nằm trong cookie HttpOnly). */
export function loginResponse(access: AccessDto): LoginResponse {
  return {
    expiresAt: '2999-01-01T00:00:00',
    shiftId: 'CA001',
    employee: {
      employeeId: 'NV120032023002',
      name: 'Lê Hoàng Khang',
      storeId: 'ST001',
      storeName: 'OmegaBook Nguyễn Văn Bảo',
    },
    access,
  };
}
