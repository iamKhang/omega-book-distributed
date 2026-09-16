import { barcodeError, isbnError, normalizeBarcode, normalizeIsbn } from './product-codes';

describe('product-codes (như ProductCodes của máy chủ)', () => {
  it('ISBN-10 đổi sang 13, ISBN-13 đúng số kiểm tra', () => {
    expect(normalizeIsbn('0-306-40615-2')).toBe('9780306406157');
    expect(normalizeIsbn('９７８０３０６４０６１５７')).toBe('9780306406157');
    expect(normalizeIsbn('  ')).toBeNull();
  });

  it('lời nhắn khi sai giống máy chủ', () => {
    expect(isbnError('0306406153')).toBe('ISBN-10 0306406153 sai số kiểm tra');
    expect(isbnError('12345')).toBe('ISBN phải có 10 hoặc 13 chữ số (đang có 5)');
    expect(isbnError('97803064061A')).toBe('ISBN chỉ gồm chữ số (ISBN-10 có thể kết thúc bằng X)');
    expect(isbnError('8934974178637')).toBe(
      'ISBN-13 phải bắt đầu bằng 978 hoặc 979 (mã này là mã vạch, hãy nhập vào ô mã vạch)',
    );
    expect(isbnError('9780306406158')).toBe('ISBN 9780306406158 sai số kiểm tra');
    expect(isbnError('')).toBeNull();
  });

  it('mã vạch 8, 12, 13, 14 chữ số', () => {
    expect(normalizeBarcode('8934974178637')).toBe('8934974178637');
    expect(normalizeBarcode('96385074')).toBe('96385074');
    expect(barcodeError('12a')).toBe('Mã vạch chỉ gồm chữ số');
    expect(barcodeError('123')).toBe('Mã vạch phải có 8, 12, 13 hoặc 14 chữ số (đang có 3)');
    expect(barcodeError('8934974178638')).toBe('Mã vạch 8934974178638 sai số kiểm tra');
  });
});
