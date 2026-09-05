import { ScanBuffer, isProductCode, looksLikeCode } from './scan-buffer';

/** Cùng các trường hợp với ScanBufferTest của máy quầy JavaFX. */
describe('ScanBuffer', () => {
  let buffer: ScanBuffer;

  beforeEach(() => (buffer = new ScanBuffer(50)));

  function scan(text: string, start: number, step: number, inTextInput: boolean): string | null {
    let time = start;
    for (const c of text) {
      buffer.typed(c, time, inTextInput);
      time += step;
    }
    return buffer.enter(time, inTextInput);
  }

  it('nhận mã vạch gõ nhanh', () => {
    expect(scan('8935244812345', 1000, 5, false)).toBe('8935244812345');
    expect(buffer.pending).toBe('');
  });

  it('nhận mã sản phẩm và ISBN-10', () => {
    expect(scan('sp001', 1000, 5, false)).toBe('SP001');
    expect(scan('893524481x', 5000, 5, false)).toBe('893524481X');
  });

  it('gõ chậm không phải lần quét', () => {
    expect(scan('8935244812345', 1000, 200, false)).toBeNull();
  });

  it('Enter đến muộn không gửi chữ số cũ', () => {
    for (const c of '89352448') buffer.typed(c, 1000, false);
    expect(buffer.enter(5000, false)).toBeNull();
  });

  it('ô nhập chữ nhận mọi phím', () => {
    expect(buffer.typed('8', 1000, true)).toBe(false);
    expect(scan('8935244812345', 1000, 5, true)).toBeNull();
    expect(buffer.pending).toBe('');
  });

  it('bỏ qua chuỗi ngắn hoặc lẫn chữ', () => {
    expect(scan('1234', 1000, 5, false)).toBeNull();
    expect(scan('SP', 2000, 5, false)).toBeNull();
    expect(buffer.typed('a', 3000, false)).toBe(false);
    expect(buffer.typed('1', 3001, false)).toBe(true);
    expect(buffer.typed('q', 3002, false)).toBe(false);
    expect(buffer.pending).toBe('');
  });

  it('quá 14 chữ số thì bỏ', () => {
    expect(scan('123456789012345', 1000, 5, false)).toBeNull();
  });

  it('nhận ra mã gõ ở ô tìm', () => {
    expect(looksLikeCode('sp12')).toBe(true);
    expect(looksLikeCode('978-604-1-08888-0')).toBe(true);
    expect(looksLikeCode('893524481X')).toBe(true);
    expect(looksLikeCode('de men')).toBe(false);
    expect(looksLikeCode('1234')).toBe(false);
    expect(isProductCode(' Sp001 ')).toBe(true);
    expect(isProductCode('SPA')).toBe(false);
  });
});
