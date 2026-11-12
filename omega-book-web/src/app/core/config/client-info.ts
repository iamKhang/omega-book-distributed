import { environment } from '../../../environments/environment';

/** Header nhận diện ứng dụng gửi kèm mọi yêu cầu (ReleaseProtocol ở omega-book-common). */
export const CLIENT_HEADERS = {
  app: 'X-Omega-Client-App',
  version: 'X-Omega-Client-Version',
} as const;

export const CLIENT_APP = 'web';
export const CLIENT_VERSION = environment.version;
export const APP_NAME = 'Omega Book';
