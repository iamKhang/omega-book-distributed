import { DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import type { Chart, ChartConfiguration, ChartEvent, TooltipItem } from 'chart.js';

import { ThemeService } from '../../../core/layout/theme.service';
import { ChartSeries, ChartType, categories, chartSummary, drawable } from '../data/chart-data';
import { compactMoney, money, number } from '../data/report-format';

let ids = 0;

/**
 * Biểu đồ thống kê (ReportChart của máy quầy) vẽ bằng chart.js nạp lười: cột đứng theo thời gian
 * (cột kỳ so sánh màu nhạt bên cạnh), thanh ngang theo nhóm, thanh xếp chồng, biểu đồ tròn. Màu lấy
 * từ biến CSS của giao diện (đổi sáng/tối là vẽ lại). Không tắt hình động thì vẽ lại mỗi lần lọc rất
 * rối mắt, nên tắt.
 *
 * Trợ năng: khung vẽ có `role="img"` kèm câu tóm tắt; nút "Bảng số liệu" mở bảng các giá trị của
 * biểu đồ, nhóm bấm được (mở chứng từ) là nút bấm, dùng được bằng bàn phím và trình đọc màn hình.
 */
@Component({
  selector: 'ob-report-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (hasPoints()) {
      <div class="relative w-full" [style.height.px]="height()">
        <canvas
          #canvas
          role="img"
          [attr.aria-label]="summary()"
          [attr.data-testid]="testId()"
          [class.cursor-pointer]="clickable()"
        ></canvas>
      </div>
      <button
        type="button"
        class="ob-link mt-1 text-sm"
        [attr.aria-expanded]="showTable()"
        [attr.aria-controls]="tableId"
        (click)="showTable.set(!showTable())"
      >
        {{ showTable() ? 'Ẩn bảng số liệu' : 'Bảng số liệu' }}
      </button>
      @if (showTable()) {
        <table class="ob-mini-table mt-2" [id]="tableId" [attr.aria-label]="title()">
          <thead>
            <tr>
              <th scope="col">Nhóm</th>
              @for (s of series(); track $index) {
                <th scope="col" class="ob-num">{{ s.name }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (row of tableRows(); track $index) {
              <tr>
                <th scope="row" class="font-normal">
                  @if (clickable() && row.index >= 0) {
                    <button
                      type="button"
                      class="ob-link"
                      [attr.aria-label]="row.category + ': xem chứng từ'"
                      (click)="pick.emit(row.index)"
                    >
                      {{ row.category }}
                    </button>
                  } @else {
                    {{ row.category }}
                  }
                </th>
                @for (value of row.values; track $index) {
                  <td class="ob-num">{{ value }}</td>
                }
              </tr>
            }
          </tbody>
        </table>
      }
    } @else {
      <p class="ob-muted py-6 text-center text-sm">{{ emptyText() }}</p>
    }
  `,
})
export class ReportChart {
  readonly type = input<ChartType>('columns');
  readonly series = input.required<readonly ChartSeries[]>();
  /** Tên biểu đồ (câu tóm tắt cho trình đọc màn hình). */
  readonly title = input.required<string>();
  /** Giá trị là tiền (trục, bảng ghi ₫) hay số đếm. */
  readonly money = input(true);
  readonly emptyText = input('Không có số liệu');
  /** Bấm vào cột (hoặc nhóm trong bảng số liệu) phát `pick` với chỉ số dòng gốc. */
  readonly clickable = input(false);
  readonly testId = input<string | null>(null);

  readonly pick = output<number>();

  protected readonly tableId = `ob-chart-table-${++ids}`;
  protected readonly showTable = signal(false);
  private readonly canvas = viewChild<ElementRef<HTMLCanvasElement>>('canvas');
  private readonly theme = inject(ThemeService);
  private readonly document = inject(DOCUMENT);
  private chart: Chart | null = null;
  private drawing = 0;

  protected readonly hasPoints = computed(() => drawable(this.series(), this.type()));

  protected readonly height = computed(() => {
    const count = Math.max(0, ...this.series().map((s) => s.points.length));
    switch (this.type()) {
      case 'bars':
        return Math.max(200, 56 + count * 30);
      case 'pie':
        return 260;
      default:
        return 300;
    }
  });

  protected readonly summary = computed(() =>
    chartSummary(this.title(), this.series(), (v) => this.format(v)),
  );

  protected readonly tableRows = computed(() => {
    const series = this.series();
    return categories(series).map((category) => {
      const first = series[0]?.points.find((p) => p.category === category);
      return {
        category,
        index: first?.index ?? -1,
        values: series.map((s) => {
          const p = s.points.find((x) => x.category === category);
          return p ? this.format(p.value) : '';
        }),
      };
    });
  });

  constructor() {
    effect(() => {
      const canvas = this.canvas()?.nativeElement;
      const series = this.series();
      const type = this.type();
      this.theme.dark();
      void this.draw(canvas, series, type);
    });
    inject(DestroyRef).onDestroy(() => {
      this.drawing++;
      this.chart?.destroy();
      this.chart = null;
    });
  }

  private format(value: number): string {
    return this.money() ? money(value) : number(Math.round(value * 100) / 100);
  }

  private color(name: string, fallback: string): string {
    const value = getComputedStyle(this.document.documentElement).getPropertyValue(name).trim();
    return value || fallback;
  }

  private async draw(
    canvas: HTMLCanvasElement | undefined,
    series: readonly ChartSeries[],
    type: ChartType,
  ): Promise<void> {
    const request = ++this.drawing;
    this.chart?.destroy();
    this.chart = null;
    if (!canvas || !drawable(series, type)) {
      return;
    }
    const { Chart } = await import('./chart-setup');
    if (request !== this.drawing || !canvas.isConnected) {
      return;
    }
    try {
      this.chart = new Chart(canvas, this.config(series, type));
    } catch {
      // trình duyệt không vẽ được (môi trường kiểm thử không có canvas): còn bảng số liệu
      this.chart = null;
    }
  }

  private config(series: readonly ChartSeries[], type: ChartType): ChartConfiguration {
    const text = this.color('--ob-text-secondary', '#5b6270');
    const grid = this.color('--ob-border', '#e2e5ea');
    const accent = this.color('--ob-accent', '#304b8e');
    const compare = this.color('--ob-chart-compare', '#a5b4fc');
    const palette = [1, 2, 3, 4, 5, 6].map((i) => this.color(`--ob-chart-${i}`, accent));
    const labels = categories(series);
    const tooltip = {
      callbacks: {
        title: () => '',
        label: (item: TooltipItem<'bar' | 'pie'>) =>
          (series[item.datasetIndex]?.points[item.dataIndex]?.tooltip ?? '').split('\n'),
      },
    };
    const onClick = (_event: ChartEvent, elements: { index: number }[]) => {
      const element = elements[0];
      if (!this.clickable() || !element) {
        return;
      }
      const point = series[0]?.points[element.index];
      if (point && point.index >= 0) {
        this.pick.emit(point.index);
      }
    };
    if (type === 'pie') {
      const points = series[0]?.points ?? [];
      return {
        type: 'pie',
        data: {
          labels: points.map((p) => p.category),
          datasets: [
            {
              data: points.map((p) => p.value),
              backgroundColor: points.map((_, i) => palette[i % palette.length]),
              borderColor: this.color('--ob-surface', '#ffffff'),
            },
          ],
        },
        options: {
          animation: false,
          maintainAspectRatio: false,
          plugins: {
            legend: { position: 'right', labels: { color: text } },
            tooltip,
          },
        },
      };
    }
    const horizontal = type === 'bars';
    const stacked = type === 'stacked';
    const valueAxis = {
      beginAtZero: true,
      stacked,
      grid: { color: grid },
      ticks: {
        color: text,
        callback: (value: string | number) =>
          this.money() ? compactMoney(Number(value)) : number(Number(value)),
      },
    };
    const categoryAxis = { stacked, grid: { display: false }, ticks: { color: text } };
    return {
      type: 'bar',
      data: {
        labels,
        datasets: series.map((s, i) => ({
          label: s.name,
          data: labels.map((c) => s.points.find((p) => p.category === c)?.value ?? 0),
          backgroundColor: stacked ? palette[i % palette.length] : i === 0 ? accent : compare,
          borderRadius: 3,
          maxBarThickness: 48,
        })),
      },
      options: {
        animation: false,
        maintainAspectRatio: false,
        indexAxis: horizontal ? 'y' : 'x',
        onClick,
        onHover: (event, elements) => {
          const target = event.native?.target as HTMLElement | undefined;
          if (target) {
            target.style.cursor = this.clickable() && elements.length > 0 ? 'pointer' : 'default';
          }
        },
        scales: horizontal ? { x: valueAxis, y: categoryAxis } : { x: categoryAxis, y: valueAxis },
        plugins: {
          legend: { display: series.length > 1, labels: { color: text } },
          tooltip,
        },
      },
    };
  }
}
