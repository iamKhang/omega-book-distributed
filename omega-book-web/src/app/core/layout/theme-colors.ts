/**
 * Bảng màu của trang "Giao diện" (Token, ThemeColors, ThemePreset của máy quầy JavaFX): màu mặc
 * định của từng chế độ (trùng `styles/theme.css`), màu tự chọn đè lên, mẫu màu có sẵn, kiểm tra
 * tương phản WCAG AA.
 */

export type ThemeMode = 'light' | 'dark';

/** Tên biến CSS là `--ob-<token>`. */
export type ThemeToken =
  | 'app-background'
  | 'surface'
  | 'surface-muted'
  | 'sidebar-background'
  | 'sidebar-text'
  | 'topbar-background'
  | 'text-primary'
  | 'text-secondary'
  | 'border'
  | 'accent'
  | 'accent-text';

export type ThemeColors = Partial<Record<ThemeToken, string>>;

/** Màu tự chọn của cả hai chế độ (lưu trên trình duyệt). */
export interface ThemeOverrides {
  readonly light: ThemeColors;
  readonly dark: ThemeColors;
}

export const NO_OVERRIDES: ThemeOverrides = { light: {}, dark: {} };

export const MODE_NAMES: Record<ThemeMode, string> = { light: 'Sáng', dark: 'Tối' };

/** Màu mặc định: phải trùng các biến --ob-* trong `styles/theme.css`. */
export const DEFAULT_COLORS: Record<ThemeMode, Record<ThemeToken, string>> = {
  light: {
    'app-background': '#f5f6f8',
    surface: '#ffffff',
    'surface-muted': '#f2f4f7',
    'sidebar-background': '#fbfbfc',
    'sidebar-text': '#344054',
    'topbar-background': '#ffffff',
    'text-primary': '#101828',
    'text-secondary': '#475467',
    border: '#e4e7ec',
    accent: '#304b8e',
    'accent-text': '#ffffff',
  },
  dark: {
    'app-background': '#0e1014',
    surface: '#16191f',
    'surface-muted': '#1e2229',
    'sidebar-background': '#111318',
    'sidebar-text': '#c8cdd6',
    'topbar-background': '#111318',
    'text-primary': '#e8eaee',
    'text-secondary': '#a4abb8',
    border: '#2a2f38',
    accent: '#8fa8e3',
    'accent-text': '#0e1630',
  },
};

/** Các màu có ô chọn trên trang (như `Token.editable()` của máy quầy), theo thứ tự hiển thị. */
export const EDITABLE_TOKENS: readonly { readonly token: ThemeToken; readonly label: string }[] = [
  { token: 'app-background', label: 'Nền ứng dụng' },
  { token: 'surface', label: 'Bề mặt (thẻ, bảng, hộp thoại)' },
  { token: 'sidebar-background', label: 'Nền thanh bên' },
  { token: 'sidebar-text', label: 'Chữ thanh bên' },
  { token: 'topbar-background', label: 'Nền thanh trên' },
  { token: 'text-primary', label: 'Chữ chính' },
  { token: 'text-secondary', label: 'Chữ phụ' },
  { token: 'accent', label: 'Màu nhấn' },
];

export interface ThemePreset {
  readonly key: 'DEFAULT' | 'WARM' | 'CALM' | 'DEEP_DARK';
  readonly name: string;
  /** Chọn mẫu thì chuyển sang chế độ này ("Tối sâu" chỉ có màu tối). */
  readonly mode: ThemeMode | null;
  readonly colors: ThemeOverrides;
}

/** Mẫu màu có sẵn (ThemePreset của máy quầy, cùng mã màu). */
export const PRESETS: readonly ThemePreset[] = [
  { key: 'DEFAULT', name: 'Mặc định', mode: null, colors: NO_OVERRIDES },
  {
    key: 'WARM',
    name: 'Ấm',
    mode: null,
    colors: {
      light: {
        'app-background': '#faf6f0',
        surface: '#fffdf9',
        'surface-muted': '#f6f0e6',
        'sidebar-background': '#fff8ef',
        'sidebar-text': '#4a3f33',
        'topbar-background': '#fffdf9',
        'text-primary': '#1f1a14',
        'text-secondary': '#6b5e4e',
        border: '#eadfce',
        accent: '#c2410c',
        'accent-text': '#ffffff',
      },
      dark: {
        'app-background': '#16130f',
        surface: '#201b16',
        'surface-muted': '#2a241d',
        'sidebar-background': '#1a1612',
        'sidebar-text': '#d9cfc2',
        'topbar-background': '#1a1612',
        'text-primary': '#f1ebe3',
        'text-secondary': '#b3a796',
        border: '#3a3128',
        accent: '#fb923c',
        'accent-text': '#1f1207',
      },
    },
  },
  {
    key: 'CALM',
    name: 'Xanh dịu',
    mode: null,
    colors: {
      light: {
        'app-background': '#f1f6f5',
        surface: '#ffffff',
        'surface-muted': '#eaf2f0',
        'sidebar-background': '#ffffff',
        'sidebar-text': '#34504c',
        'topbar-background': '#ffffff',
        'text-primary': '#10201e',
        'text-secondary': '#4f6360',
        border: '#d8e5e2',
        accent: '#0f766e',
        'accent-text': '#ffffff',
      },
      dark: {
        'app-background': '#0e1615',
        surface: '#15201e',
        'surface-muted': '#1c2927',
        'sidebar-background': '#111b1a',
        'sidebar-text': '#c2d6d3',
        'topbar-background': '#111b1a',
        'text-primary': '#e3efed',
        'text-secondary': '#9db5b1',
        border: '#253634',
        accent: '#2dd4bf',
        'accent-text': '#062421',
      },
    },
  },
  {
    key: 'DEEP_DARK',
    name: 'Tối sâu',
    mode: 'dark',
    colors: {
      light: {},
      dark: {
        'app-background': '#07090c',
        surface: '#0f1216',
        'surface-muted': '#161a20',
        'sidebar-background': '#0a0c10',
        'sidebar-text': '#c9ced6',
        'topbar-background': '#0a0c10',
        'text-primary': '#f2f4f7',
        'text-secondary': '#9aa3af',
        border: '#20252c',
        accent: '#a5b4fc',
        'accent-text': '#0b0f2a',
      },
    },
  },
];

const HEX = /^#[0-9a-f]{6}$/;

/** Màu của một token theo chế độ: màu tự chọn, không có thì mặc định. */
export function colorOf(overrides: ThemeOverrides, mode: ThemeMode, token: ThemeToken): string {
  return overrides[mode][token] ?? DEFAULT_COLORS[mode][token];
}

/** Thêm (hoặc bỏ, khi `color` trùng mặc định hoặc `null`) một màu tự chọn. */
export function withColor(
  overrides: ThemeOverrides,
  mode: ThemeMode,
  token: ThemeToken,
  color: string | null,
): ThemeOverrides {
  const next: ThemeColors = { ...overrides[mode] };
  const value = color?.toLowerCase() ?? null;
  if (value === null || value === DEFAULT_COLORS[mode][token] || !HEX.test(value)) {
    delete next[token];
  } else {
    next[token] = value;
  }
  return { ...overrides, [mode]: next };
}

export function sameOverrides(a: ThemeOverrides, b: ThemeOverrides): boolean {
  const same = (x: ThemeColors, y: ThemeColors) =>
    Object.keys(x).length === Object.keys(y).length &&
    Object.entries(x).every(([k, v]) => y[k as ThemeToken] === v);
  return same(a.light, b.light) && same(a.dark, b.dark);
}

/** Đọc bảng màu đã lưu (bỏ qua khoá lạ, màu sai, trùng mặc định). */
export function parseOverrides(text: string | null): ThemeOverrides {
  if (!text) {
    return NO_OVERRIDES;
  }
  try {
    const raw = JSON.parse(text) as Record<string, Record<string, unknown>>;
    let result = NO_OVERRIDES;
    for (const mode of ['light', 'dark'] as const) {
      for (const [token, color] of Object.entries(raw?.[mode] ?? {})) {
        if (token in DEFAULT_COLORS[mode] && typeof color === 'string') {
          result = withColor(result, mode, token as ThemeToken, color);
        }
      }
    }
    return result;
  } catch {
    return NO_OVERRIDES;
  }
}

// ---------------------------------------------------------------- tương phản (Colors của máy quầy)

function channel(hex: string, at: number): number {
  const c = parseInt(hex.substring(at, at + 2), 16) / 255;
  return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
}

export function luminance(hex: string): number {
  return 0.2126 * channel(hex, 1) + 0.7152 * channel(hex, 3) + 0.0722 * channel(hex, 5);
}

/** Tỉ lệ tương phản (1 tới 21). */
export function contrast(foreground: string, background: string): number {
  const a = luminance(foreground);
  const b = luminance(background);
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
}

const AA = 4.5;

/** Các cặp chữ/nền kiểm tra (ThemeColors.CHECKS của máy quầy). */
export const CONTRAST_CHECKS: readonly {
  readonly description: string;
  readonly foreground: ThemeToken;
  readonly background: ThemeToken;
  readonly minimum: number;
}[] = [
  {
    description: 'Chữ chính trên nền ứng dụng',
    foreground: 'text-primary',
    background: 'app-background',
    minimum: AA,
  },
  {
    description: 'Chữ phụ trên nền ứng dụng',
    foreground: 'text-secondary',
    background: 'app-background',
    minimum: AA,
  },
  {
    description: 'Chữ chính trên bề mặt thẻ',
    foreground: 'text-primary',
    background: 'surface',
    minimum: AA,
  },
  {
    description: 'Chữ phụ trên bề mặt thẻ',
    foreground: 'text-secondary',
    background: 'surface',
    minimum: AA,
  },
  {
    description: 'Chữ thanh bên',
    foreground: 'sidebar-text',
    background: 'sidebar-background',
    minimum: AA,
  },
  {
    description: 'Chữ chính trên thanh trên',
    foreground: 'text-primary',
    background: 'topbar-background',
    minimum: AA,
  },
  {
    description: 'Chữ trên nút màu nhấn',
    foreground: 'accent-text',
    background: 'accent',
    minimum: AA,
  },
  {
    description: 'Màu nhấn trên bề mặt thẻ (liên kết, viền ô đang chọn)',
    foreground: 'accent',
    background: 'surface',
    minimum: 3.0,
  },
];

const oneDecimal = (n: number) => n.toFixed(1).replace('.', ',');

/** Các cặp không đạt, mỗi cặp một câu như máy quầy ("…: tương phản 3,2:1, cần tối thiểu 4,5:1"). */
export function contrastWarnings(overrides: ThemeOverrides, mode: ThemeMode): string[] {
  return CONTRAST_CHECKS.flatMap((check) => {
    const ratio = contrast(
      colorOf(overrides, mode, check.foreground),
      colorOf(overrides, mode, check.background),
    );
    return ratio < check.minimum
      ? [
          `${check.description}: tương phản ${oneDecimal(ratio)}:1, cần tối thiểu ${oneDecimal(check.minimum)}:1`,
        ]
      : [];
  });
}

/**
 * Biến CSS đặt lên <html> cho chế độ `mode`: các --ob-* tự chọn và biến của PrimeNG lấy theo
 * cùng màu (như máy quầy đặt các biến -color-* của AtlantaFX) để nút, ô nhập, bảng cũng đổi.
 */
export function cssVariables(overrides: ThemeOverrides, mode: ThemeMode): Record<string, string> {
  const own = overrides[mode];
  const result: Record<string, string> = {};
  for (const [token, color] of Object.entries(own)) {
    result[`--ob-${token}`] = color;
  }
  const c = (token: ThemeToken) => colorOf(overrides, mode, token);
  if (own.accent || own['accent-text']) {
    result['--p-primary-color'] = c('accent');
    result['--p-primary-contrast-color'] = c('accent-text');
    result['--p-primary-hover-color'] =
      `color-mix(in srgb, ${c('accent')} 82%, ${c('text-primary')})`;
    result['--p-primary-active-color'] =
      `color-mix(in srgb, ${c('accent')} 70%, ${c('text-primary')})`;
    result['--p-highlight-background'] = `color-mix(in srgb, ${c('accent')} 14%, ${c('surface')})`;
    result['--p-highlight-color'] = c('text-primary');
    result['--p-focus-ring-color'] = c('accent');
  }
  if (own.surface) {
    result['--p-content-background'] = c('surface');
    result['--p-overlay-modal-background'] = c('surface');
    result['--p-overlay-popover-background'] = c('surface');
    result['--p-overlay-select-background'] = c('surface');
    result['--p-form-field-background'] = c('surface');
  }
  if (own['surface-muted']) {
    result['--p-content-hover-background'] = c('surface-muted');
  }
  if (own['text-primary']) {
    result['--p-text-color'] = c('text-primary');
    result['--p-content-color'] = c('text-primary');
    result['--p-form-field-color'] = c('text-primary');
  }
  if (own['text-secondary']) {
    result['--p-text-muted-color'] = c('text-secondary');
  }
  if (own.border) {
    result['--p-content-border-color'] = c('border');
    result['--p-form-field-border-color'] = c('border');
  }
  return result;
}
