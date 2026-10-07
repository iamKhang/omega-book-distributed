import type {
  ClientReleaseAuditAction,
  ClientReleaseDetailDto,
  ClientReleaseStatus,
  SignatureState,
} from '../../../core/api/model';
import type { Tone } from '../../../shared/utils/tone';

/** Số dòng một trang của thẻ "Nhật ký" (ClientReleasesView.HISTORY_PAGE_SIZE). */
export const RELEASE_HISTORY_PAGE_SIZE = 50;

/** Tên nền tảng (ReleasePlatform của omega-book-common). */
export const PLATFORMS: Record<string, string> = {
  win: 'Windows',
  mac: 'macOS (Intel)',
  'mac-aarch64': 'macOS (Apple Silicon)',
  linux: 'Linux',
  'linux-aarch64': 'Linux (ARM)',
};

export function platformName(id: string | null | undefined): string {
  return id ? (PLATFORMS[id] ?? id) : '';
}

/** Ứng dụng của máy đang đăng nhập (ClientReleasesView.appName; bản web thêm "Web"). */
export function appName(app: string | null | undefined): string {
  if (!app) {
    return 'Không rõ (bản cũ)';
  }
  switch (app) {
    case 'fx':
      return 'JavaFX';
    case 'swing':
      return 'Swing (bản cũ)';
    case 'web':
      return 'Web (trình duyệt)';
    default:
      return app;
  }
}

export const RELEASE_STATUSES: Record<
  ClientReleaseStatus,
  { readonly label: string; readonly tone: Tone }
> = {
  DRAFT: { label: 'Bản nháp', tone: 'secondary' },
  PUBLISHED: { label: 'Đã phát hành', tone: 'success' },
  WITHDRAWN: { label: 'Đã thu hồi', tone: 'warn' },
};

export function statusLabel(status: ClientReleaseStatus | undefined): string {
  return status ? RELEASE_STATUSES[status].label : '';
}

export function statusTone(status: ClientReleaseStatus | undefined): Tone {
  return status ? RELEASE_STATUSES[status].tone : 'secondary';
}

export const RELEASE_ACTIONS: Record<ClientReleaseAuditAction, string> = {
  UPLOADED: 'Tải lên',
  PUBLISHED: 'Phát hành',
  WITHDRAWN: 'Thu hồi',
  DELETED: 'Xoá bản nháp',
  MINIMUM_CHANGED: 'Đổi phiên bản tối thiểu',
};

export function signatureText(state: SignatureState | undefined): string {
  return state === 'VERIFIED' ? 'Đúng' : 'Chưa kiểm tra';
}

/** "3.3 MB", "12 KB" (ClientReleasesView.size): số MB một chữ số thập phân, dấu phẩy. */
export function sizeText(bytes: number): string {
  if (bytes >= 1024 * 1024) {
    return (
      new Intl.NumberFormat('vi-VN', { minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(
        bytes / (1024 * 1024),
      ) + ' MB'
    );
  }
  return `${Math.max(1, Math.floor((bytes + 1023) / 1024))} KB`;
}

export function orDash(value: string | null | undefined): string {
  return value === null || value === undefined || value.trim() === '' ? '—' : value;
}

/** Kết quả kiểm tra của máy chủ lúc tải lên (ClientReleasesView.checkText). */
export function checkText(detail: ClientReleaseDetailDto): string {
  const r = detail.release;
  const hashes = `Bản kê hợp lệ, SHA-256 của cả ${r?.fileCount ?? 0} file khớp.`;
  return r?.signature === 'VERIFIED'
    ? `${hashes} Chữ ký đúng với khoá công khai ${detail.publicKeyFingerprint ?? ''}.`
    : `${hashes} Chữ ký chưa được máy chủ kiểm tra (chưa cấu hình khoá công khai): chưa phát hành được bản này.`;
}

/** Dòng khoá công khai trên đầu trang (ClientReleasesView.show). */
export function keyText(overview: {
  publicKeyFingerprint?: string;
  maxBundleBytes: number;
  allowDevClients: boolean;
}): string {
  return overview.publicKeyFingerprint
    ? `Khoá công khai của máy chủ: ${overview.publicKeyFingerprint} · gói tải lên tối đa ${sizeText(overview.maxBundleBytes)}` +
        (overview.allowDevClients ? ' · bản dev được đăng nhập' : '')
    : 'Máy chủ chưa cấu hình khoá công khai (OMEGA_RELEASE_PUBLIC_KEY): tải gói lên được nhưng chưa ' +
        'phát hành được. Đặt khoá công khai rồi khởi động lại máy chủ.';
}

// ---------------------------------------------------------------- phiên bản (ClientVersion)

/** Phiên bản đã đọc: các số và nhãn thử nghiệm; `dev` là bản build từ mã nguồn. */
export interface ClientVersion {
  readonly text: string;
  readonly numbers: readonly number[];
  readonly label: string | null;
  readonly dev: boolean;
}

const RELEASE = /^(\d{1,9})((?:\.\d{1,9}){1,3})(?:-([0-9A-Za-z]+(?:\.[0-9A-Za-z]+)*))?$/;

/** Như ClientVersion.tryParse: `null` khi trống hoặc sai dạng. */
export function parseVersion(text: string | null | undefined): ClientVersion | null {
  const value = (text ?? '').trim();
  if (value.toLowerCase() === 'dev') {
    return devVersion();
  }
  if (value === '' || value.length > 40) {
    return null;
  }
  const match = RELEASE.exec(value);
  if (!match) {
    return null;
  }
  const numbers = [Number(match[1]), ...match[2].substring(1).split('.').map(Number)];
  return { text: value, numbers, label: match[3] ?? null, dev: false };
}

function devVersion(): ClientVersion {
  return { text: 'dev', numbers: [], label: null, dev: true };
}

function compareLabels(a: string, b: string): number {
  const left = a.split('.');
  const right = b.split('.');
  for (let i = 0; i < Math.min(left.length, right.length); i++) {
    const ln = /^\d+$/.test(left[i]);
    const rn = /^\d+$/.test(right[i]);
    let result: number;
    if (ln && rn) {
      const x = BigInt(left[i]);
      const y = BigInt(right[i]);
      result = x === y ? 0 : x < y ? -1 : 1;
    } else if (ln !== rn) {
      result = ln ? -1 : 1;
    } else {
      const x = left[i].toUpperCase();
      const y = right[i].toUpperCase();
      result = x === y ? 0 : x < y ? -1 : 1;
    }
    if (result !== 0) {
      return result;
    }
  }
  return Math.sign(left.length - right.length);
}

/** Thứ tự phiên bản (ClientVersion.compareTo): thiếu số là 0, bản có nhãn đứng trước bản không nhãn. */
export function compareVersions(a: ClientVersion, b: ClientVersion): number {
  if (a.dev || b.dev) {
    return Number(!a.dev) - Number(!b.dev);
  }
  const length = Math.max(a.numbers.length, b.numbers.length);
  for (let i = 0; i < length; i++) {
    const x = a.numbers[i] ?? 0;
    const y = b.numbers[i] ?? 0;
    if (x !== y) {
      return x < y ? -1 : 1;
    }
  }
  if (a.label === null || b.label === null) {
    return Number(a.label === null) - Number(b.label === null);
  }
  return compareLabels(a.label, b.label);
}

/** Kiểm phiên bản tối thiểu trên máy trước khi gửi (ClientReleasesView.minimumError). */
export function minimumError(text: string, latest: string | null | undefined): string | null {
  if (text.trim() === '') {
    return null;
  }
  const version = parseVersion(text);
  if (!version || version.dev) {
    return 'Phiên bản có dạng số.số[.số], ví dụ 2.1.0';
  }
  const newest = parseVersion(latest);
  if (!newest) {
    return 'Chưa có bản nào được phát hành cho nền tảng này';
  }
  if (!newest.dev && compareVersions(version, newest) > 0) {
    return `Không được cao hơn bản mới nhất đã phát hành (${latest})`;
  }
  return null;
}

export function minimumHint(latest: string | null | undefined): string {
  return (
    'Máy quầy cũ hơn số này phải cập nhật trước khi đăng nhập. Để trống: không giới hạn. Không ' +
    `được cao hơn bản mới nhất đã phát hành (${orDash(latest)}).`
  );
}

/** Thông báo sau khi đặt phiên bản tối thiểu. */
export function minimumSaved(platform: string, minimum: string | null | undefined): string {
  return minimum
    ? `Máy quầy ${platform} cần tối thiểu ${minimum}`
    : `Đã bỏ giới hạn phiên bản cho ${platform}`;
}

/** File gói phát hành chọn để tải lên: chỉ nhận .zip, không quá giới hạn của máy chủ. */
export function bundleProblem(file: File, maxBytes: number | null): string | null {
  if (!file.name.toLowerCase().endsWith('.zip')) {
    return 'Gói phát hành là file .zip do lệnh release-bundle tạo';
  }
  if (maxBytes !== null && maxBytes > 0 && file.size > maxBytes) {
    return `Gói lớn quá giới hạn ${sizeText(maxBytes)} của máy chủ`;
  }
  return null;
}
