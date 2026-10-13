/** Cookie đọc được bằng JavaScript (không HttpOnly) có tên này và giá trị khác rỗng. */
export function hasCookie(name: string, cookies: string = readCookies()): boolean {
  return cookies
    .split(';')
    .map((part) => part.trim())
    .some((part) => part.startsWith(`${name}=`) && part.length > name.length + 1);
}

function readCookies(): string {
  try {
    return typeof document === 'undefined' ? '' : document.cookie;
  } catch {
    return '';
  }
}
