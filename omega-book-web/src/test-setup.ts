// Thiết lập chung cho Vitest (jsdom): sessionStorage, localStorage sạch trước mỗi test.
import { afterEach } from 'vitest';

afterEach(() => {
  sessionStorage.clear();
  localStorage.clear();
  document.documentElement.classList.remove('dark');
});
