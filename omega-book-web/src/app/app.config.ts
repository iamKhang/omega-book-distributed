import {
  provideHttpClient,
  withFetch,
  withInterceptors,
  withXsrfConfiguration,
} from '@angular/common/http';
import {
  ApplicationConfig,
  LOCALE_ID,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZonelessChangeDetection,
} from '@angular/core';
import { registerLocaleData } from '@angular/common';
import localeVi from '@angular/common/locales/vi';
import { provideRouter, withComponentInputBinding, withInMemoryScrolling } from '@angular/router';
import { MessageService } from 'primeng/api';
import { providePrimeNG } from 'primeng/config';

import { routes } from './app.routes';
import { apiInterceptor } from './core/auth/api-interceptor';
import { AuthService, XSRF_COOKIE, XSRF_HEADER } from './core/auth/auth.service';
import { csrfRetryInterceptor } from './core/auth/csrf-retry-interceptor';
import { cspNonce } from './core/config/csp';
import { errorInterceptor } from './core/errors/error-interceptor';
import { OmegaPreset } from './core/layout/theme-preset';
import { PRIMENG_VI } from './core/layout/primeng-vi';

registerLocaleData(localeVi);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideZonelessChangeDetection(),
    provideRouter(
      routes,
      withComponentInputBinding(),
      withInMemoryScrolling({ scrollPositionRestoration: 'top' }),
    ),
    // Phiên là cookie HttpOnly (máy chủ đặt); XSRF có sẵn của Angular gắn X-XSRF-TOKEN cho yêu cầu
    // đổi dữ liệu cùng nguồn. apiInterceptor gắn header bản web; errorInterceptor đọc lỗi;
    // csrfRetryInterceptor gửi lại một lần khi token CSRF cũ (chạy trong cùng, thấy lỗi trước).
    provideHttpClient(
      withFetch(),
      withXsrfConfiguration({ cookieName: XSRF_COOKIE, headerName: XSRF_HEADER }),
      withInterceptors([apiInterceptor, errorInterceptor, csrfRetryInterceptor]),
    ),
    { provide: LOCALE_ID, useValue: 'vi' },
    MessageService,
    providePrimeNG({
      theme: {
        preset: OmegaPreset,
        options: {
          darkModeSelector: '.dark',
          cssLayer: { name: 'primeng', order: 'theme, base, primeng, components, utilities' },
        },
      },
      ripple: false,
      translation: PRIMENG_VI,
      csp: { nonce: cspNonce() },
    }),
    provideAppInitializer(() => inject(AuthService).restore()),
  ],
};
