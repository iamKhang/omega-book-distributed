/// <reference types="node" />
import { existsSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

/**
 * Canh giữ giấy phép (docs/ke-hoach-chuyen-angular.md mục 10): PrimeNG từ bản 22 chuyển sang giấy
 * phép thương mại PrimeUI (cần license key, thiếu key thì hiện băng "Invalid PrimeUI License").
 * Dự án dùng Angular 21 + PrimeNG 21 (MIT); không nâng lên PrimeNG ≥ 22.
 */
const MODULES = join(process.cwd(), 'node_modules');

describe('Giấy phép PrimeNG', () => {
  it('PrimeNG đã cài là bản 21 (MIT), không phải bản ≥ 22', () => {
    const { version } = JSON.parse(
      readFileSync(join(MODULES, 'primeng', 'package.json'), 'utf8'),
    ) as { version: string };
    expect(Number(version.split('.')[0])).toBe(21);
  });

  it('không có gói @primeui/license-manager', () => {
    expect(existsSync(join(MODULES, '@primeui', 'license-manager'))).toBe(false);
  });
});
