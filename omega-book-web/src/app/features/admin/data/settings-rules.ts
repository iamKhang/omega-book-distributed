import type { SystemSettingDto, SystemSettingKey } from '../../../core/api/model';

/** Số dòng một trang của thẻ "Lịch sử thay đổi" (SystemSettingsView.HISTORY_PAGE_SIZE). */
export const HISTORY_PAGE_SIZE = 50;

/** Đơn vị của từng tham số (SystemSettingKey.unit của máy chủ), để ghi giá trị trong lịch sử. */
export const SETTING_UNITS: Record<SystemSettingKey, string> = {
  RETURN_WINDOW_DAYS: 'ngày',
  REFUND_DAYS: 'ngày',
  MAX_DRAFTS_PER_EMPLOYEE: 'đơn',
  DRAFT_MAX_AGE_HOURS: 'giờ',
  VOUCHER_MAX_FAILED_ATTEMPTS: 'lần',
  VOUCHER_FAILED_WINDOW_MINUTES: 'phút',
  MAX_IMAGES_PER_PRODUCT: 'ảnh',
  MAX_IMAGE_MEGABYTES: 'MB',
  PETTY_CASH_APPROVAL_LIMIT: 'đ',
};

/** Id ô nhập của tham số: `setting-return-window-days` (như máy quầy). */
export function inputId(key: string | undefined): string {
  return 'setting-' + (key ?? '').toLowerCase().replace(/_/g, '-');
}

/** "Từ 0 đến 365 ngày · Mặc định 7 ngày". */
export function settingHint(s: SystemSettingDto): string {
  return `Từ ${s.min} đến ${s.max} ${s.unit ?? ''} · Mặc định ${s.defaultValue} ${s.unit ?? ''}`;
}

/** Số nguyên người dùng gõ (bỏ dấu chấm ngăn nghìn); trống hoặc sai → `null`. */
export function parseSetting(text: string | null | undefined): number | null {
  if (text === null || text === undefined || text.trim() === '') {
    return null;
  }
  const value = text.trim().replace(/\./g, '');
  if (!/^[+-]?\d+$/.test(value)) {
    return null;
  }
  const number = Number(value);
  return number >= -2147483648 && number <= 2147483647 ? number : null;
}

/** Lời nhắn nếu `text` không phải số trong giới hạn, `null` nếu hợp lệ. */
export function rangeError(s: SystemSettingDto, text: string): string | null {
  const value = parseSetting(text);
  if (value === null) {
    return 'Vui lòng nhập số nguyên';
  }
  return value < s.min || value > s.max
    ? `${s.label} phải từ ${s.min} đến ${s.max} ${s.unit ?? ''}`
    : null;
}

/** Các tham số đã sửa: giá trị hợp lệ (là số) khác giá trị đang áp dụng. */
export function changedSettings(
  current: readonly SystemSettingDto[],
  inputs: Readonly<Record<string, string>>,
): Record<string, number> {
  const changed: Record<string, number> = {};
  for (const s of current) {
    const value = parseSetting(inputs[s.key!]);
    if (value !== null && value !== s.value) {
      changed[s.key!] = value;
    }
  }
  return changed;
}

export function changesText(count: number): string {
  return count === 0 ? 'Không có thay đổi chưa lưu' : `${count} thay đổi chưa lưu`;
}

/** Danh sách "• tên: cũ → mới đơn vị" để xác nhận (SystemSettingsView.diffText). */
export function diffText(
  current: readonly SystemSettingDto[],
  changed: Readonly<Record<string, number>>,
): string {
  return current
    .filter((s) => s.key !== undefined && s.key in changed)
    .map((s) => `• ${s.label}: ${s.value} → ${changed[s.key!]} ${s.unit ?? ''}`)
    .join('\n');
}

/** Các tham số theo nhóm, giữ thứ tự máy chủ trả. */
export function groupSettings(
  settings: readonly SystemSettingDto[],
): { readonly group: string; readonly items: SystemSettingDto[] }[] {
  const groups: { group: string; items: SystemSettingDto[] }[] = [];
  for (const s of settings) {
    const name = s.group ?? '';
    let group = groups.find((g) => g.group === name);
    if (!group) {
      group = { group: name, items: [] };
      groups.push(group);
    }
    group.items.push(s);
  }
  return groups;
}

/** Giá trị cũ, mới trong lịch sử: trống thì "(mặc định)" ("(trống)" với thông tin doanh nghiệp); số kèm đơn vị. */
export function historyValue(key: string | undefined, value: string | undefined): string {
  if (value === undefined || value === null || value.trim() === '') {
    return key?.startsWith('COMPANY.') ? '(trống)' : '(mặc định)';
  }
  const unit = key ? SETTING_UNITS[key as SystemSettingKey] : undefined;
  return unit ? `${value} ${unit}` : value;
}
