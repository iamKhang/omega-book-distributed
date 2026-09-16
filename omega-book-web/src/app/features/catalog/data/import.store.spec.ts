import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import type { ProductImportDto } from '../../../core/api/model';
import { IMPORT_ASK, ImportStore } from './import.store';

function preview(partial: Partial<ProductImportDto> = {}): ProductImportDto {
  return {
    importId: 'NK0001',
    fileName: 'a.xlsx',
    status: 'VALIDATED',
    totalRows: 2,
    validRows: 1,
    warningRows: 0,
    errorRows: 1,
    skippedRows: 0,
    createdRows: 0,
    failedRows: 0,
    rows: [
      { sheet: 'VanPhongPham', rowNumber: 2, kind: 'STATIONERY', outcome: 'CREATE' },
      { sheet: 'VanPhongPham', rowNumber: 3, kind: 'STATIONERY', outcome: 'ERROR' },
    ],
    ...partial,
  };
}

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('ImportStore (như ImportWizard)', () => {
  let http: HttpTestingController;
  let store: InstanceType<typeof ImportStore>;
  let answers: boolean[];
  let questions: string[];

  beforeEach(() => {
    answers = [];
    questions = [];
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        ImportStore,
        {
          provide: IMPORT_ASK,
          useValue: async (q: { header: string; message: string }) => {
            questions.push(`${q.header}: ${q.message}`);
            return answers.shift() ?? false;
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    store = TestBed.inject(ImportStore);
  });

  afterEach(() => http.verify());

  it('chặn file không phải .xlsx ngay trên máy', async () => {
    await store.upload(new File(['x'], 'a.csv'));
    expect(store.fileMessage()).toBe(
      'File a.csv không phải file Excel .xlsx. Hãy dùng file mẫu (bấm "Tải file mẫu").',
    );
    expect(store.step()).toBe('FILE');
  });

  it('lỗi cả file hiện ở bước 1, từng vấn đề một dòng', async () => {
    const done = store.upload(new File(['x'], 'a.xlsx'));
    http.expectOne('/api/product-imports').flush(
      {
        status: 400,
        title: 'x',
        code: 'IMPORT_FILE_INVALID',
        detail: 'Thiếu sheet Sach; Thiếu cột Giá',
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await done;
    expect(store.fileMessage()).toBe(
      'File không đúng mẫu, chưa kiểm tra được dòng nào:\n• Thiếu sheet Sach\n• Thiếu cột Giá',
    );
  });

  it('xem trước, sheet chỉ có văn phòng phẩm thì mở tab đó, nhập sau khi xác nhận', async () => {
    const done = store.upload(new File(['x'], 'a.xlsx'));
    http.expectOne('/api/product-imports').flush(preview());
    await done;
    expect(store.step()).toBe('PREVIEW');
    expect(store.sheet()).toBe('VanPhongPham');
    expect(store.counts().ERRORS).toBe(1);
    expect(store.committable()).toBe(true);

    // Không đồng ý thì không gửi gì
    await store.commit();
    expect(questions[0]).toBe(
      'Nhập sản phẩm: Thêm 1 sản phẩm mới từ file a.xlsx?\nDòng lỗi (1) và dòng bỏ qua (0) không được thêm.',
    );

    answers.push(true);
    const commit = store.commit();
    await flush();
    http
      .expectOne('/api/product-imports/NK0001/commit')
      .flush(preview({ status: 'COMMITTED', createdRows: 1 }));
    await commit;
    expect(store.step()).toBe('RESULT');
    expect(store.createdAny()).toBe(true);
  });

  it('đã ghi ở nơi khác thì tải lại kết quả', async () => {
    const done = store.upload(new File(['x'], 'a.xlsx'));
    http.expectOne('/api/product-imports').flush(preview());
    await done;
    answers.push(true);
    const commit = store.commit();
    await flush();
    http
      .expectOne('/api/product-imports/NK0001/commit')
      .flush(
        { status: 409, title: 'x', code: 'IMPORT_ALREADY_COMMITTED', detail: 'Đã ghi' },
        { status: 409, statusText: 'Conflict' },
      );
    await flush();
    http
      .expectOne({ method: 'GET', url: '/api/product-imports/NK0001' })
      .flush(preview({ status: 'COMMITTED', createdRows: 1 }));
    await commit;
    expect(store.notice()?.text).toBe('Lần nhập này đã được ghi rồi; đây là kết quả.');
  });

  it('đóng khi còn dòng hợp lệ: hỏi rồi huỷ ở nền', async () => {
    const done = store.upload(new File(['x'], 'a.xlsx'));
    http.expectOne('/api/product-imports').flush(preview());
    await done;
    expect(await store.mayClose()).toBe(false);
    expect(questions.at(-1)).toBe('Đóng: Chưa nhập 1 dòng hợp lệ. Đóng và huỷ lần kiểm tra này?');
    answers.push(true);
    expect(await store.mayClose()).toBe(true);
    http.expectOne({ method: 'DELETE', url: '/api/product-imports/NK0001' }).flush(null);
    expect(store.current()).toBeNull();
  });
});
