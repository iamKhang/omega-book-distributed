import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MessageService } from 'primeng/api';

import { accessOf, loginResponse } from '../testing';
import { apiInterceptor } from './api-interceptor';
import { AuthService } from './auth.service';
import { clearToken, isExpired, readToken, writeToken } from './token-storage';
import { errorInterceptor } from '../errors/error-interceptor';

describe('Lưu token', () => {
  it('chỉ sessionStorage, bỏ token hỏng hoặc hết hạn', () => {
    writeToken({ accessToken: 'a', expiresAt: '2999-01-01T00:00:00', shiftId: 'CA1' });
    expect(readToken()?.accessToken).toBe('a');
    expect(localStorage.length).toBe(0);
    writeToken({ accessToken: 'b', expiresAt: '2000-01-01T00:00:00', shiftId: null });
    expect(readToken()).toBeNull();
    expect(sessionStorage.length).toBe(0);
    sessionStorage.setItem('omega.auth', '{không phải json');
    expect(readToken()).toBeNull();
    clearToken();
    expect(isExpired({ accessToken: 'x', expiresAt: null, shiftId: null })).toBe(false);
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
        provideHttpClient(withInterceptors([apiInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
        MessageService,
      ],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  }

  afterEach(() => http.verify());

  it('đăng nhập lưu token, nhân viên, quyền', async () => {
    setup();
    const done = firstValueFrom(auth.login({ employeeId: 'NV1', password: 'p', force: false }));
    const request = http.expectOne('/api/auth/login');
    expect(request.request.body).toEqual({ employeeId: 'NV1', password: 'p', force: false });
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush(loginResponse(accessOf({ ST001: ['SALE_CREATE'] })));
    await done;
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.token()).toBe('jwt-token');
    expect(auth.employee()?.name).toBe('Lê Hoàng Khang');
    expect(auth.access().can('SALE_CREATE')).toBe(true);
    expect(readToken()?.accessToken).toBe('jwt-token');
  });

  it('mở lại trang: khôi phục phiên bằng /api/auth/me', async () => {
    writeToken({ accessToken: 'saved', expiresAt: '2999-01-01T00:00:00', shiftId: 'CA1' });
    setup();
    const restoring = auth.restore();
    const me = http.expectOne('/api/auth/me');
    expect(me.request.headers.get('Authorization')).toBe('Bearer saved');
    me.flush({ shiftId: 'CA1', employee: { name: 'A' }, access: accessOf({}) });
    await restoring;
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('token đã bị đăng xuất ở máy chủ: khôi phục thất bại, xoá token', async () => {
    writeToken({ accessToken: 'old', expiresAt: '2999-01-01T00:00:00', shiftId: 'CA1' });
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
    expect(readToken()).toBeNull();
  });

  it('đăng xuất gọi máy chủ, xoá phiên và đơn đang lập, về trang đăng nhập (kể cả khi mạng lỗi)', async () => {
    setup();
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const login = firstValueFrom(auth.login({ employeeId: 'NV1', password: 'p' }));
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf({})));
    await login;
    sessionStorage.setItem('omega.sales.order.NV1', '{}');
    const logout = auth.logout();
    const request = http.expectOne('/api/auth/logout');
    expect(request.request.headers.get('Authorization')).toBe('Bearer jwt-token');
    request.error(new ProgressEvent('error'));
    await logout;
    expect(auth.isAuthenticated()).toBe(false);
    expect(sessionStorage.length).toBe(0);
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
});
