import { Notifier } from '../../core/errors/notifier';
import { DocumentDetail } from './document-detail';

interface Doc {
  readonly id: string;
  readonly status: string;
}

describe('DocumentDetail', () => {
  const notifier = { success: vi.fn(), error: vi.fn() } as unknown as Notifier;
  const list = {
    reload: vi.fn(() => Promise.resolve()),
    searchNow: vi.fn(() => Promise.resolve()),
  };

  beforeEach(() => vi.clearAllMocks());

  it('bỏ kết quả về muộn của chứng từ mở trước', async () => {
    const pending: Record<string, (doc: Doc) => void> = {};
    const detail = new DocumentDetail<Doc>(
      (id) => new Promise((resolve) => (pending[id] = resolve)),
      (d) => d.id,
      list,
      notifier,
    );
    const first = detail.show('A');
    const second = detail.show('B');
    pending['B']({ id: 'B', status: 'x' });
    pending['A']({ id: 'A', status: 'x' });
    await Promise.all([first, second]);
    expect(detail.selectedId()).toBe('B');
    expect(detail.selected()?.id).toBe('B');
    expect(detail.open()).toBe(true);
  });

  it('thao tác: thành công thì báo, hiện bản mới, tải lại danh sách; lỗi thì báo và đọc lại', async () => {
    let fetched: Doc = { id: 'A', status: 'OPEN' };
    const detail = new DocumentDetail<Doc>(
      () => Promise.resolve(fetched),
      (d) => d.id,
      list,
      notifier,
    );
    await detail.show('A');
    await detail.act('A', () => Promise.resolve({ id: 'A', status: 'DONE' }), 'Xong', 'Không được');
    expect(detail.selected()?.status).toBe('DONE');
    expect(notifier.success).toHaveBeenCalledWith('Xong');
    expect(list.reload).toHaveBeenCalled();

    fetched = { id: 'A', status: 'CANCELLED' };
    await detail.act('A', () => Promise.reject(new Error('hỏng')), 'Xong', 'Không được');
    await new Promise((r) => setTimeout(r, 0));
    expect(notifier.error).toHaveBeenCalledWith('Không được', 'hỏng');
    expect(detail.selected()?.status).toBe('CANCELLED');
    expect(detail.acting()).toBe(false);
  });

  it('vừa lập: về trang đầu rồi mở chi tiết chứng từ mới', async () => {
    const detail = new DocumentDetail<Doc>(
      () => Promise.reject(),
      (d) => d.id,
      list,
      notifier,
    );
    await detail.created({ id: 'N', status: 'OPEN' });
    expect(list.searchNow).toHaveBeenCalled();
    expect(detail.selectedId()).toBe('N');
    expect(detail.selected()?.id).toBe('N');
  });
});
