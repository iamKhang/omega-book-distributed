import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import type { Permission, RoleDto } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { accessOf, loginResponse } from '../../../core/testing';
import { EmployeesStore } from './employees.store';
import { LoginSessionsStore } from './login-sessions.store';
import { RolesStore } from './roles.store';

const flush = async () => {
  for (let i = 0; i < 5; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};
const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length > 0 ? 1 : 0,
});
const STORES = [
  { storeId: 'ST001', name: 'OmegaBook Nguyễn Văn Bảo', active: true },
  { storeId: 'ST002', name: 'OmegaBook Lê Đức Thọ', active: true },
];
const role = (roleId: string, permissions: Permission[], assignmentCount = 0): RoleDto => ({
  roleId,
  name: `Vai trò ${roleId}`,
  admin: false,
  assignmentCount,
  permissions,
});

describe('Nhân viên, vai trò, phiên đăng nhập (stores)', () => {
  let http: HttpTestingController;
  let messages: MessageService;
  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary}${m.detail ? ' | ' + m.detail : ''}`);

  function setup(stores: Record<string, Permission[]>, chain: Permission[] = []) {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        EmployeesStore,
        RolesStore,
        LoginSessionsStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV120032023002', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores, chain)));
  }

  afterEach(() => http.verify());

  it('thêm nhân viên: trả mật khẩu tạm cho trang, không giữ trong store', async () => {
    setup({ ST001: ['EMPLOYEE_VIEW', 'EMPLOYEE_MANAGE'] });
    const store = TestBed.inject(EmployeesStore);
    const done = store.create({
      name: 'Trần Văn A',
      male: true,
      dateOfBirth: '2000-01-01',
      phoneNumber: '0901234567',
      citizenId: '079123456789',
      storeId: 'ST001',
    });
    http.expectOne({ method: 'POST', url: '/api/employees' }).flush({
      employee: { employeeId: 'NV1', name: 'Trần Văn A', active: true, male: true },
      temporaryPassword: 'Tam-123456',
    });
    await flush();
    http.expectOne((r) => r.url === '/api/employees' && r.method === 'GET').flush(page([]));
    const result = await done;
    expect(result.password).toBe('Tam-123456');
    const state = {
      editing: store.editing(),
      access: store.access(),
      editor: store.editor(),
      selected: store.detail.selected(),
    };
    expect(JSON.stringify(state)).not.toContain('Tam-123456');
    expect(added()).toContain('success: Đã thêm nhân viên Trần Văn A (NV1)');
  });

  it('đặt lại mật khẩu: lỗi chốt chặn kèm gợi ý', async () => {
    setup({ ST001: ['EMPLOYEE_VIEW', 'EMPLOYEE_MANAGE'] });
    const store = TestBed.inject(EmployeesStore);
    const done = store.resetPassword({
      employeeId: 'NV9',
      name: 'B',
      storeId: 'ST001',
      active: true,
      male: true,
    });
    http.expectOne({ method: 'POST', url: '/api/employees/NV9/reset-password' }).flush(
      {
        status: 403,
        title: 'Forbidden',
        code: 'EMPLOYEE_OUTRANKS',
        detail: 'Nhân viên có quyền bạn không có',
      },
      { status: 403, statusText: 'Forbidden' },
    );
    expect(await done).toBeNull();
    expect(added().join()).toContain('nhờ người có đủ quyền thực hiện');
  });

  it('lưu quyền các vai trò lần lượt, dừng ở vai trò bị từ chối, rồi đọc lại quyền của mình', async () => {
    setup({ ST001: ['CASH_VIEW'], ST002: ['CASH_VIEW'] }, ['ROLE_MANAGE']);
    const store = TestBed.inject(RolesStore);
    const loading = store.load();
    http.expectOne('/api/roles').flush([role('R1', []), role('R2', [])]);
    http.expectOne('/api/stores').flush(STORES);
    await loading;
    expect(store.canManage()).toBe(true);
    store.toggle('R1', 'CASH_VIEW', true);
    store.toggle('R2', 'CASH_VIEW', true);
    store.toggle('R2', 'SALE_CREATE', true);
    expect(store.dirtyCount()).toBe(2);
    const saving = store.saveAll();
    const first = http.expectOne({ method: 'PUT', url: '/api/roles/R1' });
    expect(first.request.body.permissions).toEqual(['CASH_VIEW']);
    first.flush(role('R1', ['CASH_VIEW']));
    await flush();
    http.expectOne({ method: 'PUT', url: '/api/roles/R2' }).flush(
      {
        status: 403,
        title: 'Forbidden',
        code: 'PERMISSION_NOT_HELD',
        detail: 'Bạn chưa có quyền',
      },
      { status: 403, statusText: 'Forbidden' },
    );
    await flush();
    http.expectOne('/api/auth/me').flush({ access: accessOf({}, []) });
    await saving;
    expect(store.dirtyCount()).toBe(1);
    expect(added().join()).toContain('Vai trò "Vai trò R2"');
    expect(added().join()).toContain('Đã lưu: Vai trò R1.');
    // Quyền của mình vừa đổi (mất ROLE_MANAGE): bảng chuyển sang chỉ xem.
    expect(store.canManage()).toBe(false);
  });

  it('không cho tích quyền chưa có ở mọi cửa hàng', async () => {
    setup({ ST001: ['CASH_VIEW', 'SALE_CREATE'], ST002: ['CASH_VIEW'] }, ['ROLE_MANAGE']);
    const store = TestBed.inject(RolesStore);
    const loading = store.load();
    http.expectOne('/api/roles').flush([role('R1', [])]);
    http.expectOne('/api/stores').flush(STORES);
    await loading;
    store.toggle('R1', 'SALE_CREATE', true);
    expect(store.dirtyCount()).toBe(0);
    store.toggleGroup('R1', ['CASH_VIEW', 'CASH_MANAGE']);
    expect(added()).toContain('info: Bỏ qua 1 quyền bạn chưa có ở mọi cửa hàng');
  });

  it('đăng xuất từ xa: chỉ phiên đang mở của người khác tại cửa hàng có quyền', async () => {
    setup({ ST001: ['SHIFT_VIEW', 'EMPLOYEE_MANAGE'], ST002: ['SHIFT_VIEW'] });
    const store = TestBed.inject(LoginSessionsStore);
    const open = { sessionId: 'PH1', storeId: 'ST001', current: false, employeeName: 'A' };
    expect(store.canEnd(open)).toBe(true);
    expect(store.canEnd({ ...open, current: true })).toBe(false);
    expect(store.canEnd({ ...open, storeId: 'ST002' })).toBe(false);
    expect(store.canEnd({ ...open, endedAt: '2026-12-22T10:00:00' })).toBe(false);
    const done = store.end(open);
    http
      .expectOne({ method: 'POST', url: '/api/sessions/PH1/end' })
      .flush({ ...open, endedAt: '2026-12-22T10:00:00', endReason: 'ENDED_BY_MANAGER' });
    await flush();
    const list = http.expectOne((r) => r.url === '/api/sessions');
    list.flush(page([]));
    expect((await done)?.endReason).toBe('ENDED_BY_MANAGER');
    expect(added()).toContain('success: Đã đăng xuất phiên PH1');
  });

  it('lọc phiên: mã nhân viên viết hoa, "Đang đăng nhập" là openOnly', async () => {
    setup({ ST001: ['SHIFT_VIEW'] });
    const store = TestBed.inject(LoginSessionsStore);
    store.list.text.set(' nv0200 ');
    void store.list.setFilters({ status: 'OPEN', storeId: 'ST001' });
    const request = http.expectOne((r) => r.url === '/api/sessions');
    expect(request.request.params.get('employeeId')).toBe('NV0200');
    expect(request.request.params.get('openOnly')).toBe('true');
    expect(request.request.params.get('storeId')).toBe('ST001');
    request.flush(page([]));
    await flush();
  });
});
