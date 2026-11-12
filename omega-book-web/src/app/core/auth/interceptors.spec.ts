import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';
import { firstValueFrom } from 'rxjs';

import { silentErrors } from '../errors/http-context';
import { errorInterceptor } from '../errors/error-interceptor';
import { toProblem } from '../errors/problem';
import { UpdateRequired } from '../errors/update-required';
import { accessOf, loginResponse } from '../testing';
import { apiInterceptor, isApiUrl } from './api-interceptor';
import { csrfRetryInterceptor } from './csrf-retry-interceptor';
import { AuthService } from './auth.service';

describe('Interceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;
  let messages: MessageService;
  let auth: AuthService;
  let router: Router;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(
          withInterceptors([apiInterceptor, errorInterceptor, csrfRetryInterceptor]),
        ),
        provideHttpClientTesting(),
        MessageService,
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
    messages = TestBed.inject(MessageService);
    auth = TestBed.inject(AuthService);
    router = TestBed.inject(Router);
    const login = firstValueFrom(auth.login({ employeeId: 'NV1', password: 'p' }));
    controller.expectOne('/api/auth/login').flush(loginResponse(accessOf({})));
    await login;
  });

  afterEach(() => controller.verify());

  afterEach(() => {
    document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('gắn header bản web cho /api cùng nguồn, không có Bearer (phiên là cookie HttpOnly)', () => {
    http.get('/api/bills').subscribe();
    const request = controller.expectOne('/api/bills').request;
    expect(request.headers.has('Authorization')).toBe(false);
    expect(request.headers.get('X-Omega-Client-App')).toBe('web');
    expect(request.headers.get('X-Omega-Client-Version')).toMatch(/^\d+\.\d+\.\d+/);
  });

  it('không gửi header bản web, token CSRF ra địa chỉ khác nguồn', () => {
    document.cookie = 'XSRF-TOKEN=abc; Path=/';
    http.post('https://example.com/api/x', {}).subscribe();
    const request = controller.expectOne('https://example.com/api/x').request;
    expect(request.headers.has('Authorization')).toBe(false);
    expect(request.headers.has('X-Omega-Client-App')).toBe(false);
    expect(request.headers.has('X-XSRF-TOKEN')).toBe(false);
    expect(isApiUrl(`${location.origin}/api/bills`)).toBe(true);
    expect(isApiUrl('/assets/x.png')).toBe(false);
  });

  it('token CSRF chỉ gửi kèm yêu cầu đổi dữ liệu', () => {
    document.cookie = 'XSRF-TOKEN=abc; Path=/';
    http.get('/api/bills').subscribe();
    expect(controller.expectOne('/api/bills').request.headers.has('X-XSRF-TOKEN')).toBe(false);
    http.post('/api/sales/drafts', {}).subscribe();
    expect(controller.expectOne('/api/sales/drafts').request.headers.get('X-XSRF-TOKEN')).toBe(
      'abc',
    );
  });

  it('403 CSRF_TOKEN_INVALID: gửi lại một lần với cookie mới, không bật thông báo', async () => {
    const add = vi.spyOn(messages, 'add');
    document.cookie = 'XSRF-TOKEN=cu; Path=/';
    const saved = firstValueFrom(http.post('/api/sales/drafts', { a: 1 }));
    const first = controller.expectOne('/api/sales/drafts');
    expect(first.request.headers.get('X-XSRF-TOKEN')).toBe('cu');
    // máy chủ đặt cookie mới trong câu trả lời 403
    document.cookie = 'XSRF-TOKEN=moi; Path=/';
    first.flush(
      { type: 'about:blank', title: 'Forbidden', status: 403, code: 'CSRF_TOKEN_INVALID' },
      { status: 403, statusText: 'Forbidden' },
    );
    await Promise.resolve();
    await new Promise((resolve) => setTimeout(resolve));
    const retry = controller.expectOne('/api/sales/drafts');
    expect(retry.request.headers.get('X-XSRF-TOKEN')).toBe('moi');
    expect(retry.request.body).toEqual({ a: 1 });
    retry.flush({ ok: true });
    expect(await saved).toEqual({ ok: true });
    expect(add).not.toHaveBeenCalled();

    // Vẫn bị từ chối với token mới: không lặp lại, báo lỗi
    const again = firstValueFrom(http.post('/api/x', {})).catch(() => null);
    controller
      .expectOne('/api/x')
      .flush(
        { type: 'about:blank', title: 'Forbidden', status: 403, code: 'CSRF_TOKEN_INVALID' },
        { status: 403, statusText: 'Forbidden' },
      );
    await again;
    controller.expectNone('/api/x');
    expect(add).toHaveBeenCalledTimes(1);
  });

  it('ProblemDetail thành thông báo nổi', async () => {
    const add = vi.spyOn(messages, 'add');
    const failed = firstValueFrom(http.get('/api/bills/X')).catch((e: unknown) => e);
    controller.expectOne('/api/bills/X').flush(
      {
        type: 'about:blank',
        title: 'Not Found',
        status: 404,
        detail: 'Không tìm thấy đơn X',
        code: 'NOT_FOUND',
      },
      { status: 404, statusText: 'Not Found' },
    );
    const error = await failed;
    expect(add).toHaveBeenCalledWith(
      expect.objectContaining({
        severity: 'error',
        summary: 'Không thực hiện được',
        detail: 'Không tìm thấy đơn X',
      }),
    );
    expect(toProblem(error).code).toBe('NOT_FOUND');
  });

  it('yêu cầu tự hiện lỗi (SILENT_ERRORS) không bật thông báo; lỗi theo trường đọc được', async () => {
    const add = vi.spyOn(messages, 'add');
    const failed = firstValueFrom(http.post('/api/x', {}, { context: silentErrors() })).catch(
      (e: unknown) => e,
    );
    controller.expectOne('/api/x').flush(
      {
        type: 'about:blank',
        title: 'Bad Request',
        status: 400,
        detail: 'Dữ liệu không hợp lệ',
        code: 'VALIDATION_FAILED',
        errors: { name: 'Vui lòng nhập tên' },
      },
      { status: 400, statusText: 'Bad Request' },
    );
    const problem = toProblem(await failed);
    expect(add).not.toHaveBeenCalled();
    expect(problem.fieldErrors).toEqual({ name: 'Vui lòng nhập tên' });
  });

  it('403 hiện "Không có quyền"; mất mạng hiện "Mất kết nối"', async () => {
    const add = vi.spyOn(messages, 'add');
    const denied = firstValueFrom(http.get('/api/a')).catch(() => null);
    controller.expectOne('/api/a').flush(
      {
        type: 'about:blank',
        title: 'Forbidden',
        status: 403,
        detail: 'Cần quyền BILL_VIEW',
        code: 'ACCESS_DENIED',
      },
      { status: 403, statusText: 'Forbidden' },
    );
    await denied;
    const offline = firstValueFrom(http.get('/api/b')).catch(() => null);
    controller.expectOne('/api/b').error(new ProgressEvent('error'), { status: 0 });
    await offline;
    expect(add.mock.calls.map((c) => c[0].summary)).toEqual(['Không có quyền', 'Mất kết nối']);
  });

  it('lỗi không có nội dung: câu dễ hiểu, không lộ mã lỗi, mã HTTP', async () => {
    const add = vi.spyOn(messages, 'add');
    const failed = firstValueFrom(http.get('/api/c')).catch(() => null);
    controller.expectOne('/api/c').flush(null, { status: 500, statusText: 'Server Error' });
    await failed;
    const detail = String(add.mock.calls[0][0].detail);
    expect(detail).toBe('Có lỗi xảy ra, vui lòng thử lại sau.');
    expect(detail).not.toMatch(/HTTP|UNKNOWN|500/);
  });

  it('401 (phiên hết hạn, đăng nhập ở máy khác): xoá phiên, về đăng nhập, nhớ trang', async () => {
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const failed = firstValueFrom(http.get('/api/bills')).catch(() => null);
    controller
      .expectOne('/api/bills')
      .flush(
        { type: 'about:blank', title: 'Unauthorized', status: 401, code: 'UNAUTHENTICATED' },
        { status: 401, statusText: 'Unauthorized' },
      );
    await failed;
    expect(auth.isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login'], expect.anything());
  });

  it('426: hiện yêu cầu tải lại trang', async () => {
    const failed = firstValueFrom(http.get('/api/x')).catch(() => null);
    controller.expectOne('/api/x').flush(
      {
        type: 'about:blank',
        title: 'Upgrade Required',
        status: 426,
        detail: 'Máy quầy cần cập nhật',
        code: 'CLIENT_UPDATE_REQUIRED',
      },
      { status: 426, statusText: 'Upgrade Required' },
    );
    await failed;
    expect(TestBed.inject(UpdateRequired).message()).toBe('Máy quầy cần cập nhật');
  });

  it('lỗi của yêu cầu tải file (Blob JSON) vẫn đọc được ProblemDetail', async () => {
    const failed = firstValueFrom(http.get('/api/bills/X/pdf', { responseType: 'blob' })).catch(
      (e: unknown) => e,
    );
    controller.expectOne('/api/bills/X/pdf').flush(
      new Blob(
        [
          JSON.stringify({
            type: 'about:blank',
            title: 'Forbidden',
            status: 403,
            code: 'ACCESS_DENIED',
            detail: 'Cần quyền',
          }),
        ],
        {
          type: 'application/problem+json',
        },
      ),
      { status: 403, statusText: 'Forbidden' },
    );
    const problem = toProblem(await failed);
    expect(problem.code).toBe('ACCESS_DENIED');
    expect(problem.message).toBe('Cần quyền');
  });
});
