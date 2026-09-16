import { MAX_PAGE_SIZE, collectPages, localPage, pageInfo, toPage } from './local-page';

describe('localPage', () => {
  const all = Array.from({ length: 120 }, (_, i) => i);

  it('chia trang, trang vượt quá về trang cuối', () => {
    const second = localPage(all, 1, 50);
    expect(second.content[0]).toBe(50);
    expect(second.totalPages).toBe(3);
    expect(localPage(all, 9, 50).page).toBe(2);
    expect(localPage(all, 9, 50).content.length).toBe(20);
    expect(localPage([], 3, 50)).toEqual({
      content: [],
      page: 0,
      size: 50,
      totalElements: 0,
      totalPages: 0,
    });
  });

  it('chữ phân trang như máy quầy', () => {
    expect(pageInfo(localPage(all, 2, 50))).toBe('Hiển thị 101–120 trên 120 · Trang 3/3');
    expect(pageInfo(localPage([], 0, 50))).toBe('Không có dòng nào');
    expect(pageInfo(localPage(Array.from({ length: 1500 }), 0, 50))).toBe(
      'Hiển thị 1–50 trên 1.500 · Trang 1/30',
    );
  });
});

describe('toPage, collectPages', () => {
  it('đọc trang máy chủ và lấy hết các trang', async () => {
    expect(toPage({ content: [1, 2] })).toEqual({
      content: [1, 2],
      page: 0,
      size: 2,
      totalElements: 2,
      totalPages: 1,
    });
    const data = Array.from({ length: 450 }, (_, i) => i);
    const pages: number[] = [];
    const all = await collectPages(async (page) => {
      pages.push(page);
      return localPage(data, page, MAX_PAGE_SIZE);
    });
    expect(all).toEqual(data);
    expect(pages).toEqual([0, 1, 2]);
  });
});
