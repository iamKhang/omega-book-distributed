/**
 * Nonce CSP do nginx điền vào thuộc tính ngCspNonce của <ob-root> (sub_filter, mỗi yêu cầu một
 * giá trị). Angular tự dùng thuộc tính này cho style của thành phần; PrimeNG cần được truyền vào
 * để thẻ <style> của chủ đề cũng mang nonce. Khi chạy ng serve không có nonce.
 */
export function cspNonce(doc: Document = document): string | undefined {
  const value = doc.querySelector('ob-root')?.getAttribute('ngCspNonce');
  return value && !value.includes('CSP_NONCE') ? value : undefined;
}
