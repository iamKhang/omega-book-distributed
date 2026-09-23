/** Màu nhãn (severity của p-tag); `undefined` là màu nhấn. */
export type Tone = 'success' | 'info' | 'warn' | 'danger' | 'secondary' | 'contrast' | undefined;

/** Số tiền nổi bật của một chi tiết (khối `ob-money-box`): nhãn, số tiền, màu, dòng phụ. */
export interface Headline {
  readonly label: string;
  readonly amount: number;
  readonly tone: Tone;
  readonly caption: string;
}
