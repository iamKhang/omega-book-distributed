import { Page, localPage } from './local-page';
import { ListQuery, PagedList } from './paged-list';

interface Filters {
  kind: string | null;
}

describe('PagedList', () => {
  const data = Array.from({ length: 120 }, (_, i) => `SP${i}`);
  let calls: { query: ListQuery<Filters>; page: number }[];
  let loader: (q: ListQuery<Filters>, page: number, size: number) => Promise<Page<string>>;

  beforeEach(() => {
    vi.useFakeTimers();
    calls = [];
    loader = async (query, page, size) => {
      calls.push({ query, page });
      const list = query.text ? data.filter((d) => d.includes(query.text!)) : data;
      return localPage(list, page, size);
    };
  });

  afterEach(() => vi.useRealTimers());

  it('gõ chữ thì chờ rồi tìm, Enter tìm ngay', async () => {
    const list = new PagedList<string, Filters>(loader, { kind: null });
    list.setText('SP1');
    list.setText('SP11');
    expect(calls).toHaveLength(0);
    await vi.advanceTimersByTimeAsync(400);
    expect(calls).toHaveLength(1);
    expect(calls[0].query.text).toBe('SP11');
    expect(list.items()).toEqual([
      'SP11',
      'SP110',
      'SP111',
      'SP112',
      'SP113',
      'SP114',
      'SP115',
      'SP116',
      'SP117',
      'SP118',
      'SP119',
    ]);
    expect(list.filtered()).toBe(true);

    list.text.set('  ');
    await list.searchNow();
    expect(calls.at(-1)!.query.text).toBeNull();
    expect(list.filtered()).toBe(false);
  });

  it('bộ lọc tìm lại từ trang đầu; trang sau dùng truy vấn đã chụp', async () => {
    const list = new PagedList<string, Filters>(loader, { kind: null });
    await list.searchNow();
    await list.next();
    expect(list.result()!.page).toBe(1);
    expect(list.hasPrevious()).toBe(true);
    list.text.set('chưa tìm');
    await list.next();
    expect(calls.at(-1)).toEqual({ query: { text: null, filters: { kind: null } }, page: 2 });
    expect(list.hasNext()).toBe(false);
    await list.setFilters({ kind: 'BOOK' });
    expect(calls.at(-1)!.page).toBe(0);
    expect(list.filtered()).toBe(true);
    await list.reset();
    expect(list.text()).toBe('');
    expect(list.filtered()).toBe(false);
  });

  it('bỏ kết quả về muộn, giữ lỗi để thử lại', async () => {
    let release: (() => void) | null = null;
    const slow = new PagedList<string, Filters>(
      (query, page, size) =>
        query.text === 'cũ'
          ? new Promise((resolve) => (release = () => resolve(localPage(['cũ'], page, size))))
          : Promise.resolve(localPage(['mới'], page, size)),
      { kind: null },
    );
    const first = slow.searchFor('cũ');
    await slow.searchFor('mới');
    release!();
    await first;
    expect(slow.items()).toEqual(['mới']);

    const failing = new PagedList<string, Filters>(() => Promise.reject(new Error('hỏng')), {
      kind: null,
    });
    await failing.searchNow();
    expect(failing.error()).toBe('Không thực hiện được: hỏng');
    expect(failing.loading()).toBe(false);
  });
});
