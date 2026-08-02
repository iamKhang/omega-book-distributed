package com.omegabook.client.report;

import java.awt.Dimension;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;

import com.formdev.flatlaf.FlatClientProperties;

/**
 * Ô số của màn hình thống kê: tên chỉ số, giá trị, dòng phụ (ví dụ tỉ lệ) và so sánh với kỳ trước (giá trị kỳ so
 * sánh, % tăng giảm tô xanh khi tốt lên, đỏ khi xấu đi).
 */
public final class KpiTile extends JPanel {

	private static final long serialVersionUID = 1L;

	private final JLabel lbl_title = new JLabel();
	private final JLabel lbl_value = new JLabel(" ");
	private final JLabel lbl_detail = new JLabel(" ");
	private final JLabel lbl_compare = new JLabel(" ");
	private final boolean higherIsBetter;

	/** @param higherIsBetter tăng là tốt (doanh thu) hay xấu (hàng trả) */
	public KpiTile(String title, boolean higherIsBetter) {
		this.higherIsBetter = higherIsBetter;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
		putClientProperty(FlatClientProperties.STYLE, "arc: 14; background: lighten($Panel.background,4%)");
		lbl_title.setText(title);
		lbl_title.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
		lbl_value.putClientProperty(FlatClientProperties.STYLE, "font: bold +6");
		lbl_detail.putClientProperty(FlatClientProperties.STYLE, "font: -1");
		add(lbl_title);
		add(lbl_value);
		add(lbl_detail);
		add(lbl_compare);
	}

	/** Xoá số liệu (đang tải hoặc tải lỗi). */
	public void clear() {
		show("", "");
		lbl_compare.setText(" ");
	}

	/** @param detail dòng phụ, rỗng nếu không có */
	public void show(String value, String detail) {
		lbl_value.setText(value == null || value.isEmpty() ? " " : value);
		lbl_detail.setText(detail == null || detail.isEmpty() ? " " : detail);
		lbl_compare.setText(" ");
		lbl_compare.putClientProperty(FlatClientProperties.STYLE, "font: -1");
	}

	/**
	 * So sánh với kỳ trước.
	 *
	 * @param previousText giá trị kỳ so sánh đã định dạng; {@code null} khi không so sánh
	 * @param change       % thay đổi ({@link ReportFormat#change}); {@code null} khi kỳ trước bằng 0
	 */
	public void compare(String previousText, Double change) {
		if (previousText == null) {
			lbl_compare.setText(" ");
			return;
		}
		String text = "Kỳ so sánh: " + previousText;
		String color = null;
		if (change != null) {
			text += "  " + ReportFormat.changeText(change);
			double rounded = Math.round(change * 10) / 10.0;
			if (rounded != 0) {
				color = (rounded > 0) == higherIsBetter ? "$Actions.Green" : "$Actions.Red";
			}
		}
		lbl_compare.setText(text);
		lbl_compare.putClientProperty(FlatClientProperties.STYLE,
				"font: -1" + (color == null ? "" : "; foreground: " + color));
	}

	/** Số tiền: hiện giá trị kỳ so sánh và % thay đổi; {@code previous = null}: không so sánh. */
	public void compareMoney(double current, Double previous) {
		compare(previous == null ? null : ReportFormat.money(previous), previous == null ? null
				: ReportFormat.change(current, previous));
	}

	/** Số đếm: hiện giá trị kỳ so sánh và % thay đổi; {@code previous = null}: không so sánh. */
	public void compareCount(long current, Long previous) {
		compare(previous == null ? null : ReportFormat.number(previous), previous == null ? null
				: ReportFormat.change(current, previous));
	}

	/**
	 * Tỉ lệ (%): hiện tỉ lệ kỳ so sánh và chênh lệch tính bằng điểm phần trăm (45% lên 48% là tăng 3 điểm, không
	 * phải tăng 6,7%); {@code previous = null}: không so sánh.
	 */
	public void compareRate(double current, Double previous) {
		if (previous == null) {
			compare(null, null);
			return;
		}
		double points = Math.round((current - previous) * 10) / 10.0;
		String text = "Kỳ so sánh: " + ReportFormat.percent(previous);
		String color = null;
		if (points != 0) {
			text += "  " + (points > 0 ? "\u25B2 " : "\u25BC ") + ReportFormat.decimal(Math.abs(points), 1) + " điểm %";
			color = (points > 0) == higherIsBetter ? "$Actions.Green" : "$Actions.Red";
		}
		lbl_compare.setText(text);
		lbl_compare.putClientProperty(FlatClientProperties.STYLE,
				"font: -1" + (color == null ? "" : "; foreground: " + color));
	}

	@Override
	public Dimension getMaximumSize() {
		return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
	}
}
