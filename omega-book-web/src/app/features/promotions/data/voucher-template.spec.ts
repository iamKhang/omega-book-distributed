import {
  MAX_CODES,
  SHEET,
  check,
  codesOf,
  parsedOk,
  readCodes,
  serverProblems,
  templateBytes,
} from './voucher-template';
import { cellRef, crc32, readWorkbook, readZip, writeZip } from './xlsx';

const encoder = new TextEncoder();

async function deflate(data: Uint8Array): Promise<Uint8Array> {
  const stream = streamOf(data).pipeThrough(new CompressionStream('deflate-raw'));
  return new Uint8Array(await new Response(stream).arrayBuffer());
}

/** Zip nén deflate như file Excel thật (để thử đường giải nén). */
async function deflatedZip(files: Record<string, string>): Promise<Uint8Array> {
  const locals: Uint8Array[] = [];
  const centrals: Uint8Array[] = [];
  let offset = 0;
  const entries = Object.entries(files);
  for (const [name, text] of entries) {
    const raw = encoder.encode(text);
    const packed = await deflate(raw);
    const nameBytes = encoder.encode(name);
    const local = new Uint8Array(30 + nameBytes.length);
    const lv = new DataView(local.buffer);
    lv.setUint32(0, 0x04034b50, true);
    lv.setUint16(8, 8, true);
    lv.setUint32(14, crc32(raw), true);
    lv.setUint32(18, packed.length, true);
    lv.setUint32(22, raw.length, true);
    lv.setUint16(26, nameBytes.length, true);
    local.set(nameBytes, 30);
    const central = new Uint8Array(46 + nameBytes.length);
    const cv = new DataView(central.buffer);
    cv.setUint32(0, 0x02014b50, true);
    cv.setUint16(10, 8, true);
    cv.setUint32(16, crc32(raw), true);
    cv.setUint32(20, packed.length, true);
    cv.setUint32(24, raw.length, true);
    cv.setUint16(28, nameBytes.length, true);
    cv.setUint32(42, offset, true);
    central.set(nameBytes, 46);
    locals.push(local, packed);
    centrals.push(central);
    offset += local.length + packed.length;
  }
  const size = centrals.reduce((s, c) => s + c.length, 0);
  const end = new Uint8Array(22);
  const ev = new DataView(end.buffer);
  ev.setUint32(0, 0x06054b50, true);
  ev.setUint16(8, entries.length, true);
  ev.setUint16(10, entries.length, true);
  ev.setUint32(12, size, true);
  ev.setUint32(16, offset, true);
  const all = [...locals, ...centrals, end];
  const result = new Uint8Array(all.reduce((s, p) => s + p.length, 0));
  let at = 0;
  for (const part of all) {
    result.set(part, at);
    at += part.length;
  }
  return result;
}

const MAIN = 'http://schemas.openxmlformats.org/spreadsheetml/2006/main';

describe('xlsx tối thiểu', () => {
  it('zip ghi rồi đọc lại; CRC32 đúng chuẩn', async () => {
    expect(crc32(encoder.encode('123456789'))).toBe(0xcbf43926);
    const zip = writeZip([
      { name: 'a.xml', data: encoder.encode('xin chào') },
      { name: 'xl/media/image1.png', data: encoder.encode('ảnh') },
    ]);
    const files = await readZip(zip);
    expect(new TextDecoder().decode(files.get('a.xml'))).toBe('xin chào');
    // Phần không phải XML không cần để đọc ô: bỏ qua, không giải nén
    expect(files.has('xl/media/image1.png')).toBe(false);
    expect(cellRef('B12')).toEqual([11, 1]);
    expect(cellRef('AA1')).toEqual([0, 26]);
  });

  it('đọc file nén deflate có chuỗi dùng chung, trang thứ hai tên "Mã voucher"', async () => {
    const bytes = await deflatedZip({
      'xl/workbook.xml': `<workbook xmlns="${MAIN}" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Ghi chú" sheetId="1" r:id="rId1"/><sheet name="${SHEET}" sheetId="2" r:id="rId2"/></sheets></workbook>`,
      'xl/_rels/workbook.xml.rels':
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Target="/xl/worksheets/sheet2.xml"/></Relationships>',
      'xl/sharedStrings.xml': `<sst xmlns="${MAIN}"><si><t>Mã</t></si><si><r><t>SALE</t></r><r><t>50</t></r></si><si><t>Đối tác</t></si></sst>`,
      'xl/worksheets/sheet1.xml': `<worksheet xmlns="${MAIN}"><sheetData><row r="1"><c r="A1" t="s"><v>2</v></c></row></sheetData></worksheet>`,
      'xl/worksheets/sheet2.xml': `<worksheet xmlns="${MAIN}"><sheetData><row r="3"><c r="B3" t="s"><v>0</v></c></row><row r="4"><c r="B4" t="s"><v>1</v></c></row><row r="6"><c r="B6"><v>12345</v></c></row><row r="7"><c r="B7" t="inlineStr"><is><t> tet-2026 </t></is></c></row></sheetData></worksheet>`,
    });
    const sheets = await readWorkbook(bytes);
    expect(sheets.map((s) => s.name)).toEqual(['Ghi chú', SHEET]);
    const parsed = await readCodes(bytes);
    expect(parsed.problems).toEqual([]);
    expect(parsed.lines).toEqual([
      { excelRow: 4, code: 'SALE50' },
      { excelRow: 6, code: '12345' },
      { excelRow: 7, code: 'tet-2026' },
    ]);
    expect(parsedOk(parsed)).toBe(true);
    expect(codesOf(parsed)).toEqual(['SALE50', '12345', 'tet-2026']);
  });

  it('file không phải .xlsx thì báo lỗi', async () => {
    await expect(readCodes(encoder.encode('mã,giá'))).rejects.toThrow('chỉ nhận file Excel .xlsx');
  });
});

describe('VoucherTemplate (như máy quầy)', () => {
  it('file mẫu đọc lại được: có cột "Mã" nhưng chưa có mã nào', async () => {
    const bytes = templateBytes();
    const sheets = await readWorkbook(bytes);
    expect(sheets.map((s) => s.name)).toEqual([SHEET, 'Hướng dẫn']);
    expect(sheets[0].rows.get(0)?.get(0)).toBe('Mã');
    expect(sheets[1].rows.get(0)?.get(0)).toBe('Cách điền file nhập mã voucher');
    const parsed = await readCodes(bytes);
    expect(parsedOk(parsed)).toBe(false);
    expect(parsed.problems[0].startsWith('File không có mã nào')).toBe(true);
  });

  it('không thấy cột "Mã"', async () => {
    const bytes = await deflatedZip({
      'xl/workbook.xml': `<workbook xmlns="${MAIN}" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>`,
      'xl/_rels/workbook.xml.rels':
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>',
      'xl/worksheets/sheet1.xml': `<worksheet xmlns="${MAIN}"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Code</t></is></c></row></sheetData></worksheet>`,
    });
    const parsed = await readCodes(bytes);
    expect(parsed.problems[0].startsWith('Không thấy cột "Mã"')).toBe(true);
  });

  it('báo sai định dạng và trùng mã theo dòng Excel', () => {
    const parsed = check([
      { excelRow: 2, code: 'SALE50' },
      { excelRow: 3, code: 'SP123' },
      { excelRow: 4, code: 'sale-50' },
      { excelRow: 5, code: 'AB' },
      { excelRow: 6, code: 'giảm giá' },
    ]);
    expect(parsed.problems.length).toBe(4);
    expect(parsed.problems[0].startsWith('Dòng 3 (SP123): ')).toBe(true);
    expect(parsed.problems[1]).toBe('Dòng 4 (sale-50): Trùng với mã ở dòng 2');
    expect(parsed.problems[2].startsWith('Dòng 5 (AB): Mã phải dài')).toBe(true);
    expect(parsed.problems[3].startsWith('Dòng 6 (giảm giá): ')).toBe(true);
  });

  it('giới hạn số mã', () => {
    const lines = Array.from({ length: MAX_CODES + 1 }, (_, i) => ({
      excelRow: i + 2,
      code: 'CODE' + i,
    }));
    const parsed = check(lines);
    expect(parsed.problems.length).toBe(1);
    expect(parsed.problems[0]).toContain('tối đa ' + MAX_CODES);
  });

  it('lỗi máy chủ theo vị trí đổi thành dòng trong file', () => {
    const parsed = check([
      { excelRow: 2, code: 'SALE50' },
      { excelRow: 7, code: 'TET2026' },
    ]);
    expect(
      serverProblems(parsed, {
        'codes[1]': 'Mã đã có trong hệ thống',
        'codes[9]': 'Ngoài danh sách',
        codes: 'Danh sách mã trống',
      }),
    ).toEqual(['Dòng 7: Mã đã có trong hệ thống', 'Ngoài danh sách', 'Danh sách mã trống']);
    expect(serverProblems(parsed, null)).toEqual([]);
  });
});

function streamOf(data: Uint8Array): ReadableStream<BufferSource> {
  return new ReadableStream<BufferSource>({
    start(controller) {
      controller.enqueue(data as Uint8Array<ArrayBuffer>);
      controller.close();
    },
  });
}
