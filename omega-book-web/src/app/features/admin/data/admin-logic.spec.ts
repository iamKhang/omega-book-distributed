import type { StoreAdminDto, SystemSettingDto } from '../../../core/api/model';
import {
  companyDirty,
  companyFormOf,
  companyRequest,
  letterhead,
  validateCompany,
} from './company-rules';
import {
  appName,
  bundleProblem,
  compareVersions,
  keyText,
  minimumError,
  parseVersion,
  sizeText,
} from './release-rules';
import {
  changedSettings,
  diffText,
  groupSettings,
  historyValue,
  inputId,
  parseSetting,
  rangeError,
  settingHint,
} from './settings-rules';
import {
  blockersText,
  effectsText,
  filterStores,
  storeRequest,
  validateStore,
} from './store-rules';

const store = (storeId: string, name: string, active = true): StoreAdminDto => ({
  storeId,
  name,
  address: `${name} Quận 1`,
  active,
  registers: 2,
  activeRegisters: 1,
  openSessions: 0,
  activeEmployees: 3,
});

const setting = (over: Partial<SystemSettingDto> = {}): SystemSettingDto => ({
  key: 'RETURN_WINDOW_DAYS',
  label: 'Số ngày được đổi trả',
  group: 'Đổi trả',
  unit: 'ngày',
  value: 7,
  defaultValue: 7,
  min: 0,
  max: 365,
  ...over,
});

describe('Cửa hàng (quy tắc như StoresView, StoreForm)', () => {
  it('lọc theo mã, tên, địa chỉ không dấu và theo trạng thái', () => {
    const all = [store('ST001', 'Omega Bảo'), store('ST002', 'Omega Thọ', false)];
    expect(filterStores(all, 'bao', null).map((s) => s.storeId)).toEqual(['ST001']);
    expect(filterStores(all, 'st00', false).map((s) => s.storeId)).toEqual(['ST002']);
    expect(filterStores(all, '', true).map((s) => s.storeId)).toEqual(['ST001']);
  });

  it('kiểm mã, tên, địa chỉ, điện thoại; mã trống thì máy chủ tự cấp', () => {
    const value = { storeId: 'ST 3', name: ' ', address: '', phone: '123' };
    expect(validateStore(value, true)).toEqual({
      storeId: 'Mã gồm 2 đến 20 chữ cái, chữ số, không dấu, không khoảng trắng',
      name: 'Tên cửa hàng không được để trống',
      address: 'Địa chỉ không được để trống',
      phoneNumber: 'Số điện thoại gồm 10 hoặc 11 chữ số, bắt đầu bằng 0',
    });
    const ok = { storeId: '', name: ' Omega Q9 ', address: 'Q9', phone: '' };
    expect(validateStore(ok, true)).toEqual({});
    expect(storeRequest(ok, true)).toEqual({ name: 'Omega Q9', address: 'Q9' });
    // sửa: không gửi mã
    expect(validateStore({ ...ok, storeId: '!!' }, false)).toEqual({});
  });

  it('việc còn dở và ảnh hưởng khi ngừng hoạt động như máy quầy', () => {
    const text = blockersText({
      storeId: 'ST001',
      activeRegisters: 0,
      activeEmployees: 0,
      employeesLosingLogin: 0,
      blockers: [{ kind: 'OPEN_CASH_SESSION', count: 4, references: ['CA1', 'CA2', 'CA3'] }],
    });
    expect(text).toBe(
      'Hãy xử lí xong các việc sau rồi thử lại:\n\n• Ca thu ngân chưa kết (4): CA1, CA2, CA3, …\n' +
        '  Kết ca (hoặc quản lý kết ca hộ) ở Quỹ tiền mặt › Ca thu ngân.',
    );
    const effects = effectsText({
      storeId: 'ST009',
      activeRegisters: 2,
      activeEmployees: 3,
      employeesLosingLogin: 1,
      blockers: [],
    });
    expect(effects).toContain('2 quầy thu ngân không mở ca được nữa.');
    expect(effects).toContain('3 nhân viên có cửa hàng gốc ở đây, trong đó 1 người');
  });
});

describe('Cài đặt hệ thống (SystemSettingsView)', () => {
  it('đọc số, kiểm giới hạn, gợi ý và mã ô', () => {
    expect(parseSetting('1.000')).toBe(1000);
    expect(parseSetting('1,5')).toBeNull();
    expect(parseSetting('')).toBeNull();
    expect(rangeError(setting(), 'abc')).toBe('Vui lòng nhập số nguyên');
    expect(rangeError(setting(), '400')).toBe('Số ngày được đổi trả phải từ 0 đến 365 ngày');
    expect(rangeError(setting(), '30')).toBeNull();
    expect(settingHint(setting())).toBe('Từ 0 đến 365 ngày · Mặc định 7 ngày');
    expect(inputId('RETURN_WINDOW_DAYS')).toBe('setting-return-window-days');
  });

  it('chỉ gửi ô đã đổi; danh sách cũ → mới để hỏi lại', () => {
    const all = [
      setting(),
      setting({
        key: 'VOUCHER_FAILED_WINDOW_MINUTES',
        label: 'Khoảng',
        unit: 'phút',
        value: 10,
        group: 'Voucher',
      }),
    ];
    const changed = changedSettings(all, {
      RETURN_WINDOW_DAYS: '7',
      VOUCHER_FAILED_WINDOW_MINUTES: '15',
    });
    expect(changed).toEqual({ VOUCHER_FAILED_WINDOW_MINUTES: 15 });
    expect(diffText(all, changed)).toBe('• Khoảng: 10 → 15 phút');
    expect(groupSettings(all).map((g) => g.group)).toEqual(['Đổi trả', 'Voucher']);
  });

  it('giá trị trong lịch sử', () => {
    expect(historyValue('RETURN_WINDOW_DAYS', '')).toBe('(mặc định)');
    expect(historyValue('COMPANY.NAME', '')).toBe('(trống)');
    expect(historyValue('RETURN_WINDOW_DAYS', '30')).toBe('30 ngày');
  });
});

describe('Thông tin doanh nghiệp (CompanyInfoView, Letterhead)', () => {
  it('kiểm mã số thuế, hotline, website', () => {
    const value = {
      ...companyFormOf(null),
      taxCode: '123',
      hotline: 'abc',
      website: 'không phải web',
    };
    const errors = validateCompany(value);
    expect(Object.keys(errors).sort()).toEqual(['hotline', 'taxCode', 'website']);
    expect(
      validateCompany({
        ...value,
        taxCode: '0312345678',
        hotline: '1800 0000',
        website: 'omegabook.vn',
      }),
    ).toEqual({});
  });

  it('bản xem trước: tên in hoa, dòng trống không in; ô trống gửi null', () => {
    const value = {
      ...companyFormOf({ name: 'Omega Book' }),
      slogan: 'Đọc mỗi ngày',
      taxCode: '0312345678',
      website: 'omegabook.vn',
      hotline: '',
    };
    const head = letterhead(companyRequest(value));
    expect(head.heading).toBe('OMEGA BOOK');
    expect(head.slogan).toBe('"Đọc mỗi ngày"');
    expect(head.legalLine).toBe('MST: 0312345678  ·  omegabook.vn');
    expect(head.hotlineLine).toBeNull();
    expect(companyRequest(value).hotline).toBeNull();
    expect(companyDirty({ name: 'Omega Book' }, value)).toBe(true);
    expect(companyDirty({ name: 'Omega Book' }, companyFormOf({ name: 'Omega Book' }))).toBe(false);
  });
});

describe('Phiên bản máy quầy (ClientReleasesView, ClientVersion)', () => {
  it('so phiên bản như máy quầy: số, nhãn thử nghiệm, dev', () => {
    const v = (t: string) => parseVersion(t)!;
    expect(compareVersions(v('2.10.0'), v('2.9.1'))).toBeGreaterThan(0);
    expect(compareVersions(v('2.0'), v('2.0.0'))).toBe(0);
    expect(compareVersions(v('2.0.0-rc.1'), v('2.0.0'))).toBeLessThan(0);
    expect(parseVersion('dev')?.dev).toBe(true);
    expect(parseVersion('2')).toBeNull();
    expect(parseVersion('abc')).toBeNull();
  });

  it('phiên bản tối thiểu: trống là bỏ giới hạn, không cao hơn bản mới nhất', () => {
    expect(minimumError('', null)).toBeNull();
    expect(minimumError('x', '2.0.0')).toBe('Phiên bản có dạng số.số[.số], ví dụ 2.1.0');
    expect(minimumError('2.0.0', null)).toBe('Chưa có bản nào được phát hành cho nền tảng này');
    expect(minimumError('3.0', '2.0.0')).toBe(
      'Không được cao hơn bản mới nhất đã phát hành (2.0.0)',
    );
    expect(minimumError('2.0', '2.0.0')).toBeNull();
  });

  it('ứng dụng không rõ là bản cũ; gói phải là .zip trong giới hạn', () => {
    expect(appName(null)).toBe('Không rõ (bản cũ)');
    expect(appName('fx')).toBe('JavaFX');
    const zip = new File(['x'], 'omega-2.0.0-win.zip');
    expect(bundleProblem(zip, 1024)).toBeNull();
    expect(bundleProblem(new File(['x'], 'a.jar'), 1024)).toBe(
      'Gói phát hành là file .zip do lệnh release-bundle tạo',
    );
    expect(bundleProblem(new File(['xx'], 'a.zip'), 1)).toContain('Gói lớn quá giới hạn');
    expect(sizeText(1536)).toBe('2 KB');
    expect(sizeText(3.46 * 1024 * 1024)).toBe('3,5 MB');
    expect(keyText({ maxBundleBytes: 1, allowDevClients: false })).toContain(
      'Máy chủ chưa cấu hình khoá công khai',
    );
  });
});
