package com.omegabook.server.catalog.imports;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFAnchor;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFShapeGroup;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.openxmlformats.schemas.drawingml.x2006.main.CTGroupTransform2D;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTransform2D;

/**
 * Ảnh nổi của một sheet và vị trí tâm ảnh.
 * <p>
 * Ảnh bị kéo lệch vẫn được Excel ghi theo ô chứa góc trên bên trái, nên ghép ảnh theo góc sẽ gán nhầm sang dòng
 * trên. Ở đây ghép theo <b>tâm ảnh</b>: toạ độ (EMU) tính từ ô neo cộng độ lệch, với độ rộng cột và chiều cao dòng
 * của sheet (1 pt = 12.700 EMU, 1 pixel = 9.525 EMU). Ảnh trong nhóm hình (group, lồng nhau được) đổi từ hệ toạ độ
 * con của nhóm ({@code chOff}/{@code chExt}) sang khung của nhóm trên sheet.
 */
final class SheetPictures {

	/** Một ảnh nổi và tâm của nó trên sheet. */
	record Placed(XSSFPicture picture, long centreX, long centreY, int drawingOrder) {
	}

	private record Box(double x1, double y1, double x2, double y2) {

		double width() {
			return x2 - x1;
		}

		double height() {
			return y2 - y1;
		}
	}

	/** Dòng, cột cuối cùng của một sheet Excel (chỉ số từ 0). */
	private static final int MAX_ROW = 1_048_575;
	private static final int MAX_COLUMN = 16_383;

	private final XSSFSheet sheet;
	private long[] rowTops = new long[0];
	private long[] columnLefts = new long[0];

	SheetPictures(XSSFSheet sheet) {
		this.sheet = sheet;
	}

	/** Mọi ảnh nổi của sheet (kể cả trong nhóm hình), theo thứ tự trong drawing. */
	List<Placed> pictures() {
		XSSFDrawing drawing = sheet.getDrawingPatriarch();
		if (drawing == null) {
			return List.of();
		}
		List<Placed> pictures = new ArrayList<>();
		for (XSSFShape shape : drawing.getShapes()) {
			XSSFAnchor anchor = shape.getAnchor();
			if (!(anchor instanceof XSSFClientAnchor client)) {
				continue;
			}
			Box box = box(client);
			if (shape instanceof XSSFPicture picture) {
				add(pictures, picture, box);
			} else if (shape instanceof XSSFShapeGroup group) {
				walkGroup(pictures, group, box);
			}
		}
		return pictures;
	}

	/** Dòng (chỉ số từ 0) chứa toạ độ dọc {@code y} (EMU). */
	int rowAt(long y) {
		if (y < 0) {
			return 0;
		}
		int row = 0;
		while (row < MAX_ROW && rowTop(row + 1) <= y) {
			row++;
		}
		return row;
	}

	/** Cột (chỉ số từ 0) chứa toạ độ ngang {@code x} (EMU). */
	int columnAt(long x) {
		if (x < 0) {
			return 0;
		}
		int column = 0;
		while (column < MAX_COLUMN && columnLeft(column + 1) <= x) {
			column++;
		}
		return column;
	}

	/** Mép trên của dòng (EMU tính từ đầu sheet). */
	long rowTop(int row) {
		ensureRows(row);
		return rowTops[row];
	}

	/** Mép trái của cột (EMU tính từ đầu sheet). */
	long columnLeft(int column) {
		ensureColumns(column);
		return columnLefts[column];
	}

	/** Chiều cao dòng tính bằng EMU. */
	long rowHeight(int row) {
		Row r = sheet.getRow(row);
		if (r != null && r.getZeroHeight()) {
			return 0;
		}
		float points = r != null ? r.getHeightInPoints() : sheet.getDefaultRowHeightInPoints();
		return Math.round(points * Units.EMU_PER_POINT);
	}

	/** Độ rộng cột tính bằng EMU (theo cách POI đổi độ rộng kí tự ra pixel). */
	long columnWidth(int column) {
		if (sheet.isColumnHidden(column)) {
			return 0;
		}
		return Math.round(sheet.getColumnWidthInPixels(column) * Units.EMU_PER_PIXEL);
	}

	private void walkGroup(List<Placed> pictures, XSSFShapeGroup group, Box box) {
		CTGroupTransform2D xfrm = group.getCTGroupShape().getGrpSpPr() == null ? null
				: group.getCTGroupShape().getGrpSpPr().getXfrm();
		for (XSSFShape child : group) {
			Box childBox;
			if (child instanceof XSSFPicture picture) {
				CTTransform2D t = picture.getCTPicture().getSpPr() == null ? null
						: picture.getCTPicture().getSpPr().getXfrm();
				if (t == null || t.getOff() == null || t.getExt() == null) {
					continue;
				}
				childBox = toSheet(xfrm, box, t.getOff().getX(), t.getOff().getY(), t.getExt().getCx(),
						t.getExt().getCy());
				add(pictures, picture, childBox);
			} else if (child instanceof XSSFShapeGroup nested) {
				CTGroupTransform2D t = nested.getCTGroupShape().getGrpSpPr() == null ? null
						: nested.getCTGroupShape().getGrpSpPr().getXfrm();
				if (t == null || t.getOff() == null || t.getExt() == null) {
					continue;
				}
				childBox = toSheet(xfrm, box, t.getOff().getX(), t.getOff().getY(), t.getExt().getCx(),
						t.getExt().getCy());
				walkGroup(pictures, nested, childBox);
			}
		}
	}

	/**
	 * Khung con (toạ độ con của nhóm) đổi sang toạ độ sheet: con nằm trong hệ {@code chOff/chExt}, hệ này được kéo
	 * giãn vào khung của nhóm trên sheet.
	 */
	private static Box toSheet(CTGroupTransform2D group, Box groupBox, Object x, Object y, long cx, long cy) {
		double childX = coordinate(x);
		double childY = coordinate(y);
		double offX = 0;
		double offY = 0;
		double extX = groupBox.width();
		double extY = groupBox.height();
		if (group != null && group.getChOff() != null && group.getChExt() != null) {
			offX = coordinate(group.getChOff().getX());
			offY = coordinate(group.getChOff().getY());
			extX = group.getChExt().getCx();
			extY = group.getChExt().getCy();
		}
		double scaleX = extX > 0 ? groupBox.width() / extX : 1;
		double scaleY = extY > 0 ? groupBox.height() / extY : 1;
		double x1 = groupBox.x1() + (childX - offX) * scaleX;
		double y1 = groupBox.y1() + (childY - offY) * scaleY;
		return new Box(x1, y1, x1 + cx * scaleX, y1 + cy * scaleY);
	}

	/** Toạ độ trong file có thể là số hoặc chuỗi (ST_Coordinate cho phép đơn vị); chỉ nhận số EMU. */
	private static double coordinate(Object value) {
		if (value instanceof Number number) {
			return number.doubleValue();
		}
		try {
			return Double.parseDouble(String.valueOf(value));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private Box box(XSSFClientAnchor anchor) {
		double x1 = columnLeft(Math.max(0, anchor.getCol1())) + anchor.getDx1();
		double y1 = rowTop(Math.max(0, anchor.getRow1())) + anchor.getDy1();
		double x2 = columnLeft(Math.max(0, anchor.getCol2())) + anchor.getDx2();
		double y2 = rowTop(Math.max(0, anchor.getRow2())) + anchor.getDy2();
		return new Box(x1, y1, Math.max(x1, x2), Math.max(y1, y2));
	}

	private static void add(List<Placed> pictures, XSSFPicture picture, Box box) {
		pictures.add(new Placed(picture, Math.round((box.x1() + box.x2()) / 2), Math.round((box.y1() + box.y2()) / 2),
				pictures.size()));
	}

	/** Thứ tự trong một ô: từ trái sang phải (ảnh đầu là ảnh chính), cùng cột thì trên trước, rồi theo drawing. */
	static final Comparator<Placed> LEFT_TO_RIGHT = Comparator.comparingLong(Placed::centreX)
			.thenComparingLong(Placed::centreY).thenComparingInt(Placed::drawingOrder);

	private void ensureRows(int row) {
		if (row < rowTops.length) {
			return;
		}
		int size = Math.max(row + 1, Math.max(64, rowTops.length * 2));
		long[] tops = Arrays.copyOf(rowTops, size);
		int from = rowTops.length;
		for (int i = Math.max(1, from); i < size; i++) {
			tops[i] = tops[i - 1] + rowHeight(i - 1);
		}
		rowTops = tops;
	}

	private void ensureColumns(int column) {
		if (column < columnLefts.length) {
			return;
		}
		int size = Math.max(column + 1, Math.max(32, columnLefts.length * 2));
		long[] lefts = Arrays.copyOf(columnLefts, size);
		int from = columnLefts.length;
		for (int i = Math.max(1, from); i < size; i++) {
			lefts[i] = lefts[i - 1] + columnWidth(i - 1);
		}
		columnLefts = lefts;
	}
}
