/// <reference types="node" />
import { readFileSync, readdirSync } from 'node:fs';
import { join, relative, sep } from 'node:path';

/**
 * Canh giữ hệ thiết kế (docs/thiet-ke-giao-dien-web.md mục "Không chép mẫu dùng chung"): màn hình
 * không được tự định nghĩa lại lớp `ob-*` của lớp dùng chung (src/styles/*.css), và hai nhóm màn hình
 * không được cùng định nghĩa một lớp (mẫu dùng chung phải đưa vào src/styles/ui.css). Chỉnh theo ngữ
 * cảnh (`.ob-cha .ob-con`) vẫn được.
 */
const ROOT = process.cwd();
const SHARED = ['ui.css', 'shell.css', 'base.css', 'primeng.css', 'app.css'].map((f) =>
  join(ROOT, 'src', 'styles', f),
);
const FEATURES = join(ROOT, 'src', 'app', 'features');

function walk(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) =>
    entry.isDirectory() ? walk(join(dir, entry.name)) : [join(dir, entry.name)],
  );
}

/** CSS của một tệp màn hình: tệp .css, hoặc `styles: \`...\`` của component. */
function cssOf(file: string): string {
  const text = readFileSync(file, 'utf8');
  if (file.endsWith('.css')) {
    return text;
  }
  if (file.endsWith('.ts') && !file.endsWith('.spec.ts')) {
    return /styles:\s*`([\s\S]*?)`/.exec(text)?.[1] ?? '';
  }
  return '';
}

/** Mọi bộ chọn của các luật (bỏ @media, @layer, @keyframes và bước from / to / %). */
function selectors(css: string): string[] {
  const clean = css.replace(/\/\*[\s\S]*?\*\//g, '');
  const out: string[] = [];
  for (const match of clean.matchAll(/([^{};]+)\{/g)) {
    const head = match[1].trim();
    if (head.startsWith('@') || /^(from|to|\d+%)/.test(head)) {
      continue;
    }
    out.push(...head.split(',').map((part) => part.trim()));
  }
  return out;
}

/** Lớp mà bộ chọn định nghĩa: các lớp `ob-*` của phần đầu (trước khoảng trắng / >, +, ~). */
function definedClasses(selector: string): string[] {
  const head = selector
    .replace(/^:host(\([^)]*\))?\s*/, '')
    .replace(/^::ng-deep\s*/, '')
    .split(/\s|>|\+|~/)[0]
    .replace(/:not\([^)]*\)/g, '');
  return [...head.matchAll(/\.(ob-[a-z0-9-]+)/g)].map((m) => m[1]);
}

function allClasses(selector: string): string[] {
  return [...selector.matchAll(/\.(ob-[a-z0-9-]+)/g)].map((m) => m[1]);
}

describe('Hệ thiết kế: không chép mẫu dùng chung vào màn hình', () => {
  const shared = new Set(
    SHARED.flatMap((file) => selectors(readFileSync(file, 'utf8')).flatMap(allClasses)),
  );
  const featureFiles = walk(FEATURES);

  it('không còn bản sao documents.css trong thư mục màn hình', () => {
    const copies = featureFiles.filter((f) => f.endsWith(`${sep}documents.css`));
    expect(copies.map((f) => relative(ROOT, f))).toEqual([]);
  });

  it('màn hình không định nghĩa lại lớp của src/styles', () => {
    const clashes: string[] = [];
    for (const file of featureFiles) {
      for (const selector of selectors(cssOf(file))) {
        for (const name of definedClasses(selector)) {
          if (shared.has(name)) {
            clashes.push(`${relative(ROOT, file)}: .${name} (${selector})`);
          }
        }
      }
    }
    expect(clashes).toEqual([]);
  });

  it('hai nhóm màn hình không cùng định nghĩa một lớp', () => {
    const owners = new Map<string, Set<string>>();
    for (const file of featureFiles) {
      const feature = relative(FEATURES, file).split(sep)[0];
      for (const selector of selectors(cssOf(file))) {
        for (const name of definedClasses(selector)) {
          owners.set(name, (owners.get(name) ?? new Set()).add(feature));
        }
      }
    }
    const repeated = [...owners]
      .filter(([, features]) => features.size > 1)
      .map(([name, features]) => `.${name}: ${[...features].sort().join(', ')}`);
    expect(repeated).toEqual([]);
  });
});
