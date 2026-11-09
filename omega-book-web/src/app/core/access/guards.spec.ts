import { ChangeDetectionStrategy, Component, provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { MessageService } from 'primeng/api';
import { firstValueFrom } from 'rxjs';

import type { Permission } from '../api/model';
import { apiInterceptor } from '../auth/api-interceptor';
import { authGuard, guestGuard } from '../auth/auth.guards';
import { AuthService } from '../auth/auth.service';
import { accessOf, loginResponse } from '../testing';
import { CanDirective } from './can.directive';
import { FORBIDDEN_FEATURE, permissionGuard } from './permission.guard';

@Component({
  selector: 'ob-page',
  template: 'trang',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
class Page {}

@Component({
  selector: 'ob-can-host',
  imports: [CanDirective],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button *obCan="'SALE_CREATE'">Bán hàng</button>
    <button *obCan="['STORE_MANAGE', 'DEVICE_MANAGE']">Máy quầy</button>
    <span *obCan="'STORE_MANAGE'; else none">Cửa hàng</span>
    <ng-template #none><em>Không có quyền cửa hàng</em></ng-template>
    <i *obCan="'DEVICE_MANAGE'; store: 'ST002'">ST002</i>
  `,
})
class CanHost {}

describe('Guard và *obCan', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([
          { path: 'login', canMatch: [guestGuard], component: Page },
          {
            path: '',
            canActivate: [authGuard],
            children: [
              { path: '', component: Page },
              {
                path: 'pos',
                canMatch: [permissionGuard],
                data: { anyOf: ['SALE_CREATE'] },
                component: Page,
              },
              {
                path: 'stores',
                canMatch: [permissionGuard],
                data: { anyOf: ['STORE_MANAGE'] },
                component: Page,
              },
              {
                path: 'customers',
                canMatch: [permissionGuard],
                data: { anyOf: [] },
                component: Page,
              },
            ],
          },
        ]),
        provideHttpClient(withInterceptors([apiInterceptor])),
        provideHttpClientTesting(),
        MessageService,
      ],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  async function loginWith(stores: Record<string, Permission[]>): Promise<void> {
    const done = firstValueFrom(auth.login({ employeeId: 'NV1', password: 'p' }));
    http.expectOne('/api/auth/login').flush(loginResponse(accessOf(stores)));
    await done;
  }

  it('chưa đăng nhập: về /login, nhớ trang định mở', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/pos');
    expect(TestBed.inject(Router).url).toBe('/login?returnUrl=%2Fpos');
  });

  it('đã đăng nhập: /login chuyển về trang chủ; route theo quyền, không theo vai trò', async () => {
    await loginWith({ ST001: ['SALE_CREATE'] });
    const add = vi.spyOn(TestBed.inject(MessageService), 'add');
    const harness = await RouterTestingHarness.create();
    const router = TestBed.inject(Router);
    await harness.navigateByUrl('/login');
    expect(router.url).toBe('/');
    await harness.navigateByUrl('/pos');
    expect(router.url).toBe('/pos');
    await harness.navigateByUrl('/customers');
    expect(router.url).toBe('/customers');
    await harness.navigateByUrl('/stores');
    expect(router.url).toBe('/');
    expect(add).toHaveBeenCalledWith(expect.objectContaining({ detail: FORBIDDEN_FEATURE }));
  });

  it('*obCan ẩn hiện theo quyền, có else và theo cửa hàng', async () => {
    await loginWith({ ST001: ['SALE_CREATE'], ST002: ['DEVICE_MANAGE'] });
    const fixture = TestBed.createComponent(CanHost);
    await fixture.whenStable();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Bán hàng');
    expect(text).toContain('Máy quầy');
    expect(text).not.toContain('Cửa hàng ');
    expect(text).toContain('Không có quyền cửa hàng');
    expect(text).toContain('ST002');
  });
});
