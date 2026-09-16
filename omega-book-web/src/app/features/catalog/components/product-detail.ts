import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';

import type { BrandDto, ProductDto, ProductStockDto } from '../../../core/api/model';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { BOOK_ORIGINS, PRODUCT_KINDS, labelOf } from '../../../shared/utils/catalog-labels';
import { plain } from '../../../shared/utils/inputs';
import { GalleryModel } from '../data/gallery';
import { categoryOf } from '../data/product-search';
import { ProductGallery } from './product-gallery';

/** Một dòng của bảng chi tiết; giá trị rỗng hiện "—". */
interface Field {
  readonly label: string;
  readonly value: string | null | undefined;
  readonly wide?: boolean;
}

/**
 * Chi tiết sản phẩm ở khung bên phải (ProductsView.detail của máy quầy): ảnh, loại, danh mục,
 * tình trạng tồn, giá, giá vốn, mã, chi tiết theo loại, tồn theo cửa hàng.
 */
@Component({
  selector: 'ob-product-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TableModule, TagModule, ProductGallery],
  template: `
    @let p = product();
    <div class="flex flex-col gap-4">
      <ob-product-gallery
        [productId]="p.productId ?? null"
        [model]="gallery()"
        [alt]="p.name ?? ''"
      />

      <div>
        <h3 class="text-lg font-semibold" data-testid="detail-name">{{ p.name }}</h3>
        <div class="mt-1 flex flex-wrap gap-1">
          <p-tag [value]="kind()" severity="info" />
          @if (category()) {
            <p-tag [value]="category()" severity="secondary" />
          }
          @if (p.storeInventory > 0) {
            <p-tag [value]="'Còn ' + number(p.storeInventory) + ' ở cửa hàng'" severity="success" />
          } @else {
            <p-tag value="Hết hàng ở cửa hàng" severity="warn" />
          }
        </div>
        <p class="mt-2 text-xl font-semibold" data-testid="detail-price">
          {{ money(p.price) }}
          <span class="ob-muted text-sm font-normal">VAT {{ plain(p.vat) }}%</span>
        </p>
      </div>

      <div class="ob-stat-row">
        <div class="ob-stat">
          <span class="ob-stat-value">{{ money(p.costPrice) }}</span>
          <span class="ob-stat-label">giá vốn</span>
        </div>
        <div class="ob-stat">
          <span class="ob-stat-value">{{ number(p.storeInventory) }}</span>
          <span class="ob-stat-label">tồn cửa hàng</span>
        </div>
        <div class="ob-stat">
          <span class="ob-stat-value">{{ number(p.inventory) }}</span>
          <span class="ob-stat-label">toàn chuỗi</span>
        </div>
      </div>

      @for (section of sections(); track section.title) {
        <section>
          <h4 class="ob-section-title">{{ section.title }}</h4>
          <dl class="ob-detail-grid">
            @for (field of section.fields; track field.label) {
              <div [class.ob-wide]="field.wide">
                <dt>{{ field.label }}</dt>
                <dd>{{ field.value || '—' }}</dd>
              </div>
            }
          </dl>
        </section>
      }

      <section>
        <h4 class="ob-section-title">Tồn kho theo cửa hàng</h4>
        @if (stockError()) {
          <p class="ob-note">Không tải được tồn kho theo cửa hàng.</p>
        } @else if (stock(); as rows) {
          @if (rows.length === 0) {
            <p class="ob-note">Chưa có cửa hàng nào có sản phẩm này.</p>
          } @else {
            <p-table [value]="rows" size="small" styleClass="text-sm">
              <ng-template #header>
                <tr>
                  <th>Cửa hàng</th>
                  <th class="text-right">Bán được</th>
                  <th class="text-right">Hàng lỗi</th>
                  <th class="text-right">Tối thiểu</th>
                </tr>
              </ng-template>
              <ng-template #body let-row>
                <tr>
                  <td>{{ row.storeName ?? row.storeId }}</td>
                  <td class="text-right">{{ number(row.onHand) }}</td>
                  <td class="text-right">{{ number(row.damaged) }}</td>
                  <td class="text-right">{{ number(row.minQuantity) }}</td>
                </tr>
              </ng-template>
            </p-table>
          }
        } @else {
          <p class="ob-note">Đang tải...</p>
        }
      </section>
    </div>
  `,
})
export class ProductDetail {
  readonly product = input.required<ProductDto>();
  readonly brands = input<BrandDto[]>([]);
  readonly stock = input<ProductStockDto[] | null>(null);
  readonly stockError = input(false);

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly plain = plain;

  protected readonly gallery = computed(() => new GalleryModel(this.product().imageIds ?? []));
  protected readonly kind = computed(() => labelOf(PRODUCT_KINDS, this.product().kind));
  protected readonly category = computed(() => categoryOf(this.product()));
  protected readonly sections = computed(() => productSections(this.product(), this.brands()));
}

/** Các nhóm thông tin của khung chi tiết. */
export function productSections(
  product: ProductDto,
  brands: readonly BrandDto[],
): { title: string; fields: Field[] }[] {
  const sections: { title: string; fields: Field[] }[] = [
    {
      title: 'Mã',
      fields: [
        { label: 'Mã sản phẩm', value: product.productId },
        { label: 'ISBN', value: product.isbn },
        { label: 'Mã vạch', value: product.barcode },
      ],
    },
  ];
  const book = product.book;
  if (book) {
    sections.push({
      title: 'Chi tiết sách',
      fields: [
        { label: 'Tác giả', value: book.author },
        { label: 'Nhà xuất bản', value: book.publisher },
        { label: 'Năm xuất bản', value: book.publishYear ? String(book.publishYear) : null },
        { label: 'Số trang', value: book.pageQuantity ? formatNumber(book.pageQuantity) : null },
        { label: 'Ngôn ngữ', value: book.language },
        { label: 'Dịch giả', value: book.translator },
        { label: 'Loại bìa', value: book.hardCover ? 'Bìa cứng' : 'Bìa mềm' },
        { label: 'Nguồn gốc', value: labelOf(BOOK_ORIGINS, book.origin) },
      ],
    });
    if (book.description?.trim()) {
      sections.push({
        title: 'Mô tả',
        fields: [{ label: 'Mô tả', value: book.description, wide: true }],
      });
    }
  }
  const item = product.stationery;
  if (item) {
    const brand = brands.find((b) => b.brandId === item.brandId);
    sections.push({
      title: 'Chi tiết văn phòng phẩm',
      fields: [
        { label: 'Thương hiệu', value: item.brandName ?? brand?.name ?? item.brandId },
        { label: 'Xuất xứ', value: item.origin },
        { label: 'Màu sắc', value: item.color },
        { label: 'Chất liệu', value: item.material },
        { label: 'Trọng lượng', value: item.weight ? `${plain(item.weight)} g` : null },
      ],
    });
  }
  return sections;
}
