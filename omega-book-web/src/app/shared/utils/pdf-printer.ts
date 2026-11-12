import { HttpClient, HttpResponse } from '@angular/common/http';
import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { saveResponse } from './files';

/**
 * Tải PDF từ máy chủ rồi in bằng hộp thoại của trình duyệt (kế hoạch mục 6.1): PDF nạp vào một
 * iframe ẩn cùng nguồn (blob:) rồi gọi print(). Không in im lặng; Chrome chạy --kiosk-printing thì
 * in thẳng máy in mặc định.
 */
@Injectable({ providedIn: 'root' })
export class PdfPrinter {
  private readonly http = inject(HttpClient);
  private readonly document = inject(DOCUMENT);

  /** GET (hoặc POST có thân) một PDF của API. */
  fetch(url: string, body?: unknown): Promise<HttpResponse<Blob>> {
    const request =
      body === undefined
        ? this.http.get(url, { observe: 'response', responseType: 'blob' })
        : this.http.post(url, body, { observe: 'response', responseType: 'blob' });
    return firstValueFrom(request);
  }

  async download(url: string, fallbackName: string, body?: unknown): Promise<void> {
    saveResponse(await this.fetch(url, body), fallbackName, this.document);
  }

  async print(url: string, body?: unknown): Promise<void> {
    const response = await this.fetch(url, body);
    if (!response.body) {
      throw new Error('Không tải được bản in, vui lòng thử lại');
    }
    await this.printBlob(response.body);
  }

  /** In một Blob PDF qua iframe ẩn; iframe và URL được dọn sau khi in xong. */
  printBlob(pdf: Blob): Promise<void> {
    const url = URL.createObjectURL(pdf.type ? pdf : new Blob([pdf], { type: 'application/pdf' }));
    const frame = this.document.createElement('iframe');
    frame.setAttribute('aria-hidden', 'true');
    frame.setAttribute('data-ob-print', '');
    frame.style.cssText =
      'position:fixed;right:0;bottom:0;width:0;height:0;border:0;visibility:hidden';
    return new Promise<void>((resolve, reject) => {
      const cleanup = () => {
        setTimeout(() => {
          frame.remove();
          URL.revokeObjectURL(url);
        }, 60_000);
      };
      frame.onload = () => {
        try {
          const view = frame.contentWindow;
          if (!view) {
            throw new Error('Trình duyệt không mở được khung in');
          }
          // print() cần khung in có tiêu điểm; in xong trả tiêu điểm về chỗ cũ để phím tắt, máy
          // quét của trang vẫn chạy (phím gõ trong khung in không tới trang).
          const previous = this.document.activeElement as HTMLElement | null;
          view.focus();
          view.print();
          this.document.defaultView?.focus();
          if (previous && previous !== frame && typeof previous.focus === 'function') {
            previous.focus();
          } else {
            frame.blur();
          }
          resolve();
        } catch (error) {
          reject(error instanceof Error ? error : new Error(String(error)));
        } finally {
          cleanup();
        }
      };
      frame.src = url;
      this.document.body.appendChild(frame);
    });
  }
}
