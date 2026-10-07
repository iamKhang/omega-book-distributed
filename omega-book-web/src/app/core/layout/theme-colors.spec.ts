import {
  DEFAULT_COLORS,
  NO_OVERRIDES,
  PRESETS,
  contrast,
  contrastWarnings,
  cssVariables,
  parseOverrides,
  sameOverrides,
  withColor,
} from './theme-colors';

describe('theme-colors (trang Giao diện)', () => {
  it('màu mặc định, các mẫu có sẵn đều đạt tương phản WCAG AA như máy quầy', () => {
    expect(contrastWarnings(NO_OVERRIDES, 'light')).toEqual([]);
    expect(contrastWarnings(NO_OVERRIDES, 'dark')).toEqual([]);
    for (const preset of PRESETS) {
      expect(contrastWarnings(preset.colors, preset.mode ?? 'light')).toEqual([]);
      expect(contrastWarnings(preset.colors, 'dark')).toEqual([]);
    }
    expect(contrast('#000000', '#ffffff')).toBeCloseTo(21, 5);
  });

  it('báo cặp không đạt theo đúng câu của máy quầy', () => {
    const grey = withColor(NO_OVERRIDES, 'light', 'text-secondary', '#bbbbbb');
    expect(contrastWarnings(grey, 'light')[0]).toMatch(
      /^Chữ phụ trên nền ứng dụng: tương phản \d,\d:1, cần tối thiểu 4,5:1$/,
    );
  });

  it('màu trùng mặc định thì bỏ; đọc file lưu bỏ khoá lạ, màu sai', () => {
    const same = withColor(
      NO_OVERRIDES,
      'light',
      'accent',
      DEFAULT_COLORS.light.accent.toUpperCase(),
    );
    expect(sameOverrides(same, NO_OVERRIDES)).toBe(true);
    const parsed = parseOverrides(
      JSON.stringify({ light: { accent: '#C2410C', nope: '#000000', surface: 'red' }, dark: 5 }),
    );
    expect(parsed).toEqual({ light: { accent: '#c2410c' }, dark: {} });
    expect(parseOverrides('{')).toEqual(NO_OVERRIDES);
  });

  it('màu nhấn tự chọn đổi cả biến của PrimeNG', () => {
    const warm = PRESETS.find((p) => p.key === 'WARM')!.colors;
    const vars = cssVariables(warm, 'light');
    expect(vars['--ob-accent']).toBe('#c2410c');
    expect(vars['--p-primary-color']).toBe('#c2410c');
    expect(vars['--p-primary-contrast-color']).toBe('#ffffff');
    expect(vars['--p-content-background']).toBe('#fffdf9');
    expect(cssVariables(NO_OVERRIDES, 'dark')).toEqual({});
  });
});
