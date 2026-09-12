import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';

import { CheckoutListener, CheckoutStore, PAYMENT_POLL_MS } from '../data/checkout.store';
import { CheckoutPanel } from './checkout-panel';

const nb = (text: string | null | undefined) => (text ?? '').replace(/\u00a0/g, ' ');

describe('CheckoutPanel', () => {
  let store: InstanceType<typeof CheckoutStore>;
  let listener: { [K in keyof CheckoutListener]: ReturnType<typeof vi.fn> };
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideNoopAnimations(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        CheckoutStore,
        { provide: PAYMENT_POLL_MS, useValue: 60_000 },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    store = TestBed.inject(CheckoutStore);
    listener = { confirm: vi.fn(), paid: vi.fn(), failed: vi.fn(), attemptChanged: vi.fn() };
    store.connect(listener as unknown as CheckoutListener);
  });

  afterEach(() => {
    store.stopTimers();
    TestBed.resetTestingModule();
    document.body.innerHTML = '';
  });

  async function render() {
    const fixture = TestBed.createComponent(CheckoutPanel);
    document.body.appendChild(fixture.nativeElement);
    store.openPanel(135000, 1, ['Khách: Khách lẻ · 2 sản phẩm']);
    await fixture.whenStable();
    const panel = () => document.querySelector<HTMLElement>('[data-testid="checkout-panel"]')!;
    const key = async (init: KeyboardEventInit, target: EventTarget = document.body) => {
      target.dispatchEvent(
        new KeyboardEvent('keydown', { bubbles: true, cancelable: true, ...init }),
      );
      await fixture.whenStable();
    };
    return { fixture, panel, key };
  }

  it('hiện số tiền phải trả, chỉ các hình thức đang bật', async () => {
    store.setProviders([
      { method: 'PAYOS', enabled: true },
      { method: 'MOMO', enabled: false },
    ] as never);
    const { panel } = await render();
    expect(nb(panel().querySelector('[data-testid="checkout-due"]')?.textContent)).toContain(
      '135.000 ₫',
    );
    const methods = [...panel().querySelectorAll('[role="radio"]')].map((b) =>
      b.textContent?.trim(),
    );
    expect(methods.some((t) => t?.startsWith('Tiền mặt'))).toBe(true);
    expect(methods.some((t) => t?.startsWith('Chuyển khoản QR'))).toBe(true);
    expect(methods.some((t) => t?.startsWith('Ví MoMo'))).toBe(false);
  });

  it('Alt+số thêm tờ, Alt+Shift+số bớt tờ, bấm tờ tiền; tiền thối và cách thối', async () => {
    const { panel, key } = await render();
    await key({ code: 'Digit2', key: '2', altKey: true }); // 200.000
    expect(store.given()).toBe(200000);
    await key({ code: 'Digit2', key: '@', altKey: true, shiftKey: true });
    expect(store.given()).toBeNull();
    panel().querySelector<HTMLButtonElement>('[data-testid="note-100000"]')!.click();
    panel().querySelector<HTMLButtonElement>('[data-testid="note-50000"]')!.click();
    await key({});
    expect(nb(panel().querySelector('[data-testid="given-total"]')?.textContent)).toContain(
      '150.000 ₫',
    );
    expect(nb(panel().querySelector('[data-testid="change"]')?.textContent)).toContain('15.000 ₫');
    expect(nb(panel().querySelector('[data-testid="change-notes"]')?.textContent)).toBe(
      'Thối: 1 × 10.000, 1 × 5.000',
    );
  });

  it('Enter trong bảng: thiếu tiền thì báo, đủ thì xác nhận', async () => {
    const { panel, key } = await render();
    await key({ key: 'Enter', code: 'Enter' }, panel());
    expect(panel().querySelector('[data-testid="checkout-problem"]')?.textContent).toContain(
      'Vui lòng nhập số tiền khách đã đưa!',
    );
    expect(listener.confirm).not.toHaveBeenCalled();
    await key({ code: 'Digit2', key: '2', altKey: true });
    await key({ key: 'Enter', code: 'Enter' }, panel());
    expect(listener.confirm).toHaveBeenCalledWith('CASH', 200000);
  });

  it('QR: vẽ mã tại máy, đếm ngược, nút huỷ và xác nhận tay', async () => {
    store.setProviders([{ method: 'PAYOS', enabled: true }] as never);
    const { fixture, panel, key } = await render();
    await key({ code: 'KeyP', key: 'p', altKey: true });
    expect(store.method()).toBe('PAYOS');
    const created = store.create({
      customerId: 'KH000000000',
      items: [{ productId: 'SP21010001', quantity: 1 }],
      paymentMethod: 'PAYOS',
    });
    http.expectOne('/api/payment-attempts').flush({
      attemptId: 'TT0001',
      provider: 'PAYOS',
      status: 'PENDING',
      amount: 135000,
      description: 'OB TT0001',
      qrCode: '00020101021238570010A000000727',
      secondsLeft: 125,
      sandbox: true,
    });
    await created;
    await fixture.whenStable();
    const text = nb(panel().textContent);
    expect(text).toContain('Khách quét mã VietQR bằng ứng dụng ngân hàng bất kì');
    expect(text).toContain('Mã hết hạn sau 02:05');
    expect(text).toContain('Cổng PayOS đang ở môi trường thử');
    expect(panel().querySelector('svg[role="img"]')).not.toBeNull();
    expect(panel().querySelector('[data-testid="gateway-cancel"]')).not.toBeNull();
    // đang chờ khách trả: khoá đổi hình thức
    await key({ code: 'KeyT', key: 't', altKey: true });
    expect(store.method()).toBe('PAYOS');

    await key({ code: 'KeyN', key: 'n', altKey: true });
    expect(store.manualOpen()).toBe(true);
    expect(nb(document.body.textContent)).toContain('Xác nhận đã nhận tiền TT0001');
    expect(document.body.textContent).toContain('Mã quản lí xác nhận');
  });
});
