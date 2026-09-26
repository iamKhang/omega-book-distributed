import { importProblem, normalizeVoucher } from '../../../shared/utils/voucher-codes';
import { SheetData, readWorkbook, writeWorkbook } from './xlsx';

/**
 * File Excel mẫu để nhập mã voucher của đối tác (VoucherTemplate của máy quầy): một cột "Mã", mỗi
 * dòng một mã. Trình duyệt tạo file mẫu, đọc file người dùng điền, kiểm tra trước (định dạng, trùng
 * trong file) rồi gửi cả danh sách; máy chủ kiểm tra lại và chỉ ghi khi mọi mã đều nhập được.
 */
export const HEADER = 'Mã';
export const SHEET = 'Mã voucher';
export const TEMPLATE_FILE = 'MauNhapMaVoucher.xlsx';
/** Số mã tối đa một lần nhập (như máy chủ). */
export const MAX_CODES = 10_000;
/** Số dòng lỗi tối đa liệt kê ra. */
export const MAX_LISTED = 200;

/** Một mã đọc được từ file, theo số dòng Excel (từ 1). */
export interface Line {
  readonly excelRow: number;
  readonly code: string;
}

export interface Parsed {
  /** Các mã theo thứ tự trong file (đã bỏ dòng trống). */
  readonly lines: readonly Line[];
  /** Lỗi theo dòng ("Dòng 5 (AB): ..."); có lỗi thì không gửi máy chủ. */
  readonly problems: readonly string[];
}

export function parsedOk(parsed: Parsed): boolean {
  return parsed.problems.length === 0 && parsed.lines.length > 0;
}

/** Các mã để gửi máy chủ (giữ nguyên như trong file, máy chủ chuẩn hoá). */
export function codesOf(parsed: Parsed): string[] {
  return parsed.lines.map((line) => line.code);
}

const GUIDE = [
  'Cách điền file nhập mã voucher',
  `- Điền mỗi mã một dòng ở cột "${HEADER}" của trang "${SHEET}", bắt đầu từ dòng 2.`,
  '- Mã chỉ gồm chữ A-Z và số 0-9, dài từ 4 đến 20 kí tự; dấu cách và gạch nối được bỏ qua.',
  '- Mã không được bắt đầu bằng SP và chữ số (dạng mã sản phẩm), không trùng nhau, không trùng mã đã có.',
  '- Mỗi lần nhập tối đa 10.000 mã.',
  '- Có một mã sai thì không mã nào được nhập: sửa hết các dòng báo lỗi rồi nhập lại cả file.',
];

/** Nội dung file mẫu `MauNhapMaVoucher.xlsx`. */
export function templateBytes(): Uint8Array {
  return writeWorkbook([
    { name: SHEET, rows: [[HEADER]], width: 30, header: true },
    { name: 'Hướng dẫn', rows: GUIDE.map((line) => [line]), width: 110 },
  ]);
}

/**
 * Đọc mã ở cột "Mã" (dòng tiêu đề trong 21 dòng đầu của trang "Mã voucher", không có thì trang
 * đầu tiên). Bỏ dòng trống; kiểm tra định dạng, mã trùng trong file và số mã tối đa.
 */
export async function readCodes(bytes: Uint8Array): Promise<Parsed> {
  const sheets = await readWorkbook(bytes);
  const sheet = sheets.find((s) => s.name === SHEET) ?? sheets[0];
  return sheet ? readSheet(sheet) : missingHeader();
}

function missingHeader(): Parsed {
  return {
    lines: [],
    problems: [`Không thấy cột "${HEADER}": hãy dùng file mẫu (dòng đầu có ô "${HEADER}")`],
  };
}

export function readSheet(sheet: SheetData): Parsed {
  const rowNumbers = [...sheet.rows.keys()].sort((a, b) => a - b);
  let headerRow = -1;
  let column = -1;
  for (const r of rowNumbers) {
    if (r > 20) {
      break;
    }
    const cells = [...(sheet.rows.get(r) ?? new Map<number, string>()).entries()].sort(
      (a, b) => a[0] - b[0],
    );
    const found = cells.find(([, value]) => value.trim().toLowerCase() === HEADER.toLowerCase());
    if (found) {
      headerRow = r;
      column = found[0];
      break;
    }
  }
  if (headerRow < 0) {
    return missingHeader();
  }
  const lines: Line[] = [];
  for (const r of rowNumbers) {
    if (r <= headerRow) {
      continue;
    }
    const value = (sheet.rows.get(r)?.get(column) ?? '').trim();
    if (value !== '') {
      lines.push({ excelRow: r + 1, code: value });
    }
  }
  return check(lines);
}

/** Kiểm tra danh sách mã đã đọc (`VoucherTemplate.check`). */
export function check(lines: readonly Line[]): Parsed {
  const problems: string[] = [];
  if (lines.length === 0) {
    problems.push(`File không có mã nào (điền mã từ dòng dưới ô "${HEADER}")`);
    return { lines, problems };
  }
  if (lines.length > MAX_CODES) {
    problems.push(
      `File có ${lines.length} mã, mỗi lần nhập tối đa ${MAX_CODES} mã: hãy chia thành nhiều file`,
    );
    return { lines, problems };
  }
  const firstRow = new Map<string, number>();
  let errors = 0;
  for (const line of lines) {
    let problem = importProblem(line.code);
    if (problem === null) {
      const key = normalizeVoucher(line.code);
      const previous = firstRow.get(key);
      if (previous !== undefined) {
        problem = `Trùng với mã ở dòng ${previous}`;
      } else {
        firstRow.set(key, line.excelRow);
      }
    }
    if (problem !== null) {
      errors++;
      if (problems.length < MAX_LISTED) {
        problems.push(`Dòng ${line.excelRow} (${abbreviate(line.code)}): ${problem}`);
      }
    }
  }
  if (errors > MAX_LISTED) {
    problems.push(`... và ${errors - MAX_LISTED} dòng lỗi khác`);
  }
  return { lines, problems };
}

/**
 * Lỗi máy chủ trả về theo vị trí (`codes[i]`, i tính từ 0 trong danh sách đã gửi) đổi thành dòng
 * trong file; lỗi không theo vị trí giữ nguyên.
 */
export function serverProblems(
  parsed: Parsed,
  errors: Readonly<Record<string, string>> | null | undefined,
): string[] {
  if (!errors) {
    return [];
  }
  return Object.entries(errors).map(([key, message]) => {
    const match = /^codes\[(\d+)]$/.exec(key);
    if (match) {
      const index = Number(match[1]);
      if (index >= 0 && index < parsed.lines.length) {
        return `Dòng ${parsed.lines[index].excelRow}: ${message}`;
      }
    }
    return message;
  });
}

function abbreviate(text: string): string {
  return text.length <= 30 ? text : text.slice(0, 30) + '…';
}
