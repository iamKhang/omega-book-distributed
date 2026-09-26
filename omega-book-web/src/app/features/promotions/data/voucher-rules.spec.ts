import type { VoucherBatchDto, VoucherCodeDto, VoucherCodeStatus } from '../../../core/api/model';
import { formatMoney } from '../../../shared/pipes/format';
import {
  checkVoucherInput,
  formatVoucher,
  importProblem,
  isPossibleVoucher,
  normalizeVoucher,
  prefixProblem,
  VOUCHER_INPUT_MESSAGES,
  wellFormed,
  withCheckChar,
} from '../../../shared/utils/voucher-codes';
import { batchEditable, batchTone, codeTone, voucherActionTone } from './promo-labels';
import {
  VoucherInput,
  batchDraft,
  batchRequest,
  exampleCode,
  lookupProblem,
  prefixHint,
  quantityProblem,
  rangeProblem,
  validateBatch,
} from './voucher-rules';
import {
  NO_COUNTS,
  countsText,
  previewDetails,
  previewHeadline,
  printable,
  progressText,
  sheetPages,
  validity,
  voucherAudience,
  voucherDiscount,
} from './voucher-text';

const TODAY = '2026-12-15';

function input(prefix: string, discount: string, end: string | null, days: string): VoucherInput {
  return {
    name: 'Tết 2026',
    description: '',
    prefix,
    type: 'PERCENT',
    discount,
    maxDiscount: '30.000',
    minSubtotal: '200.000',
    membersOnly: true,
    minimumRank: 'GOLD',
    combineWithOrderPromotion: true,
    excludeDiscountedItems: false,
    customerBound: false,
    start: TODAY,
    end,
    validDays: days,
    allStores: false,
    storeIds: ['CH01'],
  };
}

function plain(patch: Partial<VoucherInput>): VoucherInput {
  return {
    name: 'A',
    description: '',
    prefix: '',
    type: 'PRICE',
    discount: '1',
    maxDiscount: '',
    minSubtotal: '',
    membersOnly: false,
    minimumRank: null,
    combineWithOrderPromotion: false,
    excludeDiscountedItems: false,
    customerBound: false,
    start: TODAY,
    end: null,
    validDays: '',
    allStores: true,
    storeIds: [],
    ...patch,
  };
}

function batch(validDays: number | undefined, end: string | undefined): VoucherBatchDto {
  return {
    batchId: 'DV01',
    name: 'Tết',
    prefix: 'TET26',
    discountType: 'PRICE',
    discount: 50000,
    minSubtotal: 0,
    membersOnly: false,
    combineWithOrderPromotion: false,
    excludeDiscountedItems: false,
    customerBound: false,
    startDate: '2026-12-05',
    endDate: end,
    validDays,
  };
}

function code(id: number, status: VoucherCodeStatus): VoucherCodeDto {
  return { codeId: id, code: 'TET26-AAAA-' + id, masked: false, source: 'GENERATED', status };
}

describe('VoucherCodes (phần hiển thị, nhập mã, tiền tố)', () => {
  it('định dạng mã như VoucherCodes.format', () => {
    const generated = withCheckChar('TET26K7QM8XPA');
    expect(formatVoucher(generated.toLowerCase())).toBe(
      'TET26-K7QM-8XPA-' + generated[generated.length - 1],
    );
    const noPrefix = withCheckChar('K7QM8XPA');
    expect(formatVoucher(noPrefix)).toBe('K7QM-8XPA-' + noPrefix[8]);
    expect(formatVoucher('abcdefgh12')).toBe('ABCD-EFGH-12');
    expect(formatVoucher('SALE')).toBe('SALE');
  });

  it('lỗi nhập mã đối tác và tiền tố', () => {
    expect(importProblem('')).toBe('Mã trống');
    expect(importProblem('giảm giá')).toBe('Mã chỉ được gồm chữ A-Z và số 0-9');
    expect(importProblem('AB')).toBe('Mã phải dài từ 4 đến 20 kí tự');
    expect(importProblem('SP123')).toBe(
      'Mã không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm)',
    );
    expect(importProblem('sale-50')).toBeNull();
    expect(prefixProblem('TOOLONG')).toBe('Tiền tố tối đa 6 kí tự');
    expect(prefixProblem('OOO')).toBe('Tiền tố chỉ gồm chữ số 2-9 và chữ cái trừ I, L, O');
    expect(prefixProblem('SP2')).toBe(
      'Tiền tố không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm)',
    );
    expect(prefixProblem(' tet26 ')).toBeNull();
    expect(isPossibleVoucher('SALE50')).toBe(true);
    expect(isPossibleVoucher('SP0001')).toBe(false);
  });
});

describe('VoucherRules (như máy quầy)', () => {
  it('đợt mới hợp lệ dựng đúng yêu cầu', () => {
    const value = input(' tet26 ', '10', '2026-12-31', '30');
    expect(validateBatch(value, null, null, false, TODAY)).toEqual({});
    const r = batchRequest(value, null, null, false, []);
    expect(r.prefix).toBe('TET26');
    expect(r.discount).toBe(10);
    expect(r.maxDiscount).toBe(30000);
    expect(r.minSubtotal).toBe(200000);
    expect(r.minimumRank).toBe('GOLD');
    expect(r.validDays).toBe(30);
    expect(r.storeIds).toEqual(['CH01']);
    const empty = batchRequest(input('', '10', '2026-12-31', ''), null, null, false, []);
    expect(empty.prefix).toBeUndefined();
    expect(empty.validDays).toBeUndefined();
  });

  it('lỗi theo tên trường của máy chủ', () => {
    const errors = validateBatch(
      plain({
        name: ' ',
        prefix: 'SP1',
        type: 'PERCENT',
        discount: '150',
        maxDiscount: '0',
        minSubtotal: '-1',
        validDays: '0',
        allStores: false,
      }),
      null,
      null,
      false,
      TODAY,
    );
    expect(errors['name']).toBe('Vui lòng nhập tên đợt phát hành');
    expect(errors['prefix']).toBe(prefixProblem('SP1'));
    expect(errors['discount']).toBe('Mức giảm theo % không được lớn hơn 100');
    expect(errors['maxDiscount']).toBe('Giảm tối đa phải là số tiền lớn hơn 0');
    expect(errors['minSubtotal']).toBe('Đơn tối thiểu phải là số tiền không âm');
    expect(errors['validDays']).toBe('Số ngày dùng phải là số nguyên từ 1 đến 3650');
    expect(errors['storeIds']).toBe('Hãy chọn ít nhất một cửa hàng');

    expect(validateBatch(input('', '10', null, ''), null, null, false, TODAY)['endDate']).toBe(
      'Hãy chọn ngày kết thúc của đợt hoặc nhập số ngày dùng của mã',
    );
    expect(
      validateBatch(input('', '10', '2026-12-14', ''), null, null, false, TODAY)['endDate'],
    ).toBe('Ngày kết thúc phải từ ngày bắt đầu trở đi');
    expect(
      validateBatch(plain({ start: '2026-12-10', end: '2026-12-14' }), null, null, false, TODAY)[
        'endDate'
      ],
    ).toBe('Ngày kết thúc không được trước hôm nay');
    expect(validateBatch(input('', '10', null, '30'), null, null, false, TODAY)).toEqual({});
    expect(
      validateBatch(input('I0', '10', null, '30'), null, null, true, TODAY)['prefix'],
    ).toBeUndefined();
  });

  it('đợt đã kích hoạt chỉ đổi tên, mô tả, ngày kết thúc', () => {
    const old = batch(undefined, '2026-12-14');
    const value = plain({
      name: 'Tết mới',
      description: 'Mô tả',
      prefix: 'XYZ',
      type: 'PERCENT',
      discount: '99',
      membersOnly: true,
      minimumRank: 'DIAMOND',
      end: '2026-12-14',
      allStores: false,
    });
    expect(validateBatch(value, old, 'ACTIVE', true, TODAY)).toEqual({});
    const r = batchRequest(value, old, 'ACTIVE', true, ['CH01']);
    expect(r.name).toBe('Tết mới');
    expect(r.description).toBe('Mô tả');
    expect(r.prefix).toBe('TET26');
    expect(r.discountType).toBe('PRICE');
    expect(r.discount).toBe(50000);
    expect(r.membersOnly).toBe(false);
    expect(r.storeIds).toEqual(['CH01']);
    expect(r.endDate).toBe('2026-12-14');

    expect(validateBatch(plain({}), old, 'ACTIVE', true, TODAY)['endDate']).toBe(
      'Đợt không có số ngày dùng nên phải có ngày kết thúc',
    );
    expect(validateBatch(plain({ end: '2026-12-13' }), old, 'ACTIVE', true, TODAY)['endDate']).toBe(
      'Ngày kết thúc mới không được trước hôm nay',
    );
    expect(batchEditable('ENDED')).toBe(true);
    expect(batchEditable('STOPPED')).toBe(false);
  });

  it('gợi ý tiền tố có mã mẫu', () => {
    expect(prefixHint('tet26').startsWith('Ví dụ mã: TET2')).toBe(true);
    const example = exampleCode('TET26');
    expect(wellFormed(normalizeVoucher(example))).toBe(true);
    expect(prefixHint('OOO')).toBe(prefixProblem('OOO'));
  });

  it('câu xem trước', () => {
    const draft = batchDraft(input('TET26', '10', '2026-12-31', '30'));
    expect(previewHeadline(draft, false, ['A', 'B'])).toBe(
      `Mỗi mã giảm 10% (tối đa ${formatMoney(30000)}) cho đơn từ ${formatMoney(200000)} tại 2 cửa hàng`,
    );
    expect(previewHeadline(batch(undefined, TODAY), true, [])).toBe(
      `Mỗi mã giảm ${formatMoney(50000)} cho mọi đơn trên toàn chuỗi`,
    );
    expect(previewHeadline(batchDraft(input('', '', null, '')), true, [])).toBe(
      'Nhập mức giảm để xem trước đợt voucher',
    );
    const lines = previewDetails(draft);
    expect(lines[0]).toBe('Thành viên từ hạng Vàng');
    expect(lines[1].startsWith('Hạn dùng: Từ 15/12/2026 đến 31/12/2026; 30 ngày')).toBe(true);
    expect(previewDetails(batchDraft(plain({ start: null })))[1]).toBe(
      'Chọn ngày kết thúc hoặc số ngày dùng của mã',
    );
    expect(voucherDiscount(draft)).toBe(`10%, tối đa ${formatMoney(30000)}`);
    expect(voucherAudience({ ...draft, customerBound: true })).toBe(
      'Thành viên từ hạng Vàng, mã gắn tên khách',
    );
    expect(validity({ ...batch(30, undefined), startDate: undefined })).toBe(
      '30 ngày kể từ ngày phát hành',
    );
  });

  it('tiến độ mã', () => {
    const counts = { total: 500, unissued: 300, issued: 150, used: 30, expired: 15, cancelled: 5 };
    expect(progressText(counts)).toBe('500 mã · 300 chưa phát hành · 30 đã dùng · 5 đã huỷ');
    expect(progressText(NO_COUNTS)).toBe('Chưa có mã');
    expect(countsText(counts)).toBe(
      '500 mã: 300 chưa phát hành, 150 đã phát hành, 30 đã dùng, 15 hết hạn, 5 đã huỷ',
    );
  });

  it('số mã cần sinh, khoảng mã, chuỗi tra mã', () => {
    expect(quantityProblem('1.000')).toBeNull();
    expect(quantityProblem('nhiều')).toBe('Số mã phải là số nguyên');
    expect(quantityProblem('10001')).toBe('Mỗi lần sinh từ 1 đến 10.000 mã');
    expect(quantityProblem('0')).toBe('Mỗi lần sinh từ 1 đến 10.000 mã');
    expect(rangeProblem('TET26-****', 'TET26-AAAA')).toBe(
      'Nhập đầy đủ mã đầu và mã cuối của khoảng (mã in trên phiếu)',
    );
    expect(rangeProblem('A', 'B')).toBeNull();
    expect(lookupProblem(' ')).toBe('Nhập mã voucher cần tra');
    expect(lookupProblem('SP0001')).toBe(VOUCHER_INPUT_MESSAGES[checkVoucherInput('SP0001')]);
    expect(lookupProblem(exampleCode('TET26'))).toBeNull();
  });

  it('mã để in, số trang, màu', () => {
    const all = [code(1, 'NEW'), code(2, 'ISSUED'), code(3, 'USED'), code(4, 'CANCELLED')];
    expect(printable(all, new Set()).map((c) => c.codeId)).toEqual([1, 2]);
    expect(printable(all, new Set([2, 3])).map((c) => c.codeId)).toEqual([2]);
    expect(sheetPages(2)).toBe(1);
    expect(sheetPages(9)).toBe(2);
    expect(batchTone('ACTIVE')).toBe('success');
    expect(codeTone('CANCELLED')).toBe('danger');
    expect(voucherActionTone('GENERATED')).toBeUndefined();
  });
});
