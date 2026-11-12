/**
 * Đọc, ghi file Excel .xlsx tối thiểu ngay trên trình duyệt, chỉ đủ cho file nhập mã voucher (một
 * cột chữ): file .xlsx là một file zip chứa XML. Đọc: giải nén (DecompressionStream "deflate-raw")
 * rồi lấy chữ của từng ô theo trang tính. Ghi: zip không nén, ô chữ tại chỗ (inlineStr). Không
 * cần thư viện ngoài, không gửi file lên máy chủ (máy chủ chỉ nhận danh sách mã).
 */

/** Một trang tính đã đọc: chữ của các ô theo dòng, cột (đều tính từ 0; ô trống không có). */
export interface SheetData {
  readonly name: string;
  readonly rows: ReadonlyMap<number, ReadonlyMap<number, string>>;
}

export interface ZipEntry {
  readonly name: string;
  readonly data: Uint8Array;
}

const MAIN = 'http://schemas.openxmlformats.org/spreadsheetml/2006/main';
const REL = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships';

// ---------------------------------------------------------------- zip

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) {
      c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    table[n] = c >>> 0;
  }
  return table;
})();

export function crc32(data: Uint8Array): number {
  let crc = 0xffffffff;
  for (const byte of data) {
    crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

/** Zip không nén (stored) của các file cho trước. */
export function writeZip(entries: readonly ZipEntry[]): Uint8Array {
  const encoder = new TextEncoder();
  const locals: Uint8Array[] = [];
  const centrals: Uint8Array[] = [];
  let offset = 0;
  for (const entry of entries) {
    const name = encoder.encode(entry.name);
    const crc = crc32(entry.data);
    const local = new Uint8Array(30 + name.length);
    const lv = new DataView(local.buffer);
    lv.setUint32(0, 0x04034b50, true);
    lv.setUint16(4, 20, true);
    lv.setUint16(6, 0x0800, true); // tên file UTF-8
    lv.setUint16(8, 0, true);
    lv.setUint16(10, 0, true);
    lv.setUint16(12, 0x21, true); // 01/01/1980
    lv.setUint32(14, crc, true);
    lv.setUint32(18, entry.data.length, true);
    lv.setUint32(22, entry.data.length, true);
    lv.setUint16(26, name.length, true);
    lv.setUint16(28, 0, true);
    local.set(name, 30);

    const central = new Uint8Array(46 + name.length);
    const cv = new DataView(central.buffer);
    cv.setUint32(0, 0x02014b50, true);
    cv.setUint16(4, 20, true);
    cv.setUint16(6, 20, true);
    cv.setUint16(8, 0x0800, true);
    cv.setUint16(10, 0, true);
    cv.setUint16(12, 0, true);
    cv.setUint16(14, 0x21, true);
    cv.setUint32(16, crc, true);
    cv.setUint32(20, entry.data.length, true);
    cv.setUint32(24, entry.data.length, true);
    cv.setUint16(28, name.length, true);
    cv.setUint32(42, offset, true);
    central.set(name, 46);

    locals.push(local, entry.data);
    centrals.push(central);
    offset += local.length + entry.data.length;
  }
  const centralSize = centrals.reduce((sum, c) => sum + c.length, 0);
  const end = new Uint8Array(22);
  const ev = new DataView(end.buffer);
  ev.setUint32(0, 0x06054b50, true);
  ev.setUint16(8, entries.length, true);
  ev.setUint16(10, entries.length, true);
  ev.setUint32(12, centralSize, true);
  ev.setUint32(16, offset, true);
  return concat([...locals, ...centrals, end]);
}

/** Các file trong zip (chỉ hỗ trợ không nén và deflate, như mọi file .xlsx). */
export async function readZip(bytes: Uint8Array): Promise<Map<string, Uint8Array>> {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  let end = -1;
  for (let i = bytes.length - 22; i >= Math.max(0, bytes.length - 22 - 0xffff); i--) {
    if (view.getUint32(i, true) === 0x06054b50) {
      end = i;
      break;
    }
  }
  if (end < 0) {
    throw new Error('File không phải .xlsx');
  }
  const count = view.getUint16(end + 10, true);
  let pointer = view.getUint32(end + 16, true);
  const decoder = new TextDecoder();
  const files = new Map<string, Uint8Array>();
  for (let i = 0; i < count; i++) {
    if (view.getUint32(pointer, true) !== 0x02014b50) {
      throw new Error('File .xlsx bị hỏng');
    }
    const method = view.getUint16(pointer + 10, true);
    const size = view.getUint32(pointer + 20, true);
    const nameLength = view.getUint16(pointer + 28, true);
    const extraLength = view.getUint16(pointer + 30, true);
    const commentLength = view.getUint16(pointer + 32, true);
    const localOffset = view.getUint32(pointer + 42, true);
    const name = decoder.decode(bytes.subarray(pointer + 46, pointer + 46 + nameLength));
    pointer += 46 + nameLength + extraLength + commentLength;

    const dataStart =
      localOffset +
      30 +
      view.getUint16(localOffset + 26, true) +
      view.getUint16(localOffset + 28, true);
    const raw = bytes.subarray(dataStart, dataStart + size);
    if (!/\.(xml|rels)$/i.test(name)) {
      // Ảnh, máy in, macro...: không cần để đọc ô, không giải nén
      continue;
    }
    if (method === 0) {
      files.set(name, raw);
    } else if (method === 8) {
      files.set(name, await inflate(raw));
    } else {
      throw new Error('File Excel không đọc được, hãy lưu lại bằng Excel rồi thử lại');
    }
  }
  return files;
}

/** Giới hạn sau giải nén của một phần trong file (chặn file "bom nén" làm treo trình duyệt). */
export const MAX_INFLATED = 64 * 1024 * 1024;

async function inflate(data: Uint8Array): Promise<Uint8Array> {
  const reader = streamOf(data).pipeThrough(new DecompressionStream('deflate-raw')).getReader();
  const parts: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) {
      return concat(parts);
    }
    total += value.length;
    if (total > MAX_INFLATED) {
      await reader.cancel();
      throw new Error('File quá lớn');
    }
    parts.push(value);
  }
}

function concat(parts: readonly Uint8Array[]): Uint8Array {
  const total = parts.reduce((sum, p) => sum + p.length, 0);
  const result = new Uint8Array(total);
  let offset = 0;
  for (const part of parts) {
    result.set(part, offset);
    offset += part.length;
  }
  return result;
}

// ---------------------------------------------------------------- đọc .xlsx

/** Các trang tính của file .xlsx theo thứ tự trong sổ. */
export async function readWorkbook(bytes: Uint8Array): Promise<SheetData[]> {
  if (bytes.length < 4 || bytes[0] !== 0x50 || bytes[1] !== 0x4b) {
    throw new Error('Chỉ nhận file Excel .xlsx');
  }
  const files = await readZip(bytes);
  const text = (name: string): string | null => {
    const data = files.get(name);
    return data ? new TextDecoder().decode(data) : null;
  };
  const workbook = text('xl/workbook.xml');
  if (!workbook) {
    throw new Error('File không phải sổ Excel .xlsx');
  }
  const shared = sharedStrings(text('xl/sharedStrings.xml'));
  const targets = relationships(text('xl/_rels/workbook.xml.rels'));
  const doc = parse(workbook);
  const sheets: SheetData[] = [];
  for (const sheet of elements(doc, 'sheet')) {
    const name = sheet.getAttribute('name') ?? '';
    const id = sheet.getAttributeNS(REL, 'id') ?? sheet.getAttribute('r:id');
    const target = id ? targets.get(id) : undefined;
    const xml = target ? text(target) : null;
    sheets.push({ name, rows: xml ? cells(xml, shared) : new Map() });
  }
  return sheets;
}

function parse(xml: string): Document {
  const doc = new DOMParser().parseFromString(xml, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length > 0) {
    throw new Error('Nội dung file Excel bị hỏng');
  }
  return doc;
}

function elements(root: Document | Element, name: string): Element[] {
  return Array.from(root.getElementsByTagNameNS('*', name));
}

function children(element: Element, name: string): Element[] {
  return Array.from(element.children).filter((child) => child.localName === name);
}

/** Chữ của một chuỗi (`<si>`, `<is>`): mọi `<t>` trừ phần phiên âm `<rPh>`. */
function stringOf(element: Element): string {
  return elements(element, 't')
    .filter((t) => t.parentElement?.localName !== 'rPh')
    .map((t) => t.textContent ?? '')
    .join('');
}

function sharedStrings(xml: string | null): string[] {
  if (!xml) {
    return [];
  }
  return elements(parse(xml), 'si').map(stringOf);
}

function relationships(xml: string | null): Map<string, string> {
  const result = new Map<string, string>();
  if (!xml) {
    return result;
  }
  for (const rel of elements(parse(xml), 'Relationship')) {
    const id = rel.getAttribute('Id');
    const target = rel.getAttribute('Target');
    if (id && target) {
      result.set(id, target.startsWith('/') ? target.slice(1) : 'xl/' + target);
    }
  }
  return result;
}

/** "B12" → [11, 1]. */
export function cellRef(ref: string): [number, number] | null {
  const match = /^([A-Z]+)(\d+)$/i.exec(ref);
  if (!match) {
    return null;
  }
  let column = 0;
  for (const letter of match[1].toUpperCase()) {
    column = column * 26 + (letter.charCodeAt(0) - 64);
  }
  return [Number(match[2]) - 1, column - 1];
}

function cells(xml: string, shared: readonly string[]): Map<number, Map<number, string>> {
  const rows = new Map<number, Map<number, string>>();
  let nextRow = 0;
  for (const row of elements(parse(xml), 'row')) {
    const r = Number(row.getAttribute('r'));
    const rowIndex = Number.isInteger(r) && r > 0 ? r - 1 : nextRow;
    nextRow = rowIndex + 1;
    let nextColumn = 0;
    for (const cell of children(row, 'c')) {
      const ref = cellRef(cell.getAttribute('r') ?? '');
      const column = ref ? ref[1] : nextColumn;
      nextColumn = column + 1;
      const value = cellValue(cell, shared);
      if (value !== '') {
        let line = rows.get(rowIndex);
        if (!line) {
          line = new Map();
          rows.set(rowIndex, line);
        }
        line.set(column, value);
      }
    }
  }
  return rows;
}

function cellValue(cell: Element, shared: readonly string[]): string {
  const type = cell.getAttribute('t');
  if (type === 'inlineStr') {
    const inline = children(cell, 'is')[0];
    return inline ? stringOf(inline) : '';
  }
  const v = children(cell, 'v')[0]?.textContent ?? '';
  if (type === 's') {
    return shared[Number(v)] ?? '';
  }
  if (type === 'b') {
    return v === '1' ? 'TRUE' : v === '0' ? 'FALSE' : v;
  }
  return v;
}

// ---------------------------------------------------------------- ghi .xlsx

export interface SheetSpec {
  readonly name: string;
  /** Mỗi dòng là chữ của các ô từ cột A. */
  readonly rows: readonly (readonly string[])[];
  /** Độ rộng cột A (số kí tự). */
  readonly width?: number;
  /** Dòng đầu chữ đậm, cột A định dạng chữ (để Excel không biến "0012" thành 12), cố định dòng đầu. */
  readonly header?: boolean;
}

/** File .xlsx gồm các trang chữ đơn giản. */
export function writeWorkbook(sheets: readonly SheetSpec[]): Uint8Array {
  const encoder = new TextEncoder();
  const file = (name: string, xml: string): ZipEntry => ({
    name,
    data: encoder.encode('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n' + xml),
  });
  const entries: ZipEntry[] = [
    file(
      '[Content_Types].xml',
      '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
        '<Default Extension="xml" ContentType="application/xml"/>' +
        '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>' +
        '<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>' +
        sheets
          .map(
            (_, i) =>
              `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`,
          )
          .join('') +
        '</Types>',
    ),
    file(
      '_rels/.rels',
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>' +
        '</Relationships>',
    ),
    file(
      'xl/workbook.xml',
      `<workbook xmlns="${MAIN}" xmlns:r="${REL}"><bookViews><workbookView activeTab="0"/></bookViews><sheets>` +
        sheets
          .map((s, i) => `<sheet name="${escape(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`)
          .join('') +
        '</sheets></workbook>',
    ),
    file(
      'xl/_rels/workbook.xml.rels',
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
        sheets
          .map(
            (_, i) =>
              `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`,
          )
          .join('') +
        `<Relationship Id="rId${sheets.length + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>` +
        '</Relationships>',
    ),
    file(
      'xl/styles.xml',
      `<styleSheet xmlns="${MAIN}">` +
        '<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>' +
        '<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>' +
        '<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>' +
        '<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>' +
        '<cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>' +
        '<xf numFmtId="49" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>' +
        '<xf numFmtId="49" fontId="1" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/></cellXfs>' +
        '<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>' +
        '</styleSheet>',
    ),
    ...sheets.map((sheet, i) => file(`xl/worksheets/sheet${i + 1}.xml`, sheetXml(sheet, i === 0))),
  ];
  return writeZip(entries);
}

function sheetXml(sheet: SheetSpec, first: boolean): string {
  const selected = first ? ' tabSelected="1"' : '';
  const view = sheet.header
    ? `<sheetView workbookViewId="0"${selected}><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView>`
    : `<sheetView workbookViewId="0"${selected}/>`;
  const style = sheet.header ? ' style="1"' : '';
  const cols = sheet.width
    ? `<cols><col min="1" max="1" width="${sheet.width}"${style} customWidth="1"/></cols>`
    : '';
  const rows = sheet.rows
    .map(
      (cells, r) =>
        `<row r="${r + 1}">` +
        cells
          .map((value, c) => {
            const s = sheet.header ? (r === 0 ? ' s="2"' : ' s="1"') : '';
            return `<c r="${columnName(c)}${r + 1}"${s} t="inlineStr"><is><t xml:space="preserve">${escape(value)}</t></is></c>`;
          })
          .join('') +
        '</row>',
    )
    .join('');
  return (
    `<worksheet xmlns="${MAIN}" xmlns:r="${REL}"><sheetViews>${view}</sheetViews>` +
    `<sheetFormatPr defaultRowHeight="15"/>${cols}<sheetData>${rows}</sheetData></worksheet>`
  );
}

function columnName(index: number): string {
  let name = '';
  let n = index + 1;
  while (n > 0) {
    const rest = (n - 1) % 26;
    name = String.fromCharCode(65 + rest) + name;
    n = Math.floor((n - 1) / 26);
  }
  return name;
}

function escape(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function streamOf(data: Uint8Array): ReadableStream<BufferSource> {
  return new ReadableStream<BufferSource>({
    start(controller) {
      controller.enqueue(data as Uint8Array<ArrayBuffer>);
      controller.close();
    },
  });
}
