/** Token lưu trong sessionStorage: mất khi đóng tab, không dùng localStorage (kế hoạch mục 5). */
export interface StoredToken {
  readonly accessToken: string;
  /** Hết hạn (ISO, giờ máy chủ không múi giờ hoặc có múi giờ). */
  readonly expiresAt: string | null;
  readonly shiftId: string | null;
}

const KEY = 'omega.auth';

function storage(): Storage | null {
  try {
    return typeof sessionStorage === 'undefined' ? null : sessionStorage;
  } catch {
    return null; // trình duyệt chặn lưu trữ
  }
}

export function readToken(now: Date = new Date()): StoredToken | null {
  const raw = storage()?.getItem(KEY);
  if (!raw) {
    return null;
  }
  try {
    const value = JSON.parse(raw) as Partial<StoredToken>;
    if (typeof value.accessToken !== 'string' || value.accessToken.length === 0) {
      clearToken();
      return null;
    }
    const token: StoredToken = {
      accessToken: value.accessToken,
      expiresAt: typeof value.expiresAt === 'string' ? value.expiresAt : null,
      shiftId: typeof value.shiftId === 'string' ? value.shiftId : null,
    };
    if (isExpired(token, now)) {
      clearToken();
      return null;
    }
    return token;
  } catch {
    clearToken();
    return null;
  }
}

export function writeToken(token: StoredToken): void {
  storage()?.setItem(KEY, JSON.stringify(token));
}

export function clearToken(): void {
  storage()?.removeItem(KEY);
}

/**
 * Token đã hết hạn theo đồng hồ máy này. Không biết hạn thì coi là còn (máy chủ sẽ trả 401). Giờ
 * máy chủ (LocalDateTime) không có múi giờ: đọc như giờ địa phương, đủ cho một cửa hàng cùng múi giờ.
 */
export function isExpired(token: StoredToken, now: Date = new Date()): boolean {
  if (!token.expiresAt) {
    return false;
  }
  const expires = Date.parse(token.expiresAt);
  return Number.isFinite(expires) && expires <= now.getTime();
}
