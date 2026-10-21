import { describe, expect, it } from 'vitest';

import { dropAfterSignOut } from './api-interceptor';

describe('dropAfterSignOut', () => {
  it('bỏ yêu cầu đổi dữ liệu ngoài /api/auth', () => {
    expect(dropAfterSignOut('POST', '/api/sales/quote')).toBe(true);
    expect(dropAfterSignOut('delete', '/api/drafts/1')).toBe(true);
  });

  it('vẫn gửi đọc dữ liệu và các yêu cầu đăng nhập, đăng xuất', () => {
    expect(dropAfterSignOut('GET', '/api/products')).toBe(false);
    expect(dropAfterSignOut('POST', '/api/auth/login')).toBe(false);
    expect(dropAfterSignOut('POST', '/api/auth/logout')).toBe(false);
  });
});
