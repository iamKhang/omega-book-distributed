import { definePreset } from '@primeuix/themes';
import Aura from '@primeuix/themes/aura';

/**
 * Chủ đề PrimeNG của Omega Book (hệ thiết kế web: docs/thiet-ke-giao-dien-web.md). Aura với:
 * - thang primary sinh quanh màu nhấn #304B8E (bậc 600); chế độ tối dùng bậc 300 (#8FA8E3);
 * - thang trung tính (surface) hơi ngả xanh, trùng các biến --ob-* trong `styles/theme.css`
 *   (sáng: 0 = bề mặt, 100 = bề mặt phụ, 200 = viền; tối: 900 = bề mặt, 800 = bề mặt phụ,
 *   700 = viền, 950 = nền ứng dụng);
 * - bo góc, đổ bóng, vòng focus, cỡ chữ của nút / ô nhập / bảng / hộp thoại / nhãn trạng thái theo
 *   cùng thang với CSS. Đổi một màu ở đây thì đổi cả `styles/theme.css` và `DEFAULT_COLORS`.
 */
export const OmegaPreset = definePreset(Aura, {
  primitive: {
    borderRadius: { none: '0', xs: '4px', sm: '6px', md: '8px', lg: '10px', xl: '14px' },
  },
  semantic: {
    primary: {
      50: '#f1f4fb',
      100: '#e2e8f6',
      200: '#c9d4ee',
      300: '#8fa8e3',
      400: '#6d88cc',
      500: '#4c69b3',
      600: '#304b8e',
      700: '#283f78',
      800: '#213463',
      900: '#1b2b52',
      950: '#0e1630',
    },
    focusRing: { width: '2px', style: 'solid', color: '{primary.color}', offset: '2px' },
    formField: {
      paddingX: '0.75rem',
      paddingY: '0.5rem',
      borderRadius: '{border.radius.md}',
      focusRing: {
        width: '0',
        style: 'none',
        color: 'transparent',
        offset: '0',
        shadow: '0 0 0 3px color-mix(in srgb, {primary.color}, transparent 75%)',
      },
    },
    list: { option: { padding: '0.45rem 0.65rem', borderRadius: '{border.radius.sm}' } },
    navigation: {
      item: { padding: '0.45rem 0.65rem', borderRadius: '{border.radius.sm}' },
    },
    overlay: {
      select: {
        borderRadius: '{border.radius.lg}',
        shadow: '0 12px 24px -6px rgb(16 24 40 / 0.16), 0 4px 8px -4px rgb(16 24 40 / 0.08)',
      },
      popover: {
        borderRadius: '{border.radius.lg}',
        padding: '0.875rem',
        shadow: '0 12px 24px -6px rgb(16 24 40 / 0.16), 0 4px 8px -4px rgb(16 24 40 / 0.08)',
      },
      modal: {
        borderRadius: '{border.radius.xl}',
        padding: '1.25rem',
        shadow: '0 24px 48px -12px rgb(16 24 40 / 0.28)',
      },
      navigation: {
        shadow: '0 12px 24px -6px rgb(16 24 40 / 0.16), 0 4px 8px -4px rgb(16 24 40 / 0.08)',
      },
    },
    colorScheme: {
      light: {
        primary: {
          color: '{primary.600}',
          contrastColor: '#ffffff',
          hoverColor: '{primary.700}',
          activeColor: '{primary.800}',
        },
        highlight: {
          background: '{primary.50}',
          focusBackground: '{primary.100}',
          color: '{primary.700}',
          focusColor: '{primary.800}',
        },
        surface: {
          0: '#ffffff',
          50: '#f9fafb',
          100: '#f2f4f7',
          200: '#e4e7ec',
          300: '#d0d5dd',
          400: '#98a2b3',
          500: '#667085',
          600: '#475467',
          700: '#344054',
          800: '#1d2939',
          900: '#101828',
          950: '#0c111d',
        },
        text: {
          color: '{surface.900}',
          hoverColor: '{surface.950}',
          mutedColor: '{surface.500}',
          hoverMutedColor: '{surface.600}',
        },
        formField: { borderColor: '#c4cad4', hoverBorderColor: '{surface.400}' },
        mask: { background: 'rgba(16, 24, 40, 0.45)' },
      },
      dark: {
        primary: {
          color: '{primary.300}',
          contrastColor: '{primary.950}',
          hoverColor: '{primary.200}',
          activeColor: '{primary.100}',
        },
        highlight: {
          background: 'color-mix(in srgb, {primary.300}, transparent 84%)',
          focusBackground: 'color-mix(in srgb, {primary.300}, transparent 76%)',
          color: 'rgba(255,255,255,.9)',
          focusColor: 'rgba(255,255,255,.9)',
        },
        surface: {
          0: '#ffffff',
          50: '#f3f4f6',
          100: '#e8eaee',
          200: '#c8cdd6',
          300: '#a4abb8',
          400: '#8890a0',
          500: '#5f6778',
          600: '#3d4350',
          700: '#2a2f38',
          800: '#1e2229',
          900: '#16191f',
          950: '#0e1014',
        },
        text: {
          color: '{surface.100}',
          hoverColor: '{surface.0}',
          mutedColor: '{surface.400}',
          hoverMutedColor: '{surface.300}',
        },
        mask: { background: 'rgba(0, 0, 0, 0.6)' },
      },
    },
  },
  components: {
    button: {
      // Nền đậm hơn Aura ở chế độ sáng để chữ trắng đạt tương phản AA (tối giữ như Aura)
      root: {
        label: { fontWeight: '600' },
        success: severe('green', '700'),
        info: severe('sky', '700'),
        warn: severe('orange', '700'),
        danger: severe('red', '600'),
      },
    },
    datatable: {
      headerCell: { padding: '0.625rem 1rem', sm: { padding: '0.375rem 0.75rem' } },
      bodyCell: { padding: '0.75rem 1rem', sm: { padding: '0.375rem 0.75rem' } },
      columnTitle: { fontWeight: '600' },
    },
    dialog: {
      header: { padding: '1.125rem 1.25rem 0.75rem' },
      title: { fontSize: '1.0625rem', fontWeight: '650' },
      content: { padding: '0.25rem 1.25rem 1.25rem' },
      footer: { padding: '0.875rem 1.25rem', gap: '0.5rem' },
    },
    drawer: {
      header: { padding: '1rem 1.25rem' },
      title: { fontSize: '1.0625rem', fontWeight: '650' },
      content: { padding: '1.25rem' },
      footer: { padding: '0.875rem 1.25rem' },
    },
    tag: {
      root: {
        fontSize: '0.75rem',
        fontWeight: '600',
        padding: '0.15rem 0.6rem',
        gap: '0.35rem',
        borderRadius: '999px',
      },
    },
    toast: {
      root: { width: '24rem', borderRadius: '{border.radius.lg}' },
      summary: { fontWeight: '600' },
      detail: { fontWeight: '400', fontSize: '0.8125rem' },
    },
    // Cỡ chữ tooltip không có token trong @primeuix/themes 2 (PrimeNG 21): xem styles/primeng.css.
    tooltip: {
      root: {
        padding: '0.375rem 0.625rem',
        borderRadius: '{border.radius.sm}',
      },
    },
    message: { root: { borderRadius: '{border.radius.lg}' } },
    tabs: { tab: { fontWeight: '600', padding: '0.75rem 1rem' } },
  },
});

/** Nút đặc theo một màu: sáng dùng bậc `light` (chữ trắng), tối như Aura (bậc 400, chữ tối). */
function severe(hue: string, light: '600' | '700') {
  const step = (n: number) => `{${hue}.${n}}`;
  const l = Number(light);
  const pair = (a: number, b: number) => `light-dark(${step(a)}, ${step(b)})`;
  return {
    background: pair(l, 400),
    hoverBackground: pair(l + 100, 300),
    activeBackground: pair(l + 200, 200),
    borderColor: pair(l, 400),
    hoverBorderColor: pair(l + 100, 300),
    activeBorderColor: pair(l + 200, 200),
    color: `light-dark(#ffffff, ${step(950)})`,
    hoverColor: `light-dark(#ffffff, ${step(950)})`,
    activeColor: `light-dark(#ffffff, ${step(950)})`,
    focusRing: { color: pair(l, 400), shadow: 'none' },
  };
}
