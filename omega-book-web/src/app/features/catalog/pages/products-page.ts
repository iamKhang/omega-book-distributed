import { ChangeDetectionStrategy, Component, computed, inject, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DrawerModule } from 'primeng/drawer';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TooltipModule } from 'primeng/tooltip';

import { CanDirective } from '../../../core/access/can.directive';
import type { ProductDto, ProductKind } from '../../../core/api/model';
import { formatMoney, formatNumber } from '../../../shared/pipes/format';
import { Badge } from '../../../shared/ui/badge';
import { ListRow, ListView } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { ProductImage } from '../../../shared/ui/product-image';
import { PRODUCT_KINDS, labelOf } from '../../../shared/utils/catalog-labels';
import { ImportWizard } from '../components/import-wizard';
import { ProductDetail } from '../components/product-detail';
import { ProductEditor } from '../components/product-editor';
import { ExportChoice, ProductExportDialog } from '../components/product-export-dialog';
import { ProductFilters, categoriesOf, categoryOf } from '../data/product-search';
import { ProductsStore } from '../data/products.store';

/**
 * Màn hình Sản phẩm (ProductsView của máy quầy). Quyền: xem cho mọi nhân viên; thêm, sửa cần
 * PRODUCT_EDIT; nhập từ Excel cần PRODUCT_IMPORT (ở bất kì cửa hàng nào, như Action.permitted).
 */
@Component({
  selector: 'ob-products-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    CheckboxModule,
    ConfirmDialogModule,
    DrawerModule,
    SelectModule,
    TableModule,
    TooltipModule,
    Badge,
    CanDirective,
    ListRow,
    ListView,
    PageHeader,
    ProductImage,
    ImportWizard,
    ProductDetail,
    ProductEditor,
    ProductExportDialog,
  ],
  providers: [ProductsStore, ConfirmationService],
  templateUrl: './products-page.html',
  styles: `
    .ob-product-thumb {
      width: 2.75rem;
      height: 2.75rem;
      border: 1px solid var(--ob-border);
      border-radius: var(--ob-radius-md);
      background: var(--ob-surface-muted);
    }
    .ob-product-thumb ::ng-deep .pi {
      font-size: 1.1rem;
    }
  `,
})
export class ProductsPage {
  protected readonly store = inject(ProductsStore);
  protected readonly list = this.store.list;
  private readonly editor = viewChild.required(ProductEditor);
  private readonly exporter = viewChild.required(ProductExportDialog);
  private readonly importer = viewChild.required(ImportWizard);

  protected readonly kinds = [{ label: 'Tất cả loại', value: null }, ...PRODUCT_KINDS];
  protected readonly categories = computed(() => [
    { label: 'Tất cả danh mục', value: null },
    ...categoriesOf(this.list.filters().kind),
  ]);
  protected readonly brandOptions = computed(() => [
    { label: 'Mọi thương hiệu', value: null },
    ...this.store.brands().map((b) => ({ label: b.name ?? '', value: b.brandId ?? null })),
  ]);

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly categoryOf = categoryOf;
  protected readonly kindOf = (product: ProductDto) => labelOf(PRODUCT_KINDS, product.kind);
  /** Mã sản phẩm và mã quét (ISBN hoặc mã vạch) dưới tên. */
  protected readonly codeLine = (product: ProductDto) =>
    [product.productId, product.isbn || product.barcode].filter(Boolean).join(' · ');

  protected setKind(kind: ProductKind | null): void {
    void this.list.setFilters({ kind, category: null } as Partial<ProductFilters>);
  }

  protected setFilter(patch: Partial<ProductFilters>): void {
    void this.list.setFilters(patch);
  }

  protected openCreate(): void {
    this.editor().open(null);
  }

  protected openEdit(product: ProductDto): void {
    this.editor().open(product);
  }

  protected openExport(): void {
    const filters = this.list.filters();
    this.exporter().open(filters.kind, filters.category);
  }

  protected async exportTo(choice: ExportChoice): Promise<void> {
    const count = await this.store.exportProducts(choice.kind, choice.category);
    if (count >= 0) {
      this.exporter().close();
    }
  }

  protected openImport(): void {
    this.importer().open();
  }

  protected importClosed(createdAny: boolean): void {
    if (createdAny) {
      void this.list.reload();
    }
  }

  protected onSaved(event: { product: ProductDto; created: boolean }): void {
    void this.store.saved(event.product, event.created);
  }
}
