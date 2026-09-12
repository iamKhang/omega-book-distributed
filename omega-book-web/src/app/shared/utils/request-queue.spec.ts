import { describe, expect, it } from 'vitest';

import { RequestQueue } from './request-queue';

describe('RequestQueue', () => {
  it('chạy lần lượt, bỏ bước chưa chạy khi clearPending', async () => {
    const queue = new RequestQueue();
    const order: string[] = [];
    let release!: () => void;
    queue.submit(
      () =>
        new Promise<void>((resolve) => {
          order.push('a');
          release = resolve;
        }),
    );
    queue.submit(async () => {
      order.push('b');
    });
    expect(queue.busy()).toBe(true);
    queue.clearPending();
    queue.submit(async () => {
      order.push('c');
    });
    release();
    await queue.idle();
    expect(order).toEqual(['a', 'c']);
    expect(queue.busy()).toBe(false);
  });

  it('lỗi của một bước không dừng hàng đợi', async () => {
    const queue = new RequestQueue();
    const order: string[] = [];
    queue.submit(async () => {
      throw new Error('x');
    });
    queue.submit(async () => {
      order.push('ok');
    });
    await queue.idle();
    expect(order).toEqual(['ok']);
  });
});
