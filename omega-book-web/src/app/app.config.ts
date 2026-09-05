import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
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
import { AuthService } from './core/auth/auth.service';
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
    // apiInterceptor gắn token, header client; errorInterceptor đọc lỗi (chạy sau, thấy lỗi trước).
    provideHttpClient(withFetch(), withInterceptors([apiInterceptor, errorInterceptor])),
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
