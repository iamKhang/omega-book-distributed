/**
 * Phần chart.js dùng cho thống kê, tách riêng để nạp lười (`import('./chart-setup')`): chỉ đăng ký
 * các phần cần (cột, tròn, trục, chú thích), gói đầu của ứng dụng không chứa chart.js.
 */
import {
  ArcElement,
  BarController,
  BarElement,
  CategoryScale,
  Chart,
  Legend,
  LinearScale,
  PieController,
  Tooltip,
} from 'chart.js';

Chart.register(
  ArcElement,
  BarController,
  BarElement,
  CategoryScale,
  Legend,
  LinearScale,
  PieController,
  Tooltip,
);

export { Chart };
