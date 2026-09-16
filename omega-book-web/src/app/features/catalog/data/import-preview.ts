import type {
  ProductImportDto,
  ProductImportRowDto,
  ProductImportStatus,
  ProductKind,
} from '../../../core/api/model';
import { formatDate, formatMoney } from '../../../shared/pipes/format';

/**
 * Cách trình nhập sản phẩm từ Excel trình bày kết quả kiểm tra của máy chủ (ImportPreview của
 * client-core và chữ của ImportWizard máy quầy): trạng thái từng dòng, thông báo theo cột, bộ lọc,
 * câu tóm tắt, câu hỏi xác nhận.
 */
export const BOOK_SHEET = 'Sach';
export const STATIONERY_SHEET = 'VanPhongPham';
/** Dung lượng tối đa của file nhập (như máy chủ, OmegaBookApi.MAX_IMPORT_FILE_BYTES). */
export const MAX_IMPORT_FILE_BYTES = 50 * 1024 * 1024;
const ROW_KEY = 'row';

export type RowStatus = 'OK' | 'WARNING' | 'ERROR' | 'SKIPPED' | 'CREATED' | 'FAILED';

const STATUS_LABELS: Record<RowStatus, string> = {
  OK: 'Hợp lệ',
  WARNING: 'Cảnh báo',
  ERROR: 'Lỗi',
  SKIPPED: 'Bỏ qua',
  CREATED: 'Đã thêm',
  FAILED: 'Lỗi khi ghi',
};

export type ImportFilter = 'ALL' | 'VALID' | 'ERRORS' | 'WARNINGS' | 'SKIPPED';

export const FILTERS: readonly { value: ImportFilter; label: string; tone: string }[] = [
  { value: 'ALL', label: 'Tất cả', tone: 'accent' },
  { value: 'VALID', label: 'Hợp lệ (sẽ nhập)', tone: 'success' },
  { value: 'ERRORS', label: 'Lỗi', tone: 'danger' },
  { value: 'WARNINGS', label: 'Cảnh báo', tone: 'warn' },
  { value: 'SKIPPED', label: 'Bỏ qua (đã có)', tone: 'secondary' },
];

/** Tiêu đề cột theo khoá (ProductImportColumn.header), theo loại. */
const HEADERS: Record<ProductKind, Record<string, string>> = {
  BOOK: {
    isbn: 'ISBN',
    barcode: 'Mã vạch',
    name: 'Tên sách',
    author: 'Tác giả',
    publisher: 'Nhà xuất bản',
    publishYear: 'Năm xuất bản',
    pageQuantity: 'Số trang',
    cover: 'Loại bìa',
    language: 'Ngôn ngữ',
    translator: 'Dịch giả',
    description: 'Tóm tắt',
    origin: 'Nguồn gốc',
    category: 'Thể loại',
    price: 'Giá bìa',
    vat: 'VAT (%)',
    images: 'Ảnh',
  },
  STATIONERY: {
    barcode: 'Mã vạch',
    name: 'Tên sản phẩm',
    type: 'Loại',
    brand: 'Thương hiệu',
    color: 'Màu sắc',
    material: 'Chất liệu',
    origin: 'Xuất xứ',
    weight: 'Trọng lượng (g)',
    price: 'Giá bán',
    vat: 'VAT (%)',
    images: 'Ảnh',
  },
};

type Messages = Record<string, string[] | undefined> | undefined;

function hasMessages(messages: Messages): boolean {
  return !!messages && Object.values(messages).some((list) => !!list && list.length > 0);
}

export function rowStatus(row: ProductImportRowDto): RowStatus {
  switch (row.outcome) {
    case 'CREATE':
      return hasMessages(row.warnings as Messages) ? 'WARNING' : 'OK';
    case 'SKIP':
      return 'SKIPPED';
    case 'CREATED':
      return 'CREATED';
    case 'FAILED':
      return 'FAILED';
    default:
      return 'ERROR';
  }
}

export function isErrorStatus(status: RowStatus): boolean {
  return status === 'ERROR' || status === 'FAILED';
}

export function accepts(filter: ImportFilter, row: ProductImportRowDto): boolean {
  const status = rowStatus(row);
  switch (filter) {
    case 'ALL':
      return true;
    case 'VALID':
      return status === 'OK' || status === 'WARNING' || status === 'CREATED';
    case 'ERRORS':
      return isErrorStatus(status);
    case 'WARNINGS':
      return hasMessages(row.warnings as Messages);
    case 'SKIPPED':
      return status === 'SKIPPED';
  }
}

/** Chữ ở cột trạng thái: dòng bỏ qua ghi rõ sản phẩm đã có, dòng đã thêm ghi mã mới. */
export function statusText(row: ProductImportRowDto): string {
  const status = rowStatus(row);
  if (status === 'SKIPPED' && row.productId) {
    return `Bỏ qua - Đã có ${row.productId}`;
  }
  if (status === 'CREATED' && row.productId) {
    return `Đã thêm ${row.productId}`;
  }
  return STATUS_LABELS[status];
}

export function statusTone(status: RowStatus): 'success' | 'warn' | 'danger' | 'secondary' {
  switch (status) {
    case 'OK':
    case 'CREATED':
      return 'success';
    case 'WARNING':
      return 'warn';
    case 'ERROR':
    case 'FAILED':
      return 'danger';
    case 'SKIPPED':
      return 'secondary';
  }
}

export function importStatusLabel(status: ProductImportStatus | undefined): string {
  switch (status) {
    case 'VALIDATED':
      return 'Chờ nhập';
    case 'COMMITTED':
      return 'Đã nhập';
    case 'EXPIRED':
      return 'Đã hết hạn';
    case 'CANCELLED':
      return 'Đã huỷ';
    default:
      return '';
  }
}

export function importStatusTone(
  status: ProductImportStatus | undefined,
): 'info' | 'success' | 'secondary' {
  return status === 'VALIDATED' ? 'info' : status === 'COMMITTED' ? 'success' : 'secondary';
}

function cells(row: ProductImportRowDto): Record<string, string | undefined> {
  return (row.cells ?? {}) as Record<string, string | undefined>;
}

/** ISBN hoặc mã vạch đã đọc của dòng. */
export function code(row: ProductImportRowDto): string {
  const isbn = cells(row)['isbn'];
  const barcode = cells(row)['barcode'];
  if (isbn && isbn.trim()) {
    return barcode && barcode.trim() ? `${isbn} / ${barcode}` : isbn;
  }
  return barcode ?? '';
}

/** Giá như đã đọc; số nguyên thì định dạng tiền cho dễ đọc. */
export function priceText(row: ProductImportRowDto): string {
  const value = cells(row)['price'] ?? '';
  return /^\d{1,12}$/.test(value) ? formatMoney(Number(value)) : value;
}

export function columnName(kind: ProductKind | undefined, key: string): string {
  if (!key || key === ROW_KEY) {
    return 'Dòng';
  }
  if (kind) {
    return HEADERS[kind][key] ?? key;
  }
  return HEADERS.BOOK[key] ?? HEADERS.STATIONERY[key] ?? key;
}

/** Lỗi rồi cảnh báo của dòng, mỗi thông báo một dòng dạng "Lỗi - Tên cột: nội dung". */
export function messages(row: ProductImportRowDto): string[] {
  const lines: string[] = [];
  const add = (all: Messages, kind: string) => {
    for (const [key, list] of Object.entries(all ?? {})) {
      for (const message of list ?? []) {
        lines.push(`${kind} - ${columnName(row.kind, key)}: ${message}`);
      }
    }
  };
  add(row.errors as Messages, 'Lỗi');
  add(row.warnings as Messages, 'Cảnh báo');
  return lines;
}

export function messageSummary(row: ProductImportRowDto): string {
  return messages(row).join('; ');
}

/** Các dòng của một sheet khớp bộ lọc, theo thứ tự trong file. */
export function rowsOf(
  result: ProductImportDto | null,
  sheet: string,
  filter: ImportFilter,
): ProductImportRowDto[] {
  return (result?.rows ?? []).filter((row) => row.sheet === sheet && accepts(filter, row));
}

/** Số dòng (cả hai sheet) của từng bộ lọc. */
export function counts(result: ProductImportDto | null): Record<ImportFilter, number> {
  const all = result?.rows ?? [];
  const value = {} as Record<ImportFilter, number>;
  for (const filter of FILTERS) {
    value[filter.value] = all.filter((row) => accepts(filter.value, row)).length;
  }
  return value;
}

/** Câu tóm tắt dưới tên file. */
export function summary(result: ProductImportDto): string {
  if (result.status === 'COMMITTED') {
    let text = `${result.totalRows} dòng có dữ liệu: đã thêm ${result.createdRows} sản phẩm`;
    if (result.failedRows > 0) {
      text += `, ${result.failedRows} dòng lỗi khi ghi`;
    }
    return `${text}, ${result.errorRows} dòng lỗi, ${result.skippedRows} dòng bỏ qua`;
  }
  return `${result.totalRows} dòng có dữ liệu: ${result.validRows} hợp lệ (${result.warningRows} có cảnh báo), ${result.errorRows} lỗi, ${result.skippedRows} bỏ qua vì đã có sản phẩm`;
}

export function hasErrors(result: ProductImportDto | null): boolean {
  return !!result && (result.errorRows > 0 || result.failedRows > 0);
}

/** Bấm "Nhập" được: lần nhập còn chờ ghi và có dòng hợp lệ. */
export function committable(result: ProductImportDto | null): boolean {
  return !!result && result.status === 'VALIDATED' && result.validRows > 0;
}

const nf = new Intl.NumberFormat('vi-VN');

export function hint(result: ProductImportDto): string {
  const parts: string[] = [];
  if (result.status === 'VALIDATED' && result.expiresAt) {
    parts.push(
      `Chưa thêm sản phẩm nào. Kết quả kiểm tra giữ tới ${formatDate(result.expiresAt, 'datetime')}`,
    );
  }
  if (result.status === 'EXPIRED') {
    parts.push('Lần kiểm tra đã hết hạn, hãy tải file lên lại.');
  }
  if (result.status === 'CANCELLED') {
    parts.push('Lần kiểm tra đã bị huỷ, không sản phẩm nào được thêm.');
  }
  if (result.sameFileImportId) {
    parts.push(
      `Lưu ý: đúng file này đã được nhập ở lần ${result.sameFileImportId} (các dòng đã thêm khi đó sẽ bị bỏ qua)`,
    );
  }
  return parts.join('  ·  ');
}

export function resultText(result: ProductImportDto): string {
  let message = `Đã thêm ${nf.format(result.createdRows)} sản phẩm.`;
  if (result.failedRows > 0) {
    message += ` ${result.failedRows} dòng lỗi khi ghi (ví dụ ISBN vừa được dùng cho sản phẩm khác).`;
  }
  if (hasErrors(result)) {
    message += ' Bấm "Tải file lỗi" để lấy các dòng lỗi, sửa rồi tải lên lại.';
  }
  return message;
}

export function confirmText(result: ProductImportDto): string {
  let message = `Thêm ${nf.format(result.validRows)} sản phẩm mới từ file ${result.fileName}?`;
  if (result.warningRows > 0) {
    message += `\n${result.warningRows} dòng có cảnh báo (có thể trùng sản phẩm đã có) vẫn được thêm.`;
  }
  if (result.errorRows + result.skippedRows > 0) {
    message += `\nDòng lỗi (${result.errorRows}) và dòng bỏ qua (${result.skippedRows}) không được thêm.`;
  }
  return message;
}

export function errorFileName(result: ProductImportDto): string {
  const base = result.fileName ? result.fileName.replace(/\.xlsx$/i, '') : 'nhap-san-pham';
  return `${base}-loi.xlsx`;
}

/** "12,5 MB" (làm tròn lên một chữ số lẻ), như OmegaBookApi.megabytes. */
export function megabytes(bytes: number): string {
  const tenths = Math.ceil((bytes * 10) / (1024 * 1024));
  return `${(tenths / 10).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} MB`;
}

export function tooLarge(name: string, size: number): string {
  return `File ${name} nặng ${megabytes(size)}, tối đa ${megabytes(MAX_IMPORT_FILE_BYTES)}. Hãy chia thành nhiều file hoặc giảm dung lượng ảnh (ảnh lớn hơn 1.600 px không cần thiết).`;
}

/** Kiểm tra file trên máy trước khi gửi; `null` nếu gửi được. */
export function fileProblem(name: string, size: number): string | null {
  if (!name.toLowerCase().endsWith('.xlsx')) {
    return `File ${name} không phải file Excel .xlsx. Hãy dùng file mẫu (bấm "Tải file mẫu").`;
  }
  if (size > MAX_IMPORT_FILE_BYTES) {
    return tooLarge(name, size);
  }
  return null;
}

/** Lỗi cả file (thiếu cột, sai mẫu...): máy chủ nối các vấn đề bằng "; ". */
export function invalidFileText(message: string): string {
  return `File không đúng mẫu, chưa kiểm tra được dòng nào:\n• ${message.split('; ').join('\n• ')}`;
}

/** Chữ của nút ghi: "Nhập 12 dòng hợp lệ". */
export function commitTextFor(result: ProductImportDto | null): string {
  return committable(result)
    ? `Nhập ${nf.format(result!.validRows)} dòng hợp lệ`
    : 'Nhập dòng hợp lệ';
}
