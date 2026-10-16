/** Bỏ dấu tiếng Việt, chữ thường: tìm "ban hang" ra "Bán hàng". */
export function fold(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .toLowerCase()
    .trim();
}

/** Từ cuối của họ tên ("Lê Hoàng Khang" → "Khang"), như lời chào của máy quầy. */
export function givenName(fullName: string | null | undefined): string {
  const parts = (fullName ?? '').trim().split(/\s+/);
  return parts[parts.length - 1] ?? '';
}

/** Hai chữ đầu của họ tên cho ảnh đại diện chữ ("Lê Hoàng Khang" → "LK"), như Ui.initials. */
export function initials(name: string | null | undefined): string {
  const parts = (name ?? '').trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) {
    return '?';
  }
  const first = parts[0].charAt(0);
  const last = parts.length > 1 ? parts[parts.length - 1].charAt(0) : '';
  return (first + last).toLocaleUpperCase('vi');
}
