import { formatMoney } from '../../../shared/pipes/format';
import {
  PromotionInput,
  percent,
  promotionDraft,
  promotionRequest,
  validatePromotion,
} from './promotion-rules';
import { promotionEditable, promotionFullyEditable, promotionTone } from './promo-labels';
import {
  PromotionDraft,
  activateMessage,
  conditions,
  details,
  discountText,
  headline,
  period,
  timing,
  warningText,
  where,
  audience,
} from './promotion-text';

const START = '2026-12-20';

function order(discount: string, max: string, min: string): PromotionInput {
  return {
    kind: 'ORDER',
    name: 'Giáng sinh',
    description: ' ',
    type: 'PERCENT',
    discount,
    maxDiscount: max,
    minSubtotal: min,
    membersOnly: true,
    minimumRank: 'SILVER',
    excludeDiscountedItems: true,
    allowReturns: true,
    start: START,
    end: '2026-12-25',
    allStores: false,
    storeIds: ['CH01'],
    productIds: ['SP01'],
  };
}

function draft(patch: Partial<PromotionDraft>): PromotionDraft {
  return {
    kind: 'ORDER',
    type: 'PERCENT',
    discount: 10,
    maxDiscount: null,
    minSubtotal: 0,
    membersOnly: false,
    minimumRank: null,
    excludeDiscountedItems: false,
    allowReturns: false,
    start: START,
    end: '2026-12-31',
    allStores: true,
    storeNames: [],
    products: 0,
    ...patch,
  };
}

describe('PromotionRules (như máy quầy)', () => {
  it('khuyến mãi hoá đơn hợp lệ dựng đúng yêu cầu', () => {
    const input = order('10,5', '50.000', '300.000');
    expect(validatePromotion(input)).toEqual({});
    const r = promotionRequest(input);
    expect(r.name).toBe('Giáng sinh');
    expect(r.description).toBeUndefined();
    expect(r.discount).toBe(10.5);
    expect(r.maxDiscount).toBe(50000);
    expect(r.minSubtotal).toBe(300000);
    expect(r.membersOnly).toBe(true);
    expect(r.minimumRank).toBe('SILVER');
    expect(r.excludeDiscountedItems).toBe(true);
    expect(r.allowReturns).toBe(false);
    expect(r.storeIds).toEqual(['CH01']);
    expect(r.productIds).toEqual([]);
  });

  it('báo lỗi từng trường theo tên trường của máy chủ', () => {
    const errors = validatePromotion({
      ...order('120', '', ''),
      kind: 'PRODUCT',
      name: ' ',
      start: null,
      storeIds: [],
      productIds: [],
    });
    expect(errors['name']).toBe('Vui lòng nhập tên chương trình');
    expect(errors['discount']).toBe('Mức giảm theo % không được lớn hơn 100');
    expect(errors['startedDate']).toBe('Vui lòng chọn ngày bắt đầu');
    expect(errors['storeIds']).toBe('Hãy chọn ít nhất một cửa hàng');
    expect(errors['productIds']).toBe('Hãy thêm sản phẩm cho chương trình');

    const bad = validatePromotion({
      ...order('abc', '0', '-5'),
      end: '2026-12-19',
      allStores: true,
      storeIds: [],
    });
    expect(bad['discount']).toBe('Mức giảm phải là số lớn hơn 0');
    expect(bad['maxDiscount']).toBe('Giảm tối đa phải là số tiền lớn hơn 0');
    expect(bad['minSubtotal']).toBe('Đơn tối thiểu phải là số tiền không âm');
    expect(bad['endedDate']).toBe('Ngày kết thúc phải từ ngày bắt đầu trở đi');
    expect(bad['storeIds']).toBeUndefined();
  });

  it('khuyến mãi sản phẩm bỏ các trường của hoá đơn', () => {
    const input: PromotionInput = {
      ...order('20.000', '999', '999'),
      kind: 'PRODUCT',
      name: 'Sách thiếu nhi',
      description: 'Giảm sách',
      type: 'PRICE',
      minimumRank: 'GOLD',
      end: START,
      allStores: true,
      productIds: ['SP01', 'SP02'],
    };
    expect(validatePromotion(input)).toEqual({});
    const r = promotionRequest(input);
    expect(r.discount).toBe(20000);
    expect(r.maxDiscount).toBeUndefined();
    expect(r.minSubtotal).toBe(0);
    expect(r.membersOnly).toBe(false);
    expect(r.minimumRank).toBeUndefined();
    expect(r.allowReturns).toBe(true);
    expect(r.storeIds).toEqual([]);
    expect(r.productIds).toEqual(['SP01', 'SP02']);
    expect(r.description).toBe('Giảm sách');
  });

  it('câu xem trước theo những gì đang gõ; trạng thái sửa được', () => {
    expect(headline(promotionDraft(order('', '', ''), ['Omega Quận 1']))).toBe(
      'Nhập mức giảm để xem trước chương trình',
    );
    expect(percent('12.5%')).toBe(12.5);
    expect(percent('mười')).toBeNull();
    expect(promotionEditable('RUNNING')).toBe(true);
    expect(promotionEditable('DRAFT')).toBe(true);
    expect(promotionEditable('ENDED')).toBe(false);
    expect(promotionEditable('STOPPED')).toBe(false);
    expect(promotionFullyEditable('SCHEDULED')).toBe(true);
    expect(promotionFullyEditable('RUNNING')).toBe(false);
  });
});

describe('PromotionText (như máy quầy)', () => {
  it('câu xem trước khuyến mãi hoá đơn', () => {
    expect(
      headline(
        draft({
          maxDiscount: 50000,
          minSubtotal: 300000,
          allStores: false,
          storeNames: ['A', 'B'],
        }),
      ),
    ).toBe(
      `Giảm 10% tối đa ${formatMoney(50000)} cho đơn từ ${formatMoney(300000)} tại 2 cửa hàng`,
    );
    expect(headline(draft({ type: 'PRICE', discount: 20000 }))).toBe(
      `Giảm ${formatMoney(20000)} cho mọi đơn hàng trên toàn chuỗi`,
    );
    expect(
      headline(draft({ discount: 12.5, allStores: false, storeNames: ['Omega Quận 1'] })),
    ).toBe('Giảm 12,5% cho mọi đơn hàng tại Omega Quận 1');
    expect(headline(draft({ discount: 5, allStores: false }))).toBe(
      'Giảm 5% cho mọi đơn hàng (chưa chọn cửa hàng)',
    );
    const lines = details(
      draft({ start: null, membersOnly: true, minimumRank: 'GOLD', excludeDiscountedItems: true }),
    );
    expect(lines[0]).toBe('Chọn ngày bắt đầu và ngày kết thúc');
    expect(lines[1]).toBe('Dành cho thành viên từ hạng vàng');
    expect(lines[2].startsWith('Hàng đang giảm giá không tính')).toBe(true);
  });

  it('câu xem trước khuyến mãi sản phẩm', () => {
    const fixed = draft({
      kind: 'PRODUCT',
      type: 'FIXED_PRICE',
      discount: 49000,
      products: 4,
      allowReturns: true,
    });
    expect(headline(fixed)).toBe(`Đồng giá ${formatMoney(49000)} cho 4 sản phẩm trên toàn chuỗi`);
    const lines = details(fixed);
    expect(lines[0]).toBe('Từ 20/12/2026 đến hết 31/12/2026 (12 ngày)');
    expect(lines).toContain('Sản phẩm có giá bán thấp hơn mức đồng giá giữ giá cũ');
    expect(lines).toContain('Hàng mua theo chương trình được đổi trả như thường');
    expect(headline(draft({ kind: 'PRODUCT', allStores: false, storeNames: ['A', 'B'] }))).toBe(
      'Giảm 10% giá bán cho các sản phẩm được chọn tại 2 cửa hàng',
    );
    expect(headline(draft({ kind: 'PRODUCT', products: 1 }))).toBe(
      'Giảm 10% giá bán cho 1 sản phẩm trên toàn chuỗi',
    );
  });

  it('mức giảm, thời gian, nơi áp dụng, đối tượng, màu', () => {
    expect(discountText('PERCENT', 10)).toBe('10%');
    expect(discountText('FIXED_PRICE', 49000)).toBe('Đồng giá ' + formatMoney(49000));
    expect(period(START, '2026-12-31')).toBe('20/12/2026 – 31/12/2026');
    expect(where(true, ['A'])).toBe('Toàn chuỗi');
    expect(where(false, ['A', 'B'])).toBe('A, B');
    expect(audience(true, 'NOTHING')).toBe('Thành viên');
    expect(promotionTone('RUNNING')).toBe('success');
    expect(promotionTone('STOPPED')).toBe('danger');
    expect(promotionTone('SCHEDULED')).toBe('info');
    expect(
      conditions({
        allStores: true,
        productCount: 0,
        promotion: {
          kind: 'ORDER',
          discount: 10,
          minSubtotal: 200000,
          maxDiscount: 30000,
          membersOnly: true,
          minimumRank: 'SILVER',
          allowReturns: false,
          excludeDiscountedItems: false,
        },
      }),
    ).toBe(`Đơn từ ${formatMoney(200000)} · tối đa ${formatMoney(30000)} · thành viên từ hạng bạc`);
  });

  it('nhãn thời gian còn lại', () => {
    const end = '2026-12-31';
    expect(timing('SCHEDULED', START, end, '2026-12-15')).toBe('Bắt đầu sau 5 ngày');
    expect(timing('SCHEDULED', START, end, '2026-12-19')).toBe('Bắt đầu ngày mai');
    expect(timing('RUNNING', START, end, end)).toBe('Kết thúc hôm nay');
    expect(timing('RUNNING', START, end, '2026-12-30')).toBe('Còn 2 ngày, tính cả hôm nay');
    expect(timing('ENDED', START, end, '2027-01-03')).toBe('Đã kết thúc 3 ngày trước');
    expect(timing('STOPPED', START, end, START)).toBe('Đã dừng');
  });

  it('cảnh báo và câu hỏi kích hoạt', () => {
    const warning = {
      type: 'BELOW_COST',
      productId: 'SP1',
      productName: 'Sách A',
      message: 'Giá dưới vốn',
    };
    expect(warningText(warning)).toBe('Dưới giá vốn · SP1 Sách A: Giá dưới vốn');
    expect(warningText({ type: 'OVERLAP', message: 'Trùng KM1' })).toBe(
      'Trùng chương trình: Trùng KM1',
    );
    const message = activateMessage({
      allStores: true,
      promotion: {
        name: 'Tết',
        startedDate: START,
        endedDate: '2026-12-31',
        discount: 1,
        minSubtotal: 0,
        membersOnly: false,
        allowReturns: false,
        excludeDiscountedItems: false,
      },
      warnings: Array.from({ length: 10 }, () => warning),
    });
    expect(
      message.startsWith(
        'Kích hoạt chương trình "Tết"? Chương trình áp dụng từ 20/12/2026 – 31/12/2026.',
      ),
    ).toBe(true);
    expect(message).toContain('Lưu ý:');
    expect(message).toContain('... và 2 cảnh báo khác');
    expect(message.split('\n- ').length).toBe(9);
  });
});
