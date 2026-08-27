package com.omegabook.client.report;

/**
 * So sánh một chỉ số với kỳ so sánh, dùng cho ô số liệu: giá trị kỳ so sánh đã định dạng, chữ thay đổi và hướng tốt /
 * xấu. Số tiền, số đếm so bằng % thay đổi; tỉ lệ (%) so bằng điểm phần trăm (45% lên 48% là tăng 3 điểm, không phải
 * tăng 6,7%). Làm tròn tới 0,1 trước khi xét tăng hay giảm (như bản Swing).
 *
 * @param previousText giá trị kỳ so sánh đã định dạng
 * @param changeText   chữ thay đổi, ví dụ "+12,5%", "−3 điểm %", "0%"; rỗng khi không tính được (kỳ trước bằng 0)
 * @param direction    tăng, giảm hay không đổi (sau khi làm tròn); {@code null} khi không tính được
 * @param better       {@code true} tốt lên, {@code false} xấu đi, {@code null} không đổi hoặc không tính được
 */
public record ReportDelta(String previousText, String changeText, Direction direction, Boolean better) {

	/** Chiều thay đổi. */
	public enum Direction {
		UP, DOWN, FLAT
	}

	/** Số tiền; {@code previous = null}: không so sánh. */
	public static ReportDelta money(double current, Double previous, boolean higherIsBetter) {
		return previous == null ? null
				: percent(ReportFormat.money(previous), ReportFormat.change(current, previous), higherIsBetter);
	}

	/** Số đếm; {@code previous = null}: không so sánh. */
	public static ReportDelta count(long current, Long previous, boolean higherIsBetter) {
		return previous == null ? null
				: percent(ReportFormat.number(previous), ReportFormat.change(current, previous), higherIsBetter);
	}

	/** Số thập phân (ví dụ số lượng / hoá đơn), {@code digits} chữ số sau dấu phẩy. */
	public static ReportDelta decimal(double current, Double previous, int digits, boolean higherIsBetter) {
		return previous == null ? null
				: percent(ReportFormat.decimal(previous, digits), ReportFormat.change(current, previous),
						higherIsBetter);
	}

	/** Tỉ lệ (%): chênh lệch tính bằng điểm phần trăm. */
	public static ReportDelta rate(double current, Double previous, boolean higherIsBetter) {
		if (previous == null) {
			return null;
		}
		double points = Math.round((current - previous) * 10) / 10.0;
		String text = points == 0 ? "0 điểm %"
				: (points > 0 ? "+" : "−") + ReportFormat.decimal(Math.abs(points), 1) + " điểm %";
		return new ReportDelta(ReportFormat.percent(previous), text, direction(points), better(points, higherIsBetter));
	}

	/**
	 * % thay đổi đã tính sẵn.
	 *
	 * @param change % thay đổi, {@code null} khi kỳ trước bằng 0
	 */
	public static ReportDelta percent(String previousText, Double change, boolean higherIsBetter) {
		if (change == null) {
			return new ReportDelta(previousText, "", null, null);
		}
		double rounded = Math.round(change * 10) / 10.0;
		String text = rounded == 0 ? "0%"
				: (rounded > 0 ? "+" : "−") + ReportFormat.decimal(Math.abs(rounded), 1) + "%";
		return new ReportDelta(previousText, text, direction(rounded), better(rounded, higherIsBetter));
	}

	private static Direction direction(double rounded) {
		return rounded == 0 ? Direction.FLAT : rounded > 0 ? Direction.UP : Direction.DOWN;
	}

	private static Boolean better(double rounded, boolean higherIsBetter) {
		return rounded == 0 ? null : (rounded > 0) == higherIsBetter;
	}

	/** Câu dưới ô số, ví dụ "Kỳ so sánh: 1.200.000 ₫". */
	public String caption() {
		return "Kỳ so sánh: " + previousText;
	}
}
