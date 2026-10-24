import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';

import { AuthService } from '../../../core/auth/auth.service';
import { Badge } from '../../../shared/ui/badge';
import { PageHeader } from '../../../shared/ui/page-header';
import { Section } from '../../../shared/ui/section';
import { SaveBar } from '../../../shared/ui/save-bar';
import { ErrorState } from '../../../shared/ui/states';
import { CompanyStore } from '../data/company.store';
import { CompanyFormValue } from '../data/company-rules';

interface CompanyInput {
  readonly key: keyof CompanyFormValue;
  readonly id: string;
  readonly label: string;
  readonly placeholder: string;
  readonly hint?: string;
  readonly wide?: boolean;
}

/** Các ô theo thứ tự của CompanyInfoView (biểu mẫu hai cột, địa chỉ chiếm hai cột). */
const INPUTS: readonly CompanyInput[] = [
  {
    key: 'name',
    id: 'company-name',
    label: 'Tên doanh nghiệp',
    placeholder: 'Ví dụ: Omega Book',
    hint: 'In hoa ở đầu mọi phiếu',
  },
  {
    key: 'slogan',
    id: 'company-slogan',
    label: 'Khẩu hiệu',
    placeholder: 'Ví dụ: Hãy xem sách như là một loại Vitamin',
    hint: 'Dòng nghiêng dưới tên',
  },
  { key: 'taxCode', id: 'company-tax-code', label: 'Mã số thuế', placeholder: '10 hoặc 12 chữ số' },
  {
    key: 'hotline',
    id: 'company-hotline',
    label: 'Hotline',
    placeholder: 'Ví dụ: 1800 0000',
    hint: 'Dòng "Tổng đài góp ý/khiếu nại" cuối phiếu',
  },
  {
    key: 'address',
    id: 'company-address',
    label: 'Địa chỉ trụ sở',
    placeholder: 'Địa chỉ trụ sở',
    hint: 'In trên hoá đơn khi cửa hàng bán chưa có địa chỉ',
    wide: true,
  },
  { key: 'website', id: 'company-website', label: 'Website', placeholder: 'Ví dụ: omegabook.vn' },
  {
    key: 'receiptFooter',
    id: 'company-footer',
    label: 'Lời chào cuối hoá đơn',
    placeholder: 'Ví dụ: Cảm ơn quý khách. Hẹn gặp lại',
  },
];

/**
 * Quản trị hệ thống › Thông tin doanh nghiệp (CompanyInfoView của máy quầy): biểu mẫu và bản xem
 * trước đầu, cuối hoá đơn cập nhật theo từng phím gõ.
 */
@Component({
  selector: 'ob-company-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ButtonModule, InputTextModule, Badge, ErrorState, PageHeader, SaveBar, Section],
  providers: [CompanyStore],
  templateUrl: './company-page.html',
  styleUrl: './company-page.css',
})
export class CompanyPage {
  protected readonly store = inject(CompanyStore);
  protected readonly inputs = INPUTS;
  private readonly employee = inject(AuthService).employee;
  /** Tên cửa hàng mẫu trên bản xem trước (cửa hàng của người đang đăng nhập). */
  protected readonly storeName = computed(
    () => this.employee()?.storeName ?? 'Omega Book Nguyễn Văn Bảo',
  );

  constructor() {
    void this.store.load();
  }
}
