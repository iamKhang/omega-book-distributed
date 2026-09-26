import type { StoreDto } from '../../../core/api/model';

/** Nơi áp dụng đang chọn: toàn chuỗi, hoặc các cửa hàng đánh dấu. */
export interface StoreChoice {
  readonly allStores: boolean;
  readonly storeIds: readonly string[];
}

/** Cửa hàng đang hoạt động, cộng các cửa hàng đã chọn từ trước (Staff.operating của máy quầy). */
export function operating(stores: readonly StoreDto[], keep: readonly string[] = []): StoreDto[] {
  return stores.filter((s) => s.active !== false || (!!s.storeId && keep.includes(s.storeId)));
}

/** Có quyền ở mọi cửa hàng của danh sách (danh sách rỗng: không). */
export function everyStore(
  stores: readonly StoreDto[],
  allowed: (storeId: string | undefined) => boolean,
): boolean {
  return stores.length > 0 && stores.every((s) => allowed(s.storeId));
}

/**
 * Mặc định khi tạo mới (StorePicker.defaults): có quyền ở mọi cửa hàng thì toàn chuỗi, không thì
 * chọn sẵn cửa hàng gốc nếu có quyền ở đó.
 */
export function defaultChoice(
  stores: readonly StoreDto[],
  allowed: (storeId: string | undefined) => boolean,
  home: string | null,
): StoreChoice {
  if (everyStore(stores, allowed)) {
    return { allStores: true, storeIds: [] };
  }
  const homeListed = !!home && stores.some((s) => s.storeId === home);
  return { allStores: false, storeIds: homeListed && allowed(home!) ? [home!] : [] };
}

/** Cửa hàng chọn để gửi máy chủ (toàn chuỗi: rỗng). */
export function chosenIds(choice: StoreChoice): string[] {
  return choice.allStores ? [] : [...choice.storeIds];
}

/** Tên các cửa hàng đã chọn theo thứ tự danh sách (để viết câu xem trước). */
export function chosenNames(choice: StoreChoice, stores: readonly StoreDto[]): string[] {
  if (choice.allStores) {
    return [];
  }
  return stores
    .filter((s) => !!s.storeId && choice.storeIds.includes(s.storeId))
    .map((s) => s.name ?? s.storeId!);
}
