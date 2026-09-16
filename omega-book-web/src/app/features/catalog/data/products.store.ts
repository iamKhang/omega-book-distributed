import { HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withHooks,
  withMethods,
  withProps,
  withState,
} from '@ngrx/signals';
import { firstValueFrom } from 'rxjs';

import { AdminControllerService } from '../../../core/api/endpoints/admin-controller/admin-controller.service';
import { BrandControllerService } from '../../../core/api/endpoints/brand-controller/brand-controller.service';
import { ProductControllerService } from '../../../core/api/endpoints/product-controller/product-controller.service';
import type {
  BookCategory,
  BrandDto,
  CatalogLimitsDto,
  ProductDto,
  ProductKind,
  ProductStockDto,
  StationeryType,
} from '../../../core/api/model';
import { silentErrors } from '../../../core/errors/http-context';
import { Notifier } from '../../../core/errors/notifier';
import { describe, toProblem } from '../../../core/errors/problem';
import { formatNumber } from '../../../shared/pipes/format';
import { MAX_PAGE_SIZE, collectPages, toPage } from '../../../shared/utils/local-page';
import { PagedList } from '../../../shared/utils/paged-list';
import { PdfPrinter } from '../../../shared/utils/pdf-printer';
import { TableExporter } from '../../../shared/utils/table-export';
import { DEFAULT_LIMITS } from './image-check';
import { productTable } from './product-export';
import { NO_PRODUCT_FILTERS, ProductFilters, productParams } from './product-search';

interface ProductsState {
  brands: BrandDto[];
  limits: CatalogLimitsDto;
  /** Sản phẩm đang xem ở khung chi tiết. */
  selected: ProductDto | null;
  detailOpen: boolean;
  /** Tồn theo cửa hàng của sản phẩm đang xem; `null` khi đang tải hoặc lỗi. */
  stock: ProductStockDto[] | null;
  stockError: boolean;
  printing: boolean;
  exporting: boolean;
}

/**
 * Màn hình Sản phẩm (ProductsView của máy quầy): danh sách tìm theo tên/mã, lọc loại, danh mục,
 * thương hiệu, hết hàng; khung chi tiết với tồn kho theo cửa hàng; in tem mã vạch, xuất Excel.
 * Dữ liệu tham chiếu (thương hiệu, giới hạn ảnh) tải một lần khi mở màn hình.
 */
export const ProductsStore = signalStore(
  withState<ProductsState>({
    brands: [],
    limits: DEFAULT_LIMITS,
    selected: null,
    detailOpen: false,
    stock: null,
    stockError: false,
    printing: false,
    exporting: false,
  }),
  withProps(() => {
    const products = inject(ProductControllerService);
    return {
      _products: products,
      _brands: inject(BrandControllerService),
      _admin: inject(AdminControllerService),
      _notifier: inject(Notifier),
      _printer: inject(PdfPrinter),
      _exporter: inject(TableExporter),
      list: new PagedList<ProductDto, ProductFilters>(
        async (query, page, size) =>
          toPage(
            await firstValueFrom(
              products.productSearch(
                { ...productParams(query.text, query.filters), page, size },
                { context: silentErrors() },
              ),
            ),
          ),
        NO_PRODUCT_FILTERS,
      ),
    };
  }),
  withMethods((store) => {
    let stockRequest = 0;
    const loadStock = async (productId: string) => {
      const request = ++stockRequest;
      patchState(store, { stock: null, stockError: false });
      try {
        const stock = await firstValueFrom(
          store._products.productStock(productId, { context: silentErrors() }),
        );
        if (request === stockRequest) {
          patchState(store, { stock });
        }
      } catch {
        if (request === stockRequest) {
          patchState(store, { stockError: true });
        }
      }
    };
    return {
      async loadReference(): Promise<void> {
        const [brands, limits] = await Promise.allSettled([
          firstValueFrom(store._brands.brandList({}, { context: silentErrors() })),
          firstValueFrom(store._admin.adminCatalogLimits({ context: silentErrors() })),
        ]);
        patchState(store, {
          brands: brands.status === 'fulfilled' ? brands.value : [],
          limits: limits.status === 'fulfilled' ? limits.value : DEFAULT_LIMITS,
        });
      },

      /** Mở khung chi tiết (Enter hoặc bấm dòng). */
      open(product: ProductDto): void {
        patchState(store, { selected: product, detailOpen: true });
        void loadStock(product.productId!);
      },

      close(): void {
        patchState(store, { detailOpen: false });
      },

      /**
       * Sau khi thêm/sửa: thêm mới thì tìm theo mã mới để dòng hiện ra (Lists.searchNow), sửa thì
       * tải lại trang đang xem; khung chi tiết hiện bản mới.
       */
      async saved(product: ProductDto, created: boolean): Promise<void> {
        patchState(store, { selected: product, detailOpen: true });
        void loadStock(product.productId!);
        if (created) {
          await store.list.searchFor(product.productId!);
        } else {
          await store.list.reload();
        }
      },

      /** In tem mã vạch (PDF máy chủ dựng), như nút "In tem mã vạch" của máy quầy. */
      async printLabels(product: ProductDto): Promise<void> {
        if (store.printing()) {
          return;
        }
        patchState(store, { printing: true });
        try {
          await store._printer.print(
            `/api/products/${encodeURIComponent(product.productId!)}/barcode-labels`,
          );
        } catch (error) {
          // Lỗi HTTP đã được hiện bởi interceptor; còn lại (khung in) thì báo như máy quầy
          if (!(error instanceof HttpErrorResponse)) {
            store._notifier.error('Không thể tạo file mã vạch: ' + describe(toProblem(error)));
          }
        } finally {
          patchState(store, { printing: false });
        }
      },

      /** Xuất mọi sản phẩm thuộc loại, danh mục đã chọn (ProductExport); trả số sản phẩm. */
      async exportProducts(
        kind: ProductKind | null,
        category: BookCategory | StationeryType | null,
      ): Promise<number> {
        patchState(store, { exporting: true });
        try {
          const filters: ProductFilters = { ...NO_PRODUCT_FILTERS, kind, category };
          const params = productParams(null, filters);
          const all = await collectPages<ProductDto>(async (page) =>
            toPage(
              await firstValueFrom(
                store._products.productSearch(
                  { ...params, page, size: MAX_PAGE_SIZE },
                  { context: silentErrors() },
                ),
              ),
            ),
          );
          if (all.length === 0) {
            store._notifier.info('Không có sản phẩm nào thuộc loại đã chọn');
            return 0;
          }
          const table = productTable(all, kind, category);
          await store._exporter.save(table, table.fileName!);
          store._notifier.success(
            `Đã xuất ${formatNumber(all.length)} sản phẩm ra ${table.fileName}`,
          );
          return all.length;
        } catch (error) {
          store._notifier.problem(toProblem(error));
          return -1;
        } finally {
          patchState(store, { exporting: false });
        }
      },
    };
  }),
  withHooks({
    onInit(store) {
      void store.loadReference();
      void store.list.searchNow();
    },
  }),
);
