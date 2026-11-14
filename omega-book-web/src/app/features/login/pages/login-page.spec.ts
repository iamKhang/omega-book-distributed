import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';

import { apiInterceptor } from '../../../core/auth/api-interceptor';
import { errorInterceptor } from '../../../core/errors/error-interceptor';
import { accessOf, loginResponse } from '../../../core/testing';
import { REMEMBERED_ID_KEY } from '../data/login-rules';
import { LoginPage } from './login-page';

describe('LoginPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(withInterceptors([apiInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
        MessageService,
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  async function render() {
    const fixture = TestBed.createComponent(LoginPage);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const set = async (id: string, value: string) => {
      const input = root.querySelector<HTMLInputElement>(`#${id}`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
      await fixture.whenStable();
    };
    const submit = async () => {
      root.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
      await fixture.whenStable();
    };
    return { fixture, root, set, submit };
  }

  it('báo từng lỗi một như máy quầy', async () => {
    const { root, set, submit } = await render();
    await submit();
    expect(root.textContent).toContain('Vui lòng nhập mã nhân viên');
    expect(root.textContent).not.toContain('Vui lòng nhập mật khẩu');
    await set('employeeId', 'NV120032023002');
    await submit();
    expect(root.textContent).toContain('Vui lòng nhập mật khẩu');
    http.expectNone('/api/auth/login');
  });

  it('đăng nhập đúng: nhớ mã nhân viên, vào trang định mở', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { set, submit } = await render();
    await set('employeeId', ' NV120032023002 ');
    await set('password', 'OmegaTest2026');
    await submit();
    const request = http.expectOne('/api/auth/login');
    expect(request.request.body).toEqual({
      employeeId: 'NV120032023002',
      password: 'OmegaTest2026',
      force: false,
    });
    request.flush(loginResponse(accessOf({})));
    expect(localStorage.getItem(REMEMBERED_ID_KEY)).toBe('NV120032023002');
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('đăng nhập bằng tài khoản admin / admin của lần chạy đầu (không theo dạng mã NV)', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { root, set, submit } = await render();
    await set('employeeId', 'admin');
    await set('password', 'admin');
    await submit();
    expect(root.textContent).not.toContain('Vui lòng nhập');
    const request = http.expectOne('/api/auth/login');
    expect(request.request.body).toEqual({ employeeId: 'admin', password: 'admin', force: false });
    request.flush(loginResponse(accessOf({})));
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('sai mật khẩu: hiện "tiêu đề: nội dung" trên form, không bật thông báo nổi', async () => {
    const add = vi.spyOn(TestBed.inject(MessageService), 'add');
    const { fixture, root, set, submit } = await render();
    await set('employeeId', 'NV1');
    await set('password', 'sai');
    await submit();
    http.expectOne('/api/auth/login').flush(
      {
        type: 'about:blank',
        title: 'Unauthorized',
        status: 401,
        detail: 'Sai mã nhân viên hoặc mật khẩu',
        code: 'INVALID_CREDENTIALS',
      },
      { status: 401, statusText: 'Unauthorized' },
    );
    await fixture.whenStable();
    expect(root.querySelector('[data-testid="login-error"]')?.textContent).toContain(
      'Sai mã nhân viên hoặc mật khẩu',
    );
    expect(add).not.toHaveBeenCalled();
  });
});
