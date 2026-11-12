import { Access } from '../../../core/access/access';
import type { EmployeeAccessDto, RoleDto } from '../../../core/api/model';
import { accessOf } from '../../../core/testing';
import {
  AccessDraft,
  accessHint,
  computeAccess,
  effectiveCount,
  effectiveRows,
  holdsEverywhere,
} from './access-math';
import { PermissionMatrix, fold, matrixGroups } from './permission-matrix';
import {
  EMPTY_EMPLOYEE,
  clientText,
  employeeErrors,
  employeeRequest,
  formOf,
  initials,
  sessionStatus,
} from './staff-rules';

const STORES = [
  { storeId: 'ST001', name: 'OmegaBook Nguyễn Văn Bảo' },
  { storeId: 'ST002', name: 'OmegaBook Lê Đức Thọ' },
];
const IDS = ['ST001', 'ST002'];

const role = (roleId: string, permissions: RoleDto['permissions'], admin = false): RoleDto => ({
  roleId,
  name: roleId === 'ADMIN' ? 'Quản trị hệ thống' : `Vai trò ${roleId}`,
  admin,
  assignmentCount: 0,
  permissions,
});

describe('Phân quyền (AccessMath)', () => {
  it('trừ luôn thắng cộng; quyền toàn chuỗi chỉ ở cột toàn chuỗi', () => {
    const access = computeAccess(
      'ST001',
      IDS,
      [
        { permissions: ['SALE_CREATE', 'REPORT_VIEW'], storeId: 'ST001', admin: false },
        { permissions: ['CASH_VIEW'], storeId: null, admin: false },
      ],
      [
        { permission: 'CASH_VIEW', storeId: 'ST002', grant: false },
        { permission: 'SALE_CREATE', storeId: 'ST002', grant: true },
        { permission: 'SALE_CREATE', storeId: null, grant: false },
      ],
    );
    expect(access.admin).toBe(false);
    expect(access.stores?.['ST001']).toContain('CASH_VIEW');
    expect(access.stores?.['ST001']).not.toContain('SALE_CREATE');
    expect(access.stores?.['ST002']).toBeUndefined();
  });

  it('Quản trị toàn chuỗi có mọi quyền ở mọi cửa hàng', () => {
    const access = computeAccess(
      'ST001',
      IDS,
      [{ permissions: [], storeId: null, admin: true }],
      [],
    );
    expect(access.admin).toBe(true);
    expect(access.chain).toContain('ROLE_MANAGE');
    expect(access.stores?.['ST002']).toContain('PAYMENT_MANUAL_CONFIRM');
  });

  it('chỉ thêm vào vai trò quyền mình có ở mọi cửa hàng', () => {
    const me = new Access(accessOf({ ST001: ['CASH_VIEW', 'SALE_CREATE'], ST002: ['CASH_VIEW'] }));
    expect(holdsEverywhere(me, 'CASH_VIEW', IDS)).toBe(true);
    expect(holdsEverywhere(me, 'SALE_CREATE', IDS)).toBe(false);
    expect(holdsEverywhere(me, 'ROLE_MANAGE', IDS)).toBe(false);
    expect(holdsEverywhere(new Access(accessOf({}, [], 'ST001', true)), 'ROLE_MANAGE', IDS)).toBe(
      true,
    );
  });

  it('bảng quyền thực tế: chỉ hiện quyền đang có, đếm số quyền dùng được', () => {
    const access = accessOf({ ST002: ['CASH_VIEW'] }, ['ROLE_MANAGE']);
    const rows = effectiveRows(access, IDS, true);
    expect(rows.map((r) => r.permission)).toEqual(['CASH_VIEW', 'ROLE_MANAGE']);
    expect(rows[0].stores).toEqual([false, true]);
    expect(rows[1].chain).toBe(true);
    expect(effectiveCount(access, IDS)).toBe(2);
    expect(effectiveRows(access, IDS, false).length).toBeGreaterThan(2);
  });

  it('bản nháp phân quyền: kiểm trùng, Quản trị chỉ toàn chuỗi, quyền toàn chuỗi chỉ toàn chuỗi', () => {
    const roles = [role('SALES_STAFF', ['SALE_CREATE']), role('ADMIN', [], true)];
    const dto: EmployeeAccessDto = {
      employeeId: 'NV1',
      employeeName: 'A',
      homeStoreId: 'ST001',
      assignments: [{ roleId: 'SALES_STAFF', roleName: 'Bán hàng', storeId: 'ST001' }],
      overrides: [],
    } as EmployeeAccessDto;
    const draft = AccessDraft.of(dto, roles, STORES);
    expect(draft.dirty).toBe(false);
    expect(draft.addAssignment(null, null)).toBe('Vui lòng chọn vai trò');
    expect(draft.addAssignment(roles[1], 'ST001')).toBe(
      'Quản trị hệ thống chỉ phân công ở phạm vi toàn chuỗi',
    );
    expect(draft.addAssignment(roles[0], 'ST001')).toBe('Nhân viên đã có vai trò này ở phạm vi đó');
    expect(draft.addAdjustment('ROLE_MANAGE', 'ST001', true, (p) => p)).toBe(
      'Quyền "ROLE_MANAGE" là quyền toàn chuỗi, chỉ đặt ở phạm vi toàn chuỗi',
    );
    const next = draft.addAssignment(roles[0], 'ST002') as AccessDraft;
    const withMinus = next.addAdjustment('SALE_CREATE', 'ST001', false, (p) => p) as AccessDraft;
    expect(withMinus.dirty).toBe(true);
    expect(withMinus.addAdjustment('SALE_CREATE', 'ST001', true, (p) => p)).toBe(
      'Đã có quyền lẻ này ở phạm vi đó; gỡ trước khi thêm lại',
    );
    expect(withMinus.request()).toEqual({
      assignments: [
        { roleId: 'SALES_STAFF', storeId: 'ST001' },
        { roleId: 'SALES_STAFF', storeId: 'ST002' },
      ],
      overrides: [{ permission: 'SALE_CREATE', grant: false, storeId: 'ST001' }],
    });
    const preview = withMinus.preview()!;
    expect(preview.stores?.['ST001']).toBeUndefined();
    expect(preview.stores?.['ST002']).toEqual(['SALE_CREATE']);
    expect(withMinus.scope(null)).toBe('Toàn chuỗi');
    expect(withMinus.scope('ST002')).toBe('OmegaBook Lê Đức Thọ');
  });

  it('gợi ý cho lỗi chốt chặn', () => {
    expect(accessHint('SELF_ACCESS_CHANGE')).toContain('không tự đổi quyền');
    expect(accessHint('PERMISSION_NOT_HELD')).toContain('đang có ở đúng phạm vi');
    expect(accessHint('OTHER')).toBeNull();
  });
});

describe('Bảng quyền của vai trò (PermissionMatrix)', () => {
  const held = new Set(['CASH_VIEW', 'SALE_CREATE']);
  const matrix = () => {
    const m = new PermissionMatrix(
      () => true,
      (p) => held.has(p),
    );
    m.setRoles([role('ADMIN', [], true), role('R1', ['SALE_CREATE', 'ROLE_MANAGE'])]);
    return m;
  };

  it('khoá: Quản trị, chỉ xem, quyền chưa có ở mọi cửa hàng (bỏ được quyền đang có)', () => {
    const m = matrix();
    expect(m.lock('ADMIN', 'CASH_VIEW')).toBe('ADMIN');
    expect(m.lock('R1', 'CUSTOMER_EDIT')).toBe('NOT_HELD');
    expect(m.lock('R1', 'ROLE_MANAGE')).toBe('NONE');
    expect(m.set('R1', 'CUSTOMER_EDIT', true)).toBe(false);
    expect(
      new PermissionMatrix(
        () => false,
        () => true,
      ).lock('R1', 'CASH_VIEW'),
    ).toBe('READ_ONLY');
  });

  it('sửa, đánh dấu thay đổi, bỏ thay đổi, lưu', () => {
    const m = matrix();
    expect(m.set('R1', 'CASH_VIEW', true)).toBe(true);
    expect(m.set('R1', 'ROLE_MANAGE', false)).toBe(true);
    expect(m.changed('R1', 'CASH_VIEW')).toBe(true);
    expect(m.isDirty()).toBe(true);
    expect(m.dirtyRoles().map((r) => r.roleId)).toEqual(['R1']);
    expect([...m.permissionsOf('R1')].sort()).toEqual(['CASH_VIEW', 'SALE_CREATE']);
    m.discard();
    expect(m.isDirty()).toBe(false);
    m.set('R1', 'CASH_VIEW', true);
    m.saved(role('R1', ['SALE_CREATE', 'ROLE_MANAGE', 'CASH_VIEW']));
    expect(m.isDirty('R1')).toBe(false);
  });

  it('đổi tên giữ các quyền đang sửa', () => {
    const m = matrix();
    m.set('R1', 'CASH_VIEW', true);
    m.saved({ ...role('R1', ['SALE_CREATE', 'ROLE_MANAGE']), name: 'Tên mới' }, true);
    expect(m.role('R1')?.name).toBe('Tên mới');
    expect(m.isDirty('R1')).toBe(true);
  });

  it('chọn cả nhóm: bỏ qua quyền chưa có ở mọi cửa hàng, báo số bỏ qua', () => {
    const m = matrix();
    const skipped = m.toggleGroup('R1', ['CASH_VIEW', 'CASH_MANAGE']);
    expect(skipped).toBe(1);
    expect(m.has('R1', 'CASH_VIEW')).toBe(true);
    expect(m.state('R1', ['CASH_VIEW', 'CASH_MANAGE'])).toBe('SOME');
    expect(m.countOn('R1', ['CASH_VIEW', 'CASH_MANAGE'])).toBe(1);
    expect(m.state('ADMIN', ['CASH_MANAGE'])).toBe('ALL');
  });

  it('lọc quyền không dấu theo tên, nhóm hoặc mã', () => {
    expect(fold('Quỹ Tiền Mặt')).toBe('quy tien mat');
    const groups = matrixGroups('doi soat');
    expect(groups.flatMap((g) => g.permissions)).toContain('PAYMENT_RECONCILE');
    expect(matrixGroups('PAYMENT_MANUAL').flatMap((g) => g.permissions)).toEqual([
      'PAYMENT_MANUAL_CONFIRM',
    ]);
  });
});

describe('Hồ sơ nhân viên, phiên đăng nhập', () => {
  const today = new Date(2026, 11, 22);

  it('kiểm từng ô như máy quầy', () => {
    expect(employeeErrors(EMPTY_EMPLOYEE, today)).toEqual({
      name: 'Họ tên không được để trống',
      male: 'Vui lòng chọn giới tính',
      dateOfBirth: 'Vui lòng chọn ngày sinh',
      phoneNumber: 'Số điện thoại gồm 10 chữ số, bắt đầu bằng 0',
      citizenId: 'Số CCCD gồm 12 chữ số',
      storeId: 'Vui lòng chọn cửa hàng gốc',
    });
    const value = {
      ...EMPTY_EMPLOYEE,
      name: ' Trần Văn A ',
      male: false,
      dateOfBirth: '23/12/2011',
      phoneNumber: '0901 234 567',
      citizenId: '079123456789',
      storeId: 'ST001',
    };
    expect(employeeErrors(value, today)).toEqual({ dateOfBirth: 'Nhân viên phải đủ 15 tuổi' });
    expect(employeeErrors({ ...value, dateOfBirth: '31/02/2000' }, today).dateOfBirth).toBe(
      'Ngày sinh không hợp lệ (ngày/tháng/năm)',
    );
    const ok = { ...value, dateOfBirth: '22/12/2011' };
    expect(employeeErrors(ok, today)).toEqual({});
    expect(employeeRequest(ok)).toEqual({
      name: 'Trần Văn A',
      male: false,
      dateOfBirth: '2011-12-22',
      phoneNumber: '0901234567',
      citizenId: '079123456789',
      storeId: 'ST001',
      title: undefined,
      address: undefined,
    });
    expect(
      formOf({ dateOfBirth: '2000-01-05', name: 'B', active: true, male: true }).dateOfBirth,
    ).toBe('05/01/2000');
  });

  it('chữ viết tắt, máy, trạng thái phiên', () => {
    expect(initials('Lê Hoàng Khang')).toBe('LK');
    expect(initials('')).toBe('?');
    expect(
      clientText({ current: false, clientApp: 'fx', clientVersion: '1.2', clientPlatform: 'win' }),
    ).toBe('Máy quầy · Windows');
    expect(clientText({ current: false, clientApp: 'web' })).toBe('Trình duyệt');
    expect(sessionStatus({ current: true })).toEqual({
      label: 'Đang đăng nhập (phiên của bạn)',
      tone: undefined,
    });
    expect(sessionStatus({ current: false, endedAt: 'x', endReason: 'ENDED_BY_MANAGER' })).toEqual({
      label: 'Quản lý đăng xuất từ xa',
      tone: 'warn',
    });
  });
});
