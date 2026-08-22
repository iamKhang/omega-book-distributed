package com.omegabook.fx.screens.inventory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeLineDto;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Bảng đếm của một phiếu kiểm kê (như {@code Stocktake_GUI} của Swing): số đếm và nguyên nhân từng dòng, dòng đã sửa
 * mà chưa lưu, đếm nhanh +1 theo mã quét, yêu cầu gửi server chỉ gồm dòng đã sửa. Không phụ thuộc giao diện (chỉ dùng
 * thuộc tính JavaFX), kiểm thử được.
 */
public final class CountSheet {

	/** Một dòng đếm. */
	public static final class Row {
		final StocktakeLineDto line;
		final ObjectProperty<Integer> counted = new SimpleObjectProperty<>();
		final StringProperty reason = new SimpleStringProperty("");
		final BooleanProperty dirty = new SimpleBooleanProperty();

		Row(StocktakeLineDto line) {
			this.line = line;
			counted.set(line.countedQuantity());
			reason.set(line.reason() == null ? "" : line.reason());
			counted.addListener((obs, old, now) -> dirty.set(true));
			reason.addListener((obs, old, now) -> dirty.set(true));
		}

		public StocktakeLineDto line() {
			return line;
		}

		public Integer counted() {
			return counted.get();
		}

		public void counted(Integer value) {
			counted.set(value);
		}

		public String reason() {
			return reason.get();
		}

		public void reason(String value) {
			reason.set(value == null ? "" : value);
		}

		public boolean dirty() {
			return dirty.get();
		}
	}

	private final List<Row> rows = new ArrayList<>();
	private StocktakeDto stocktake;

	public CountSheet(StocktakeDto stocktake) {
		replace(stocktake);
	}

	/** Thay bằng phiếu server vừa trả về (sau khi lưu): mọi dòng về trạng thái đã lưu. */
	public void replace(StocktakeDto saved) {
		stocktake = saved;
		rows.clear();
		saved.lines().forEach(line -> rows.add(new Row(line)));
	}

	public StocktakeDto stocktake() {
		return stocktake;
	}

	public List<Row> rows() {
		return rows;
	}

	/** Dòng của sản phẩm (mã không phân biệt hoa thường), {@code null} nếu không thuộc phiếu. */
	public Row find(String productId) {
		if (productId == null) {
			return null;
		}
		String id = productId.trim();
		return rows.stream().filter(row -> row.line.productId().equalsIgnoreCase(id)).findFirst().orElse(null);
	}

	/** Đếm nhanh: cộng 1 vào số đếm của sản phẩm; {@code null} nếu sản phẩm không thuộc phiếu. */
	public Row increment(String productId) {
		Row row = find(productId);
		if (row != null) {
			row.counted.set(row.counted.get() == null ? 1 : row.counted.get() + 1);
		}
		return row;
	}

	public int dirtyCount() {
		return (int) rows.stream().filter(Row::dirty).count();
	}

	/** Lỗi đầu tiên của các dòng chưa lưu, {@code null} nếu gửi được. */
	public String validate() {
		for (Row row : rows) {
			if (row.dirty() && row.counted.get() != null && row.counted.get() < 0) {
				return "Số đếm của " + row.line.productId() + " không được âm";
			}
		}
		return null;
	}

	/** Các dòng đã sửa ({@code countedQuantity: null} xoá số đếm). */
	public CountRequest request() {
		List<CountLine> lines = new ArrayList<>();
		for (Row row : rows) {
			if (row.dirty()) {
				String reason = StockRequests.textOrNull(row.reason.get());
				lines.add(new CountLine(row.line.productId(), row.counted.get(), reason));
			}
		}
		return new CountRequest(lines);
	}

	/** "Đã đếm 3/10 sản phẩm · 2 dòng chưa lưu". */
	public String summary() {
		int dirty = dirtyCount();
		return "Đã đếm " + stocktake.countedCount() + "/" + stocktake.lineCount() + " sản phẩm"
				+ (dirty == 0 ? "" : " · " + dirty + " dòng chưa lưu");
	}

	// ---------------------------------------------------------------- cân bằng

	/** Sản phẩm bị lệch mà chưa ghi nguyên nhân (phải ghi trước khi cân bằng). */
	public static List<String> missingReasons(StocktakeDto stocktake) {
		List<String> missing = new ArrayList<>();
		for (StocktakeLineDto line : stocktake.lines()) {
			if (line.difference() != null && line.difference() != 0
					&& (line.reason() == null || line.reason().isBlank())) {
				missing.add(line.productId());
			}
		}
		return missing;
	}

	/** Lí do chưa cân bằng được (câu như bản Swing), {@code null} nếu được. */
	public static String balanceProblem(StocktakeDto stocktake) {
		List<String> missing = missingReasons(stocktake);
		if (!missing.isEmpty()) {
			return "Các sản phẩm bị lệch cần ghi nguyên nhân trước khi cân bằng: "
					+ String.join(", ", missing.subList(0, Math.min(10, missing.size())))
					+ (missing.size() > 10 ? "..." : "");
		}
		if (stocktake.countedCount() == 0) {
			return "Chưa nhập số đếm cho sản phẩm nào";
		}
		return null;
	}

	/** Câu hỏi xác nhận cân bằng. */
	public static String balanceMessage(StocktakeDto stocktake) {
		return "Đã đếm " + stocktake.countedCount() + "/" + stocktake.lineCount()
				+ " sản phẩm (sản phẩm chưa đếm giữ nguyên tồn).\nThừa " + stocktake.surplusQuantity() + " ("
				+ Formats.money(stocktake.surplusValue()) + "), thiếu " + stocktake.shortageQuantity() + " ("
				+ Formats.money(stocktake.shortageValue()) + ").\n\nĐiều chỉnh tồn kho theo số đếm? Không thể hoàn tác.";
	}

	// ---------------------------------------------------------------- mở phiếu

	/** Mã sản phẩm cách nhau bởi dấu phẩy, chấm phẩy, khoảng trắng hoặc xuống dòng; bỏ trùng, giữ thứ tự. */
	public static List<String> parseIds(String text) {
		if (text == null) {
			return List.of();
		}
		return Arrays.stream(text.split("[,;\\s]+")).map(String::trim).filter(s -> !s.isEmpty())
				.filter(Objects::nonNull).distinct().toList();
	}
}
