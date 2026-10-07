// @ts-check
const eslint = require('@eslint/js');
const { defineConfig } = require('eslint/config');
const tseslint = require('typescript-eslint');
const angular = require('angular-eslint');
const prettier = require('eslint-config-prettier');

/** Các nhóm màn hình trong src/app/features (mỗi thư mục là một tính năng nạp lười). */
const FEATURES = [
  'login',
  'home',
  'sales',
  'orders',
  'catalog',
  'promotions',
  'purchasing',
  'inventory',
  'cash',
  'reports',
  'staff',
  'admin',
  'settings',
];

/**
 * Tính năng không import lẫn nhau (kế hoạch mục 3): dùng chung thì đưa xuống shared/ hoặc core/.
 * Mỗi thư mục tính năng có một khối luật cấm đường dẫn tới các tính năng còn lại.
 */
const featureIsolation = FEATURES.map((feature) => ({
  files: [`src/app/features/${feature}/**/*.ts`],
  rules: {
    'no-restricted-imports': [
      'error',
      {
        patterns: [
          {
            regex: `(^|/)features/(?!${feature}(/|$))[^/]+`,
            message:
              'Tính năng không import tính năng khác; đưa phần dùng chung vào shared/ hoặc core/.',
          },
          {
            regex: `^(\\.\\./)+(?!${feature}(/|$))(${FEATURES.join('|')})(/|$)`,
            message:
              'Tính năng không import tính năng khác; đưa phần dùng chung vào shared/ hoặc core/.',
          },
        ],
      },
    ],
  },
}));

module.exports = defineConfig([
  {
    ignores: [
      'src/app/core/api/**',
      'dist/**',
      '.angular/**',
      'coverage/**',
      'playwright-report/**',
    ],
  },
  {
    files: ['**/*.ts'],
    extends: [
      eslint.configs.recommended,
      tseslint.configs.recommended,
      tseslint.configs.stylistic,
      angular.configs.tsRecommended,
      prettier,
    ],
    processor: angular.processInlineTemplates,
    rules: {
      '@angular-eslint/directive-selector': [
        'error',
        { type: 'attribute', prefix: 'ob', style: 'camelCase' },
      ],
      '@angular-eslint/component-selector': [
        'error',
        { type: 'element', prefix: 'ob', style: 'kebab-case' },
      ],
      '@angular-eslint/prefer-on-push-component-change-detection': 'error',
      '@angular-eslint/prefer-signals': 'error',
      '@typescript-eslint/no-explicit-any': 'error',
      '@typescript-eslint/no-unused-vars': ['error', { argsIgnorePattern: '^_' }],
      // core/ và shared/ không phụ thuộc tính năng
      'no-restricted-imports': 'off',
    },
  },
  {
    files: ['src/app/core/**/*.ts', 'src/app/shared/**/*.ts'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              regex: '(^|/)features/',
              message: 'core/ và shared/ không import tính năng (features/).',
            },
          ],
        },
      ],
    },
  },
  ...featureIsolation,
  {
    files: ['**/*.html'],
    extends: [angular.configs.templateRecommended, angular.configs.templateAccessibility],
    rules: {},
  },
  {
    files: ['e2e/**/*.ts'],
    rules: {
      '@angular-eslint/prefer-signals': 'off',
    },
  },
]);
