import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import type { BrandDto, ProductDto, ProductStockDto } from '../../../core/api/model';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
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
  imports: [Badge, ProductGallery],
  template: `
    @let p = product();
    <div class="ob-detail-body">
      <ob-product-gallery
        [productId]="p.productId ?? null"
        [model]="gallery()"
        [alt]="p.name ?? ''"
      />

      <div class="flex flex-col gap-2">
        <div class="flex flex-wrap items-center gap-1.5">
          <ob-badge [label]="kind()" [icon]="kindIcon()" />
          @if (category()) {
            <ob-badge [label]="category()" tone="neutral" [dot]="false" />
          }
          @if (p.storeInventory > 0) {
            <ob-badge [label]="'Còn ' + number(p.storeInventory) + ' ở cửa hàng'" tone="success" />
          } @else {
            <ob-badge label="Hết hàng ở cửa hàng" tone="warn" />
          }
        </div>
        <h3 class="ob-product-name" data-testid="detail-name">{{ p.name }}</h3>
        @if (byline(); as text) {
          <p class="ob-muted text-sm">{{ text }}</p>
        }
        <p class="ob-product-price" data-testid="detail-price">
          <span class="ob-tabular">{{ money(p.price) }}</span>
          <span class="ob-muted text-sm font-normal">VAT {{ plain(p.vat) }}%</span>
        </p>
      </div>

      <div class="ob-product-stats">
        <div class="ob-product-stat">
          <span class="ob-product-stat-label">Giá vốn</span>
          <span class="ob-product-stat-value">{{ money(p.costPrice) }}</span>
        </div>
        <div class="ob-product-stat">
          <span class="ob-product-stat-label">Tồn cửa hàng</span>
          <span class="ob-product-stat-value" [class.ob-tone-warn]="p.storeInventory <= 0">{{
            number(p.storeInventory)
          }}</span>
        </div>
        <div class="ob-product-stat">
          <span class="ob-product-stat-label">Toàn chuỗi</span>
          <span class="ob-product-stat-value">{{ number(p.inventory) }}</span>
        </div>
      </div>

      @for (section of sections(); track section.title) {
        <section>
          <h4 class="ob-section-title">{{ section.title }}</h4>
          <dl class="ob-detail-grid">
            @for (field of section.fields; track field.label) {
              <div [class.ob-wide]="field.wide">
                <dt>{{ field.label }}</dt>
                <dd [class.whitespace-pre-line]="field.wide">{{ field.value || '—' }}</dd>
              </div>
            }
          </dl>
        </section>
      }

      <section>
        <h4 class="ob-section-title">Tồn kho theo cửa hàng</h4>
        @if (stockError()) {
          <p class="ob-callout ob-callout-danger text-sm">
            <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
            <span>Không tải được tồn kho theo cửa hàng.</span>
          </p>
        } @else if (stock(); as rows) {
          @if (rows.length === 0) {
            <p class="ob-note">Chưa có cửa hàng nào có sản phẩm này.</p>
          } @else {
            <ul class="ob-store-stock" aria-label="Tồn kho theo cửa hàng">
              @for (row of rows; track row.storeId) {
                <li class="ob-store-card">
                  <div class="flex items-start justify-between gap-2">
                    <span class="flex min-w-0 items-center gap-2 font-medium">
                      <i class="pi pi-shop ob-muted" aria-hidden="true"></i>
                      <span class="truncate">{{ row.storeName ?? row.storeId }}</span>
                    </span>
                    @if (row.onHand <= 0) {
                      <ob-badge label="Hết hàng" tone="danger" />
                    } @else if (row.onHand <= row.minQuantity) {
                      <ob-badge label="Dưới mức tối thiểu" tone="warn" />
                    }
                  </div>
                  <div class="flex items-baseline gap-1.5">
                    <span class="ob-store-qty">{{ number(row.onHand) }}</span>
                    <span class="ob-muted text-sm">bán được</span>
                  </div>
                  <span class="ob-store-bar" aria-hidden="true">
                    <span
                      class="ob-store-fill"
                      [class.ob-store-fill-low]="row.onHand <= row.minQuantity"
                      [style.width.%]="share(row.onHand)"
                    ></span>
                  </span>
                  <dl class="ob-store-meta">
                    <div>
                      <dt>Hàng lỗi</dt>
                      <dd>{{ number(row.damaged) }}</dd>
                    </div>
                    <div>
                      <dt>Tối thiểu</dt>
                      <dd>{{ number(row.minQuantity) }}</dd>
                    </div>
                  </dl>
                </li>
              }
            </ul>
          }
        } @else {
          <div class="ob-store-stock" aria-busy="true">
            <span class="ob-skeleton h-24"></span>
            <span class="ob-skeleton h-24"></span>
          </div>
          <span class="ob-sr-only">Đang tải...</span>
        }
      </section>
    </div>
  `,
  styles: `
    .ob-product-name {
      color: var(--ob-text-primary);
      font-size: var(--ob-text-lg);
      font-weight: 650;
      letter-spacing: -0.01em;
      line-height: 1.35;
    }
    .ob-product-price {
      display: flex;
      align-items: baseline;
      gap: 0.5rem;
      color: var(--ob-text-primary);
      font-size: var(--ob-text-xl);
      font-weight: 700;
    }
    .ob-product-stats {
      display: grid;
      grid-template-columns: repeat(3, minmax(0, 1fr));
      overflow: hidden;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface-muted);
    }
    .ob-product-stat {
      display: flex;
      flex-direction: column;
      gap: 0.15rem;
      padding: 0.75rem 0.9rem;
    }
    .ob-product-stat + .ob-product-stat {
      border-left: 1px solid var(--ob-border);
    }
    .ob-product-stat-label {
      color: var(--ob-text-secondary);
      font-size: var(--ob-text-xs);
    }
    .ob-product-stat-value {
      font-size: var(--ob-text-md);
      font-weight: 650;
      font-variant-numeric: tabular-nums;
      white-space: nowrap;
    }
    .ob-store-stock {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(13rem, 1fr));
      gap: 0.75rem;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .ob-store-card {
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
      padding: 0.875rem 1rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-lg);
      background: var(--ob-surface);
      box-shadow: var(--ob-shadow-xs);
      font-size: var(--ob-text-sm);
    }
    .ob-store-qty {
      font-size: var(--ob-text-xl);
      font-weight: 700;
      font-variant-numeric: tabular-nums;
      line-height: 1.1;
    }
    .ob-store-bar {
      display: block;
      height: 0.375rem;
      overflow: hidden;
      border-radius: var(--ob-radius-full);
      background: var(--ob-surface-muted);
    }
    .ob-store-fill {
      display: block;
      height: 100%;
      border-radius: inherit;
      background: var(--ob-success);
    }
    .ob-store-fill-low {
      background: var(--ob-warning);
    }
    .ob-store-meta {
      display: flex;
      gap: 1.25rem;
      margin: 0;
    }
    .ob-store-meta div {
      display: flex;
      gap: 0.35rem;
    }
    .ob-store-meta dt {
      color: var(--ob-text-secondary);
    }
    .ob-store-meta dd {
      margin: 0;
      font-weight: 600;
      font-variant-numeric: tabular-nums;
    }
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
  protected readonly kindIcon = computed(() =>
    this.product().kind === 'STATIONERY' ? 'pi-pencil' : 'pi-book',
  );
  protected readonly category = computed(() => categoryOf(this.product()));
  protected readonly sections = computed(() => productSections(this.product(), this.brands()));
  /** Tác giả · nhà xuất bản (sách) hoặc thương hiệu (văn phòng phẩm) dưới tên. */
  protected readonly byline = computed(() => {
    const p = this.product();
    if (p.book) {
      return [p.book.author, p.book.publisher].filter((x) => !!x?.trim()).join(' · ');
    }
    const item = p.stationery;
    if (item) {
      const brand = this.brands().find((b) => b.brandId === item.brandId);
      return item.brandName ?? brand?.name ?? '';
    }
    return '';
  });
  /** Thanh tồn của một cửa hàng so với cửa hàng tồn nhiều nhất. */
  private readonly maxOnHand = computed(() =>
    Math.max(0, ...(this.stock() ?? []).map((row) => row.onHand)),
  );

  protected share(onHand: number): number {
    const max = this.maxOnHand();
    return max > 0 ? Math.max(0, Math.min(100, (onHand / max) * 100)) : 0;
  }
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
