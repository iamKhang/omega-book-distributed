import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MessageService } from 'primeng/api';

import { accessOf, loginResponse } from '../testing';
import { apiInterceptor } from './api-interceptor';
import { csrfRetryInterceptor } from './csrf-retry-interceptor';
import { AuthService } from './auth.service';
import { hasCookie } from './cookies';
import { errorInterceptor } from '../errors/error-interceptor';

describe('Cookie đọc được', () => {
  it('chỉ nhận cookie có tên đúng và có giá trị', () => {
    expect(hasCookie('OMEGA_SIGNED_IN', 'a=1; OMEGA_SIGNED_IN=1')).toBe(true);
    expect(hasCookie('OMEGA_SIGNED_IN', 'OMEGA_SIGNED_IN=; b=2')).toBe(false);
    expect(hasCookie('OMEGA_SIGNED_IN', 'XOMEGA_SIGNED_IN=1')).toBe(false);
    expect(hasCookie('XSRF-TOKEN', '')).toBe(false);
  });
});

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;
  let router: Router;

  function setup(): void {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'login', children: [] }]),
        provideHttpClient(
          withInterceptors([apiInterceptor, errorInterceptor, csrfRetryInterceptor]),
        ),
        provideHttpClientTesting(),
        MessageService,
      ],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  }

  afterEach(() => http.verify());

  function setCookie(cookie: string): void {
    document.cookie = cookie;
  }

  afterEach(() => {
    for (const name of ['OMEGA_SIGNED_IN', 'XSRF-TOKEN']) {
      document.cookie = `${name}=; Max-Age=0; Path=/`;
    }
  });

  it('đăng nhập giữ nhân viên, quyền; không lưu token ở đâu cả', async () => {
    setup();
    const done = firstValueFrom(auth.login({ employeeId: 'NV1', password: 'p', force: false }));
    const request = http.expectOne('/api/auth/login');
    expect(request.request.body).toEqual({ employeeId: 'NV1', password: 'p', force: false });
    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(request.request.headers.get('X-Omega-Client-App')).toBe('web');
    request.flush(loginResponse(accessOf({ ST001: ['SALE_CREATE'] })));
    await done;
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.employee()?.name).toBe('Lê Hoàng Khang');
    expect(auth.access().can('SALE_CREATE')).toBe(true);
    expect(sessionStorage.length).toBe(0);
    expect(localStorage.length).toBe(0);
  });

  it('mở lại trang có cookie báo đã đăng nhập: khôi phục phiên bằng /api/auth/me (cookie)', async () => {
    setCookie('OMEGA_SIGNED_IN=1; Path=/');
    setCookie('XSRF-TOKEN=abc; Path=/');
    setup();
    const restoring = auth.restore();
    const me = http.expectOne('/api/auth/me');
    expect(me.request.headers.has('Authorization')).toBe(false);
    expect(me.request.headers.get('X-Omega-Client-App')).toBe('web');
    me.flush({ shiftId: 'CA1', employee: { name: 'A' }, access: accessOf({}) });
    await restoring;
    expect(auth.isAuthenticated()).toBe(true);
    http.expectNone('/api/auth/csrf');
  });

  it('chưa đăng nhập: không hỏi /api/auth/me (không có 401), chỉ xin cookie CSRF', async () => {
    setup();
    const restoring = auth.restore();
    http.expectNone('/api/auth/me');
    http.expectOne('/api/auth/csrf').flush(null, { status: 204, statusText: 'No Content' });
    await restoring;
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('phiên đã bị đóng ở máy chủ: khôi phục thất bại, về đăng nhập', async () => {
    setCookie('OMEGA_SIGNED_IN=1; Path=/');
    setCookie('XSRF-TOKEN=abc; Path=/');
    setup();
    const restoring = auth.restore();
    http.expectOne('/api/auth/me').flush(
      { status: 401, title: 'x', type: 'about:blank', code: 'UNAUTHENTICATED' },
      {
        status: 401,
        statusText: 'Unauthorized',
      },
    );
    await restoring;
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('đăng xuất gọi máy chủ (kèm token CSRF), xoá phiên và đơn đang lập, về trang đăng nhập (kể cả khi mạng lỗi)', async () => {
    setCookie('XSRF-TOKEN=abc; Path=/');
    setup();
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const login = firstValueFrom(auth.login({ employeeId: 'NV1', password: 'p' }));
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf({})));
    await login;
    sessionStorage.setItem('omega.sales.order.NV1', '{}');
    const logout = auth.logout();
    const request = http.expectOne('/api/auth/logout');
    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('abc');
    request.error(new ProgressEvent('error'));
    await logout;
    expect(auth.isAuthenticated()).toBe(false);
    expect(sessionStorage.length).toBe(0);
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
});
