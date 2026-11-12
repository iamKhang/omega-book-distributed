import { HttpResponse } from '@angular/common/http';

/** Tên file trong Content-Disposition (ưu tiên filename* UTF-8 có dấu). */
export function fileNameOf(disposition: string | null | undefined, fallback: string): string {
  if (!disposition) {
    return fallback;
  }
  const extended = /filename\*\s*=\s*([^']*)''([^;]+)/i.exec(disposition);
  if (extended) {
    try {
      return decodeURIComponent(extended[2].trim());
    } catch {
      // bỏ qua, dùng filename thường
    }
  }
  const plain = /filename\s*=\s*"([^"]+)"|filename\s*=\s*([^;]+)/i.exec(disposition);
  const name = plain?.[1] ?? plain?.[2]?.trim();
  return name || fallback;
}

/** Lưu Blob thành file tải về (Excel, PDF). */
export function saveBlob(blob: Blob, fileName: string, doc: Document = document): void {
  const url = URL.createObjectURL(blob);
  const link = doc.createElement('a');
  link.href = url;
  link.download = fileName;
  link.rel = 'noopener';
  link.style.display = 'none';
  doc.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

export function saveResponse(
  response: HttpResponse<Blob>,
  fallback: string,
  doc: Document = document,
): void {
  if (!response.body) {
    throw new Error('Không tải được file, vui lòng thử lại');
  }
  saveBlob(response.body, fileNameOf(response.headers.get('Content-Disposition'), fallback), doc);
}
