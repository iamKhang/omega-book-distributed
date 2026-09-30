import spec from '../../../../openapi/openapi.json';
import { Access } from './access';
import { PERMISSION_SCOPES } from './permission-scopes';
import { ALL_PERMISSIONS, PERMISSION_INFO, permissionLabel } from './permission-catalog';
import { accessOf } from '../testing';

describe('Access (cùng cách hiểu với AccessDto của Java)', () => {
  const access = new Access(
    accessOf(
      {
        ST001: ['SALE_CREATE', 'RETURN_VIEW', 'DEVICE_MANAGE'],
        ST002: ['SALE_CREATE', 'DEVICE_MANAGE'],
      },
      ['BILL_VIEW'],
    ),
  );

  it('quyền "tại cửa hàng gốc" chỉ đúng ở cửa hàng gốc', () => {
    expect(PERMISSION_SCOPES.SALE_CREATE).toBe('HOME');
    expect(access.can('SALE_CREATE')).toBe(true);
    expect(access.canAt('SALE_CREATE', 'ST001')).toBe(true);
    expect(access.canAt('SALE_CREATE', 'ST002')).toBe(false);
  });

  it('quyền toàn chuỗi chỉ xem danh sách chuỗi', () => {
    expect(PERMISSION_SCOPES.BILL_VIEW).toBe('CHAIN');
    expect(access.can('BILL_VIEW')).toBe(true);
    expect(access.canAt('BILL_VIEW', 'ST009')).toBe(true);
    // RETURN_VIEW là quyền toàn chuỗi: nằm trong stores không tính
    expect(access.can('RETURN_VIEW')).toBe(false);
  });

  it('quyền theo cửa hàng: canAnywhere, storesWith', () => {
    expect(access.canAnywhere('DEVICE_MANAGE')).toBe(true);
    expect(access.storesWith('DEVICE_MANAGE')).toEqual(['ST001', 'ST002']);
    expect(access.canAnywhere('STORE_MANAGE')).toBe(false);
    expect(access.canAny([])).toBe(true);
    expect(access.canAny(['STORE_MANAGE', 'DEVICE_MANAGE'])).toBe(true);
    expect(Access.NONE.canAny(['SALE_CREATE'])).toBe(false);
  });

  it('bảng phạm vi khớp máy chủ (x-omega-permissions trong openapi.json)', () => {
    const permission = (
      spec as { components: { schemas: Record<string, Record<string, unknown>> } }
    ).components.schemas['Permission'];
    const server = permission['x-omega-permissions'] as Record<string, { scope: string }>;
    const fromServer = Object.fromEntries(
      Object.entries(server).map(([name, info]) => [name, info.scope]),
    );
    expect(PERMISSION_SCOPES).toEqual(fromServer);
    expect(Object.keys(PERMISSION_SCOPES).sort()).toEqual(
      [...(permission['enum'] as string[])].sort(),
    );
  });

  it('tên, nhóm quyền khớp máy chủ, cùng thứ tự enum', () => {
    const permission = (
      spec as { components: { schemas: Record<string, Record<string, unknown>> } }
    ).components.schemas['Permission'];
    const server = permission['x-omega-permissions'] as Record<
      string,
      { displayName: string; group: string }
    >;
    expect(ALL_PERMISSIONS).toEqual(permission['enum']);
    for (const p of ALL_PERMISSIONS) {
      expect(PERMISSION_INFO[p]).toEqual({ group: server[p].group, name: server[p].displayName });
    }
    expect(permissionLabel('CASH_VIEW')).toBe('Quỹ tiền mặt › Xem ca thu ngân, kết toán ngày');
  });
});
