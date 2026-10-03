import { HttpResponse } from '@angular/common/http';
import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { DocumentControllerService } from '../../core/api/endpoints/document-controller/document-controller.service';
import type { ExportColumn, ReportExportRequest, TableExportRequest } from '../../core/api/model';
import { silentErrors } from '../../core/errors/http-context';
import { saveResponse } from './files';

/** Một cột bảng Excel: tên và cách ghi số/ngày (mặc định chữ). */
export type ExcelColumn = ExportColumn;

/**
 * Xuất bảng ra Excel qua máy chủ (`POST /api/exports/table`): cùng mẫu file với máy quầy (tiêu
 * đề, người xuất, ngày giờ), web chỉ gửi dữ liệu đang có rồi tải file về.
 */
@Injectable({ providedIn: 'root' })
export class TableExporter {
  private readonly documents = inject(DocumentControllerService);
  private readonly document = inject(DOCUMENT);

  /** Lỗi được ném ra (không tự hiện thông báo): nơi gọi báo theo ngữ cảnh. */
  async save(request: TableExportRequest, fallbackName: string): Promise<void> {
    const response = (await firstValueFrom(
      this.documents.documentExportTable(request, {
        observe: 'response',
        context: silentErrors(),
      }),
    )) as HttpResponse<Blob>;
    saveResponse(response, fallbackName, this.document);
  }
}

/**
 * Xuất báo cáo thống kê ra Excel qua máy chủ (`POST /api/exports/report`): nhiều trang tính, định
 * dạng số theo cột, dòng tổng in đậm, các dòng phạm vi số liệu ở đầu, như ReportExcel của máy quầy.
 */
@Injectable({ providedIn: 'root' })
export class ReportExporter {
  private readonly documents = inject(DocumentControllerService);
  private readonly document = inject(DOCUMENT);

  /** Lỗi được ném ra (không tự hiện thông báo): nơi gọi báo theo ngữ cảnh. */
  async save(request: ReportExportRequest, fallbackName: string): Promise<void> {
    const response = (await firstValueFrom(
      this.documents.documentExportReport(request, {
        observe: 'response',
        context: silentErrors(),
      }),
    )) as HttpResponse<Blob>;
    saveResponse(response, fallbackName, this.document);
  }
}
