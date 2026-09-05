import { TestBed } from '@angular/core/testing';

import { SCANNER_CLOCK, ScannerService } from './scanner.service';

describe('ScannerService', () => {
  let now = 0;
  let scanner: ScannerService;

  beforeEach(() => {
    now = 1000;
    TestBed.configureTestingModule({
      providers: [{ provide: SCANNER_CLOCK, useValue: () => now }],
    });
    scanner = TestBed.inject(ScannerService);
  });

  function type(text: string, target: EventTarget = document.body, step = 5): KeyboardEvent {
    for (const key of text) {
      target.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
      now += step;
    }
    const enter = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    target.dispatchEvent(enter);
    return enter;
  }

  it('không gom phím khi không có màn hình nghe', () => {
    const codes: string[] = [];
    const enter = type('8935244812345');
    expect(codes).toEqual([]);
    expect(enter.defaultPrevented).toBe(false);
  });

  it('gửi mã quét cho người nghe sau cùng, chặn Enter', () => {
    const first: string[] = [];
    const second: string[] = [];
    scanner.listen((code) => first.push(code));
    const stop = scanner.listen((code) => second.push(code));
    const enter = type('8935244812345');
    expect(second).toEqual(['8935244812345']);
    expect(first).toEqual([]);
    expect(enter.defaultPrevented).toBe(true);
    stop();
    type('SP001');
    expect(first).toEqual(['SP001']);
  });

  it('nhường phím cho ô nhập chữ và bỏ qua gõ chậm', () => {
    const codes: string[] = [];
    scanner.listen((code) => codes.push(code));
    const input = document.createElement('input');
    document.body.appendChild(input);
    const enter = type('8935244812345', input);
    expect(enter.defaultPrevented).toBe(false);
    type('8935244812345', document.body, 400);
    expect(codes).toEqual([]);
    input.remove();
  });
});
