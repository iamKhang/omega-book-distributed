import { definePreset } from '@primeuix/themes';
import Aura from '@primeuix/themes/aura';

/**
 * Chủ đề PrimeNG của Omega Book: Aura với màu nhấn #304B8E của máy quầy (theme-default.properties,
 * token accent). Thang primary sinh quanh #304B8E (500); chế độ tối dùng accent tối #8FA8E3.
 */
export const OmegaPreset = definePreset(Aura, {
  semantic: {
    primary: {
      50: '#eef2fa',
      100: '#d5def2',
      200: '#adbde4',
      300: '#8fa8e3',
      400: '#5873b8',
      500: '#304b8e',
      600: '#2a4280',
      700: '#23376b',
      800: '#1c2c56',
      900: '#152141',
      950: '#0e1630',
    },
    colorScheme: {
      light: {
        primary: {
          color: '#304B8E',
          contrastColor: '#FFFFFF',
          hoverColor: '#2a4280',
          activeColor: '#23376b',
        },
        highlight: {
          background: '#eef2fa',
          focusBackground: '#d5def2',
          color: '#23376b',
          focusColor: '#1c2c56',
        },
        surface: {
          0: '#ffffff',
          50: '#f5f6f8',
          100: '#f1f3f6',
          200: '#e2e5ea',
          300: '#c9ced6',
          400: '#a0a7b2',
          500: '#5b6270',
          600: '#3f4654',
          700: '#2d333b',
          800: '#22272e',
          900: '#1a1e23',
          950: '#14171f',
        },
      },
      dark: {
        primary: {
          color: '#8FA8E3',
          contrastColor: '#0E1630',
          hoverColor: '#adbde4',
          activeColor: '#d5def2',
        },
        highlight: {
          background: 'rgba(143, 168, 227, .16)',
          focusBackground: 'rgba(143, 168, 227, .24)',
          color: 'rgba(255,255,255,.87)',
          focusColor: 'rgba(255,255,255,.87)',
        },
        surface: {
          0: '#ffffff',
          50: '#e8eaed',
          100: '#c5cad3',
          200: '#a0a7b2',
          300: '#7d8591',
          400: '#5b6270',
          500: '#2d333b',
          600: '#22272e',
          700: '#1a1e23',
          800: '#15181d',
          900: '#111418',
          950: '#0b0d10',
        },
      },
    },
  },
});
