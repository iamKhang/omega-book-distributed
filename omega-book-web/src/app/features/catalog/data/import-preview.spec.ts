import { formatMoney } from '../../../shared/pipes/format';
import type { ProductImportDto, ProductImportRowDto } from '../../../core/api/model';
import {
  commitTextFor,
  confirmText,
  counts,
  errorFileName,
  fileProblem,
  hint,
  invalidFileText,
  megabytes,
  messages,
  priceText,
  resultText,
  rowStatus,
  rowsOf,
  statusText,
  summary,
} from './import-preview';

const ok: ProductImportRowDto = {
  sheet: 'Sach',
  rowNumber: 2,
  kind: 'BOOK',
  outcome: 'CREATE',
  name: 'Mắt biếc',
  cells: { isbn: '9786040000019', price: '120000' },
};
const warning: ProductImportRowDto = {
  ...ok,
  rowNumber: 3,
  warnings: { name: ['Giống sách SP11020002'] },
};
const error: ProductImportRowDto = {
  sheet: 'Sach',
  rowNumber: 4,
  kind: 'BOOK',
  outcome: 'ERROR',
  errors: { author: ['Chưa nhập tác giả'], row: ['Dòng lỗi'] },
  cells: { price: '12.5' },
};
const skipped: ProductImportRowDto = {
  sheet: 'VanPhongPham',
  rowNumber: 2,
  kind: 'STATIONERY',
  outcome: 'SKIP',
  productId: 'SP21010001',
  cells: { barcode: '8934974178637' },
};

const result: ProductImportDto = {
  importId: 'NK0001',
  fileName: 'sach.xlsx',
  status: 'VALIDATED',
  totalRows: 4,
  validRows: 2,
  warningRows: 1,
  errorRows: 1,
  skippedRows: 1,
  createdRows: 0,
  failedRows: 0,
  expiresAt: '2026-12-23T10:00:00',
  rows: [ok, warning, error, skipped],
};

describe('import-preview (như ImportPreview, ImportWizard)', () => {
  it('trạng thái, chữ trạng thái, thông báo theo cột', () => {
    expect(rowStatus(ok)).toBe('OK');
    expect(rowStatus(warning)).toBe('WARNING');
    expect(rowStatus(error)).toBe('ERROR');
    expect(statusText(skipped)).toBe('Bỏ qua - Đã có SP21010001');
    expect(statusText({ ...ok, outcome: 'CREATED', productId: 'SP9' })).toBe('Đã thêm SP9');
    expect(messages(error)).toEqual(['Lỗi - Tác giả: Chưa nhập tác giả', 'Lỗi - Dòng: Dòng lỗi']);
    expect(messages(warning)).toEqual(['Cảnh báo - Tên sách: Giống sách SP11020002']);
    expect(priceText(ok)).toBe(formatMoney(120000));
    expect(priceText(error)).toBe('12.5');
  });

  it('bộ lọc và số đếm', () => {
    expect(counts(result)).toEqual({ ALL: 4, VALID: 2, ERRORS: 1, WARNINGS: 1, SKIPPED: 1 });
    expect(rowsOf(result, 'Sach', 'ERRORS')).toEqual([error]);
    expect(rowsOf(result, 'VanPhongPham', 'ALL')).toEqual([skipped]);
  });

  it('câu tóm tắt, gợi ý, xác nhận, kết quả', () => {
    expect(summary(result)).toBe(
      '4 dòng có dữ liệu: 2 hợp lệ (1 có cảnh báo), 1 lỗi, 1 bỏ qua vì đã có sản phẩm',
    );
    expect(hint(result)).toBe('Chưa thêm sản phẩm nào. Kết quả kiểm tra giữ tới 23/12/2026 10:00');
    expect(confirmText(result)).toBe(
      'Thêm 2 sản phẩm mới từ file sach.xlsx?\n1 dòng có cảnh báo (có thể trùng sản phẩm đã có) vẫn được thêm.\nDòng lỗi (1) và dòng bỏ qua (1) không được thêm.',
    );
    const committed = { ...result, status: 'COMMITTED' as const, createdRows: 2 };
    expect(summary(committed)).toBe(
      '4 dòng có dữ liệu: đã thêm 2 sản phẩm, 1 dòng lỗi, 1 dòng bỏ qua',
    );
    expect(resultText(committed)).toBe(
      'Đã thêm 2 sản phẩm. Bấm "Tải file lỗi" để lấy các dòng lỗi, sửa rồi tải lên lại.',
    );
    expect(errorFileName(result)).toBe('sach-loi.xlsx');
    expect(commitTextFor(result)).toBe('Nhập 2 dòng hợp lệ');
  });

  it('kiểm tra file trên máy, lỗi cả file', () => {
    expect(fileProblem('a.xls', 10)).toBe(
      'File a.xls không phải file Excel .xlsx. Hãy dùng file mẫu (bấm "Tải file mẫu").',
    );
    expect(fileProblem('a.xlsx', 60 * 1024 * 1024)).toBe(
      'File a.xlsx nặng 60 MB, tối đa 50 MB. Hãy chia thành nhiều file hoặc giảm dung lượng ảnh (ảnh lớn hơn 1.600 px không cần thiết).',
    );
    expect(fileProblem('a.xlsx', 10)).toBeNull();
    expect(megabytes(12.45 * 1024 * 1024)).toBe('12,5 MB');
    expect(invalidFileText('Thiếu cột ISBN; Thiếu sheet Sach')).toBe(
      'File không đúng mẫu, chưa kiểm tra được dòng nào:\n• Thiếu cột ISBN\n• Thiếu sheet Sach',
    );
  });
});
