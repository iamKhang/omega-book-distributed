/** Một trang của danh sách (giống PageResponse của máy chủ). */
export interface Page<T> {
  readonly content: T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

/**
 * Chia trang một danh sách máy chủ trả về đủ một lần (thương hiệu, nhà cung cấp), như `LocalPage`
 * của máy quầy: trang vượt quá thì trả về trang cuối.
 */
export function localPage<T>(all: readonly T[], page: number, size: number): Page<T> {
  const total = all.length;
  const pages = total === 0 ? 0 : Math.ceil(total / size);
  const current = pages === 0 ? 0 : Math.min(Math.max(0, page), pages - 1);
  const from = Math.min(total, current * size);
  return {
    content: all.slice(from, Math.min(total, from + size)),
    page: current,
    size,
    totalElements: total,
    totalPages: pages,
  };
}

/** "Hiển thị 1–50 trên 120 · Trang 1/3" như thanh phân trang của máy quầy. */
export function pageInfo(
  page: Pick<Page<unknown>, 'page' | 'size' | 'totalElements' | 'totalPages'> & {
    readonly content: readonly unknown[];
  },
): string {
  if (page.totalElements === 0) {
    return 'Không có dòng nào';
  }
  const nf = new Intl.NumberFormat('vi-VN');
  const first = page.page * page.size + 1;
  const last = Math.min(page.totalElements, page.page * page.size + page.content.length);
  return `Hiển thị ${nf.format(first)}–${nf.format(last)} trên ${nf.format(page.totalElements)} · Trang ${page.page + 1}/${page.totalPages}`;
}

/** Trang máy chủ trả về (các trường đều tuỳ chọn theo OpenAPI) thành {@link Page}. */
export function toPage<T>(response: {
  content?: T[];
  page?: number;
  size?: number;
  totalElements?: number;
  totalPages?: number;
}): Page<T> {
  const content = response.content ?? [];
  return {
    content,
    page: response.page ?? 0,
    size: response.size ?? content.length,
    totalElements: response.totalElements ?? content.length,
    totalPages: response.totalPages ?? (content.length > 0 ? 1 : 0),
  };
}

/** Số dòng một trang khi lấy hết (OmegaBookApi.MAX_PAGE_SIZE). */
export const MAX_PAGE_SIZE = 200;

/** Lấy mọi trang (xuất Excel), như OmegaBookApi.collectPages. */
export async function collectPages<T>(load: (page: number) => Promise<Page<T>>): Promise<T[]> {
  const all: T[] = [];
  for (let page = 0; ; page++) {
    const current = await load(page);
    all.push(...current.content);
    if (current.content.length === 0 || page + 1 >= current.totalPages) {
      return all;
    }
  }
}
