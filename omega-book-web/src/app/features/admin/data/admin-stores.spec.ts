import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import type { Permission, StoreAdminDto, SystemSettingDto } from '../../../core/api/model';
import { AuthService } from '../../../core/auth/auth.service';
import { accessOf, loginResponse } from '../../../core/testing';
import { CompanyStore } from './company.store';
import { ReleasesStore } from './releases.store';
import { SettingsStore } from './settings.store';
import { StoresAdminStore } from './stores-admin.store';

const flush = async () => {
  for (let i = 0; i < 5; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
  }
};
const shop = (storeId: string, over: Partial<StoreAdminDto> = {}): StoreAdminDto => ({
  storeId,
  name: `Omega ${storeId}`,
  address: 'Quận 1',
  active: true,
  registers: 1,
  activeRegisters: 1,
  openSessions: 0,
  activeEmployees: 0,
  ...over,
});
const setting = (key: string, value: number): SystemSettingDto => ({
  key: key as SystemSettingDto['key'],
  label: key,
  group: 'Nhóm',
  unit: 'phút',
  value,
  defaultValue: 10,
  min: 1,
  max: 60,
});
const policy = {
  platform: 'win',
  platformName: 'Windows',
  latestVersion: '2.0.0',
};

describe('Quản trị hệ thống (stores)', () => {
  let http: HttpTestingController;
  let messages: MessageService;
  const added = () =>
    vi
      .mocked(messages.add)
      .mock.calls.map(([m]) => `${m.severity}: ${m.summary}${m.detail ? ' | ' + m.detail : ''}`);

  function setup(chain: Permission[]) {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        StoresAdminStore,
        SettingsStore,
        CompanyStore,
        ReleasesStore,
      ],
    });
    http = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    vi.spyOn(messages, 'add');
    TestBed.inject(AuthService).login({ employeeId: 'NV119902020001', password: 'x' }).subscribe();
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf({ ST001: chain }, chain)));
  }

  afterEach(() => http.verify());

  it('thêm cửa hàng: báo mã quầy đầu tiên, tìm và mở cửa hàng mới', async () => {
    setup(['STORE_MANAGE']);
    const store = TestBed.inject(StoresAdminStore);
    expect(store.canManage()).toBe(true);
    const done = store.save(null, { name: 'Omega Q9', address: 'Q9' });
    const create = http.expectOne({ method: 'POST', url: '/api/admin/stores' });
    expect(create.request.body).toEqual({ name: 'Omega Q9', address: 'Q9' });
    create.flush(shop('ST003', { name: 'Omega Q9' }));
    await flush();
    http
      .expectOne({ method: 'GET', url: '/api/admin/stores' })
      .flush([shop('ST001'), shop('ST003', { name: 'Omega Q9' })]);
    await done;
    await flush();
    http.expectOne('/api/admin/stores/ST003').flush(shop('ST003', { name: 'Omega Q9' }));
    http.expectOne('/api/admin/stores/ST003/history').flush([]);
    await flush();
    expect(added()).toContain('success: Đã thêm cửa hàng Omega Q9 (ST003) với quầy ST003-Q1');
    expect(store.list.items().map((s) => s.storeId)).toEqual(['ST003']);
    expect(store.detail.selected()?.store.name).toBe('Omega Q9');
  });

  it('ngừng hoạt động: còn việc dở thì không cho; không còn thì gửi rồi đọc lại', async () => {
    setup(['STORE_MANAGE']);
    const store = TestBed.inject(StoresAdminStore);
    const blocked = store.checkDeactivation('ST001');
    http.expectOne('/api/admin/stores/ST001/deactivation').flush({
      storeId: 'ST001',
      activeRegisters: 1,
      activeEmployees: 2,
      employeesLosingLogin: 0,
      blockers: [{ kind: 'OPEN_CASH_SESSION', count: 1, references: ['CA1'] }],
    });
    expect((await blocked)?.allowed).toBe(false);

    const free = store.checkDeactivation('ST009');
    http.expectOne('/api/admin/stores/ST009/deactivation').flush({
      storeId: 'ST009',
      activeRegisters: 0,
      activeEmployees: 0,
      employeesLosingLogin: 0,
      blockers: [],
    });
    expect((await free)?.allowed).toBe(true);

    const stop = store.setActive(shop('ST009'), false);
    const status = http.expectOne({ method: 'PUT', url: '/api/admin/stores/ST009/status' });
    expect(status.request.body).toEqual({ active: false });
    status.flush(null);
    await flush();
    http.expectOne('/api/admin/stores/ST009').flush(shop('ST009', { active: false }));
    http.expectOne('/api/admin/stores/ST009/history').flush([]);
    await flush();
    http.match('/api/admin/stores').forEach((r) => r.flush([]));
    await stop;
    expect(added()).toContain('success: Đã ngừng hoạt động Omega ST009');
  });

  it('cài đặt: chỉ gửi ô đã đổi, ô sai không gửi, lỗi máy chủ hiện dưới ô', async () => {
    setup(['SYSTEM_SETTINGS']);
    const store = TestBed.inject(SettingsStore);
    void store.load();
    http
      .expectOne('/api/admin/settings')
      .flush([setting('VOUCHER_FAILED_WINDOW_MINUTES', 10), setting('RETURN_WINDOW_DAYS', 7)]);
    await flush();
    expect(store.canEdit()).toBe(true);
    store.setInput('VOUCHER_FAILED_WINDOW_MINUTES', '99');
    expect(store.validate()).toBeNull();
    expect(store.errors()['VOUCHER_FAILED_WINDOW_MINUTES']).toBe(
      'VOUCHER_FAILED_WINDOW_MINUTES phải từ 1 đến 60 phút',
    );
    store.setInput('VOUCHER_FAILED_WINDOW_MINUTES', '15');
    const changed = store.validate();
    expect(changed).toEqual({ VOUCHER_FAILED_WINDOW_MINUTES: 15 });
    expect(store.changesText()).toBe('1 thay đổi chưa lưu');

    const failed = store.save(changed!);
    http.expectOne({ method: 'PUT', url: '/api/admin/settings' }).flush(
      {
        status: 400,
        title: 'Dữ liệu không hợp lệ',
        errors: { VOUCHER_FAILED_WINDOW_MINUTES: 'Không hợp lệ' },
      },
      { status: 400, statusText: 'Bad Request' },
    );
    expect(await failed).toBe(false);
    expect(store.errors()['VOUCHER_FAILED_WINDOW_MINUTES']).toBe('Không hợp lệ');

    const saved = store.save(changed!);
    const put = http.expectOne({ method: 'PUT', url: '/api/admin/settings' });
    expect(put.request.body).toEqual({ values: { VOUCHER_FAILED_WINDOW_MINUTES: 15 } });
    put.flush([setting('VOUCHER_FAILED_WINDOW_MINUTES', 15), setting('RETURN_WINDOW_DAYS', 7)]);
    expect(await saved).toBe(true);
    expect(store.changesText()).toBe('Không có thay đổi chưa lưu');
    expect(added()).toContain('success: Đã lưu 1 thay đổi cài đặt hệ thống');
  });

  it('cài đặt: không có quyền thì chỉ xem', () => {
    setup(['STORE_MANAGE']);
    expect(TestBed.inject(SettingsStore).canEdit()).toBe(false);
  });

  it('thông tin doanh nghiệp: xem trước theo ô đang gõ, lưu gửi cả ô trống', async () => {
    setup(['SYSTEM_SETTINGS']);
    const store = TestBed.inject(CompanyStore);
    void store.load();
    http.expectOne('/api/company').flush({ name: 'Omega Book', hotline: '1800 0000' });
    await flush();
    expect(store.status()).toBe('Đã lưu');
    store.patch('name', 'Omega Thử');
    store.patch('hotline', '');
    expect(store.preview().heading).toBe('OMEGA THỬ');
    expect(store.preview().hotlineLine).toBeNull();
    expect(store.status()).toBe('Có thay đổi chưa lưu');
    const saving = store.save();
    const put = http.expectOne({ method: 'PUT', url: '/api/company' });
    expect(put.request.body).toMatchObject({ name: 'Omega Thử', hotline: null });
    put.flush({ name: 'Omega Thử' });
    expect(await saving).toBe(true);
    expect(store.status()).toBe('Đã lưu');
  });

  it('phiên bản tối thiểu: kiểm trên máy trước, trống là bỏ giới hạn', async () => {
    setup(['CLIENT_RELEASE_MANAGE']);
    const store = TestBed.inject(ReleasesStore);
    expect(await store.setMinimum(policy, '3.0')).toBe(
      'Không được cao hơn bản mới nhất đã phát hành (2.0.0)',
    );
    const done = store.setMinimum(policy, '  ');
    const put = http.expectOne({ method: 'PUT', url: '/api/admin/client-releases/minimum/win' });
    expect(put.request.body).toEqual({ minimumVersion: undefined });
    put.flush({ ...policy });
    await flush();
    http.expectOne('/api/admin/client-releases/policy').flush({
      maxBundleBytes: 1,
      allowDevClients: false,
      platforms: [policy],
    });
    http.expectOne('/api/admin/client-releases').flush([]);
    expect(await done).toBeNull();
    expect(added()).toContain('success: Đã bỏ giới hạn phiên bản cho Windows');
    expect(store.platforms()).toEqual([policy]);
  });

  it('tải gói: file không phải .zip thì không gửi', async () => {
    setup(['CLIENT_RELEASE_MANAGE']);
    const store = TestBed.inject(ReleasesStore);
    expect(await store.upload(new File(['x'], 'omega.jar'))).toBe(false);
    expect(added()).toContain(
      'error: Gói phát hành không hợp lệ | Gói phát hành là file .zip do lệnh release-bundle tạo',
    );
  });
});
