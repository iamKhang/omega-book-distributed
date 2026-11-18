import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { ProductImage } from './product-image';

describe('ProductImage (ảnh sản phẩm)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] }),
  );

  async function render(inputs: Record<string, unknown>) {
    const fixture = TestBed.createComponent(ProductImage);
    for (const [name, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(name, value);
    }
    await fixture.whenStable();
    return fixture;
  }

  it('đặt thẳng địa chỉ ảnh chính của máy chủ vào src (không tải bằng HttpClient)', async () => {
    const fixture = await render({ productId: 'SP21010001', alt: 'Bút bi' });
    const img = (fixture.nativeElement as HTMLElement).querySelector('img')!;
    expect(img.getAttribute('src')).toBe('/api/products/SP21010001/image');
    expect(img.getAttribute('alt')).toBe('Bút bi');
    expect(img.getAttribute('loading')).toBe('lazy');
  });

  it('biết mã ảnh thì dùng địa chỉ của đúng ảnh đó', async () => {
    const fixture = await render({ productId: 'SP21010001', imageId: 'abc-123' });
    const img = (fixture.nativeElement as HTMLElement).querySelector('img')!;
    expect(img.getAttribute('src')).toBe('/api/products/SP21010001/images/abc-123');
  });

  it('sản phẩm không có ảnh thì hiện biểu tượng, không gọi máy chủ', async () => {
    const fixture = await render({
      productId: 'SP21010001',
      hasImage: false,
      fallbackIcon: 'pi-pencil',
    });
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('img')).toBeNull();
    expect(root.querySelector('i.pi-pencil')).not.toBeNull();
  });

  it('tải lỗi thì hiện biểu tượng; đổi ảnh thì thử lại', async () => {
    const fixture = await render({ productId: 'SP21010001', imageId: 'a' });
    const root = fixture.nativeElement as HTMLElement;
    root.querySelector('img')!.dispatchEvent(new Event('error'));
    await fixture.whenStable();
    expect(root.querySelector('img')).toBeNull();
    expect(root.querySelector('i.pi-book')).not.toBeNull();

    fixture.componentRef.setInput('imageId', 'b');
    await fixture.whenStable();
    expect(root.querySelector('img')?.getAttribute('src')).toBe(
      '/api/products/SP21010001/images/b',
    );
  });
});
