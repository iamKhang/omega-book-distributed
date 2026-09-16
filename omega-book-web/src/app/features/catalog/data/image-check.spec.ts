import { DEFAULT_LIMITS, dropzoneText, imageProblem, isSupported } from './image-check';

const png = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0]);
const bmp = new Uint8Array([0x42, 0x4d, 0, 0]);

describe('image-check (như ImageCheck)', () => {
  it('nhận JPEG, PNG, GIF theo nội dung', () => {
    expect(isSupported(png)).toBe(true);
    expect(isSupported(new Uint8Array([0xff, 0xd8, 0xff, 0xe0]))).toBe(true);
    expect(isSupported(new TextEncoder().encode('GIF89a...'))).toBe(true);
    expect(isSupported(bmp)).toBe(false);
  });

  it('lí do máy chủ sẽ từ chối', () => {
    const size = { width: 10, height: 10 };
    expect(imageProblem(0, png, size, DEFAULT_LIMITS)).toBe('file rỗng');
    expect(imageProblem(6 * 1024 * 1024, png, size, DEFAULT_LIMITS)).toBe('lớn hơn 5 MB');
    expect(imageProblem(10, bmp, size, DEFAULT_LIMITS)).toBe('không phải ảnh JPEG, PNG hoặc GIF');
    expect(imageProblem(10, png, null, DEFAULT_LIMITS)).toBe('không đọc được nội dung ảnh');
    expect(imageProblem(10, png, { width: 8000, height: 6000 }, DEFAULT_LIMITS)).toBe(
      'ảnh quá lớn (8000 x 6000 điểm ảnh, tối đa 40 triệu điểm ảnh)',
    );
    expect(imageProblem(10, png, size, DEFAULT_LIMITS)).toBeNull();
    expect(dropzoneText({ maxImagesPerProduct: 3, maxImageBytes: 2 * 1024 * 1024 })).toBe(
      'hoặc bấm "Thêm ảnh" · JPEG, PNG, GIF tối đa 2 MB · tối đa 3 ảnh, ảnh đầu là ảnh chính',
    );
  });
});
