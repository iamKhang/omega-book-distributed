package com.omegabook.client.report;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.export.ReportExcel.Format;
import com.omegabook.client.export.ReportExcel.Formatted;

/**
 * Bảng chỉ tiêu cho trang "Tổng quan" của file Excel: mỗi dòng một chỉ tiêu, cột kỳ này và (khi có so sánh) kỳ so
 * sánh, % thay đổi. Mỗi ô giữ định dạng riêng (tiền, số đếm, phần trăm).
 */
public final class SummarySheet {

	private final boolean comparing;
	private final List<List<Object>> rows = new ArrayList<>();

	/** @param comparing có kỳ so sánh */
	public SummarySheet(boolean comparing) {
		this.comparing = comparing;
	}

	/**
	 * Thêm một chỉ tiêu. Chỉ tiêu là tỉ lệ ({@link Format#PERCENT}) thì cột thay đổi để trống: chênh lệch tỉ lệ đọc theo
	 * điểm phần trăm, không theo %.
	 *
	 * @param previous giá trị kỳ so sánh (bỏ qua khi không so sánh)
	 */
	public SummarySheet add(String name, Number current, Number previous, Format format) {
		List<Object> row = new ArrayList<>();
		row.add(name);
		row.add(new Formatted(current, format));
		if (comparing) {
			row.add(new Formatted(previous, format));
			row.add(format == Format.PERCENT || current == null || previous == null ? null
					: ReportFormat.change(current.doubleValue(), previous.doubleValue()));
		}
		rows.add(row);
		return this;
	}

	public ReportExcel.Table table(String caption) {
		List<ReportExcel.Column> columns = new ArrayList<>(List.of(new ReportExcel.Column("Chỉ tiêu", Format.TEXT),
				new ReportExcel.Column("Kỳ này", Format.MONEY)));
		if (comparing) {
			columns.add(new ReportExcel.Column("Kỳ so sánh", Format.MONEY));
			columns.add(new ReportExcel.Column("Thay đổi (%)", Format.PERCENT));
		}
		return new ReportExcel.Table(caption, columns, rows, false);
	}

	/** Trang tính "Tổng quan" chỉ có bảng chỉ tiêu. */
	public ReportExcel.SheetData sheet() {
		return new ReportExcel.SheetData("Tổng quan", List.of(table("Chỉ tiêu")));
	}
}
