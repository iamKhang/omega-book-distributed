import type { VoucherCodeDto, VoucherLookupDto } from '../../../core/api/model';
import { formatMoney } from '../../../shared/pipes/format';
import { lookupEvents } from '../data/voucher-events';
import { codeHint } from './batch-panel';
import { cancelledText, issuedText, prefillRange } from './code-dialogs';
import { NO_EXPORT, NO_MANAGE } from './issue-panel';

const code = (codeId: number, value: string, masked = false) =>
  ({ codeId, code: value, masked, status: 'NEW' }) as VoucherCodeDto;

describe('Voucher: phần nhỏ của chi tiết đợt', () => {
  it('nhắc quyền dưới các nút của thẻ Mã', () => {
    expect(codeHint(true, true)).toBeNull();
    expect(codeHint(true, false)).toBe(
      'Xuất Excel, in phiếu: cần quyền "xem toàn bộ mã voucher, xuất file, in phiếu" ở mọi cửa hàng của đợt',
    );
    expect(codeHint(false, true)).toBe('Sinh, nhập, huỷ mã: ' + NO_MANAGE.toLocaleLowerCase('vi'));
    expect(codeHint(false, false)).toBe(
      NO_MANAGE + '; xuất, in mã: ' + NO_EXPORT.toLocaleLowerCase('vi'),
    );
  });

  it('khoảng mã lấy từ các mã đang chọn, trừ khi mã bị che', () => {
    expect(prefillRange([])).toEqual({ from: '', to: '' });
    expect(prefillRange([code(1, 'TET-AAAA'), code(2, 'TET-BBBB'), code(3, 'TET-CCCC')])).toEqual({
      from: 'TET-AAAA',
      to: 'TET-CCCC',
    });
    expect(prefillRange([code(1, 'TET-****-AB', true)])).toEqual({ from: '', to: '' });
  });

  it('kết quả huỷ, phát hành mã', () => {
    expect(cancelledText({ affected: 3, skipped: 0 } as never)).toBe('Đã huỷ 3 mã');
    expect(cancelledText({ affected: 3, skipped: 1 } as never)).toBe(
      'Đã huỷ 3 mã (bỏ qua 1 mã đã dùng hoặc đã huỷ)',
    );
    expect(issuedText({ affected: 5, skipped: 2 } as never)).toBe(
      'Đã phát hành 5 mã (bỏ qua 2 mã không còn chưa phát hành)',
    );
  });

  it('dòng thời gian của mã: phát hành, dùng, khôi phục; mới nhất trước', () => {
    const found: VoucherLookupDto = {
      history: [
        { action: 'ISSUED', at: '2026-12-01T09:00:00', employeeName: 'Quản lí', storeId: 'ST001' },
      ],
      redemptions: [
        {
          discount: 5000,
          orderId: 'HD001',
          usedAt: '2026-12-02T10:00:00',
          storeName: 'OmegaBook Nguyễn Văn Bảo',
          employeeName: 'Thu ngân',
          reversedAt: '2026-12-03T11:00:00',
          returnOrderId: 'TH001',
        },
      ],
    } as VoucherLookupDto;
    const events = lookupEvents(found);
    expect(events.map((e) => e.label)).toEqual([
      'Khôi phục mã',
      'Dùng ở hoá đơn HD001',
      expect.any(String),
    ]);
    expect(events[0].detail).toBe('Trả hàng ở đơn TH001');
    expect(events[1].detail).toBe('Giảm ' + formatMoney(5000));
    expect(events[1].meta).toBe('02/12/2026 10:00 · OmegaBook Nguyễn Văn Bảo · Thu ngân');
    expect(events[2].meta).toBe('01/12/2026 09:00 · Quản lí · ST001');
  });
});
