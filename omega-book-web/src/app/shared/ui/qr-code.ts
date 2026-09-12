import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { create } from 'qrcode';

/** Số ô viền trắng quanh mã (chuẩn QR yêu cầu 4). */
export const QR_QUIET_ZONE = 4;

/** Ma trận ô đen của mã QR; `null` khi nội dung không mã hoá được. */
export interface QrMatrix {
  readonly size: number;
  readonly dark: (x: number, y: number) => boolean;
}

export function qrMatrix(text: string): QrMatrix | null {
  try {
    const modules = create(text, { errorCorrectionLevel: 'M' }).modules;
    return { size: modules.size, dark: (x, y) => modules.get(y, x) === 1 };
  } catch {
    return null;
  }
}

/** Đường SVG của các ô đen (mỗi ô một hình vuông 1×1, đã cộng viền). */
export function qrPath(matrix: QrMatrix): string {
  const parts: string[] = [];
  for (let y = 0; y < matrix.size; y++) {
    for (let x = 0; x < matrix.size; x++) {
      if (matrix.dark(x, y)) {
        parts.push(`M${x + QR_QUIET_ZONE} ${y + QR_QUIET_ZONE}h1v1h-1z`);
      }
    }
  }
  return parts.join('');
}

/**
 * Mã QR vẽ ngay trên trình duyệt (không gửi nội dung ra dịch vụ ngoài): ô đen trên nền trắng có
 * viền 4 ô ở mọi giao diện sáng/tối (màu --ob-qr-dark, --ob-qr-light), như mã in trên giấy.
 */
@Component({
  selector: 'ob-qr-code',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    .ob-qr {
      display: block;
      width: 100%;
      max-width: 16rem;
      aspect-ratio: 1;
      margin-inline: auto;
    }
    .ob-qr-dark {
      fill: var(--ob-qr-dark);
    }
    .ob-qr-light {
      fill: var(--ob-qr-light);
    }
  `,
  template: `
    @if (matrix(); as m) {
      <svg
        role="img"
        [attr.aria-label]="label()"
        [attr.viewBox]="'0 0 ' + (m.size + 8) + ' ' + (m.size + 8)"
        shape-rendering="crispEdges"
        class="ob-qr"
        data-testid="qr-code"
      >
        <rect
          class="ob-qr-light"
          x="0"
          y="0"
          [attr.width]="m.size + 8"
          [attr.height]="m.size + 8"
        />
        <path class="ob-qr-dark" [attr.d]="path()" />
      </svg>
    } @else {
      <p class="ob-danger text-sm" role="alert">
        Không vẽ được mã QR: mở trang thanh toán của cổng trên điện thoại khách
      </p>
    }
  `,
})
export class QrCode {
  readonly text = input.required<string>();
  readonly label = input('Mã QR thanh toán');
  protected readonly matrix = computed(() => qrMatrix(this.text()));
  protected readonly path = computed(() => {
    const m = this.matrix();
    return m ? qrPath(m) : '';
  });
}
