package com.omegabook.fx.screens.inventory;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.ToIntFunction;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.inventory.StockLineDto;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Columns;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Mảnh giao diện dùng chung của các màn hình Nhập hàng và Kho: phần chi tiết, tổng tiền lớn, bảng dòng hàng. */
public final class StockParts {

	private static final double ROW = 36;

	private StockParts() {
	}

	/** Tiêu đề nhỏ viết hoa của một phần trong chi tiết. */
	public static Label sectionTitle(String text) {
		return Ui.label(text.toUpperCase(Locale.forLanguageTag("vi")), "ob-section-title");
	}

	public static VBox section(String title, Node... content) {
		VBox box = new VBox(sectionTitle(title));
		box.getChildren().addAll(content);
		box.getStyleClass().add("ob-section");
		return box;
	}

	/** Khối đầu chi tiết chứng từ: mã lớn, nhãn trạng thái, dòng phụ. */
	public static VBox docHero(String id, StatusBadge badge, String subtitle) {
		Label title = Ui.label(id, "ob-doc-id");
		title.setId("doc-id");
		HBox head = new HBox(Ui.SPACE_3, title);
		head.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
		if (badge != null) {
			badge.setId("doc-status");
			head.getChildren().add(badge);
		}
		VBox box = new VBox(head);
		if (subtitle != null && !subtitle.isBlank()) {
			box.getChildren().add(Ui.label(subtitle, "ob-doc-sub"));
		}
		box.getStyleClass().add("ob-doc-hero");
		return box;
	}

	/** Một ô số liệu nhỏ (giá trị đậm, nhãn phụ); {@code tone} ({@code null}: mặc định) tô màu giá trị. */
	public static VBox stat(String value, String label, Tone tone) {
		VBox box = new VBox(Ui.label(value, "ob-stat-value"), Ui.label(label, "ob-stat-label"));
		box.getStyleClass().add("ob-stat");
		if (tone != null) {
			box.getStyleClass().add(tone.styleClass());
		}
		HBox.setHgrow(box, Priority.ALWAYS);
		box.setMaxWidth(Double.MAX_VALUE);
		return box;
	}

	public static VBox stat(String value, String label) {
		return stat(value, label, null);
	}

	public static HBox stats(Node... stats) {
		HBox row = new HBox(stats);
		row.getStyleClass().add("ob-stat-row");
		return row;
	}

	/** Tổng tiền cỡ lớn; {@code tone} ({@code null}: chữ thường) tô màu. Nhãn giá trị có {@code id} để test đọc. */
	public static VBox total(String id, String label, String value, Tone tone) {
		Label valueLabel = Ui.label(value, "ob-total-value");
		if (id != null) {
			valueLabel.setId(id);
		}
		VBox box = new VBox(Ui.label(label, "ob-total-label"), valueLabel);
		box.getStyleClass().add("ob-total");
		if (tone != null) {
			box.getStyleClass().add(tone.styleClass());
		}
		return box;
	}

	public static HBox totalBar(Node... totals) {
		HBox bar = new HBox(totals);
		bar.getStyleClass().add("ob-total-bar");
		return bar;
	}

	/** Khung thông báo có icon. */
	public static HBox callout(Ikon icon, String text, Tone tone) {
		Label label = new Label(text);
		label.setWrapText(true);
		HBox.setHgrow(label, Priority.ALWAYS);
		HBox box = new HBox(Icons.of(icon, 18), label);
		box.getStyleClass().add("ob-callout");
		if (tone != null && tone != Tone.INFO) {
			box.getStyleClass().add(tone.styleClass());
		}
		return box;
	}

	public static Label note(String text) {
		Label label = Ui.label(text, "ob-note");
		label.setWrapText(true);
		return label;
	}

	/** Ô nhập có nhãn nhỏ phía trên (biểu mẫu chứng từ, không cần kiểm tra từng ô). */
	public static VBox field(String caption, Node control) {
		VBox box = new VBox(Ui.label(caption, "ob-field-caption"), control);
		box.getStyleClass().add("ob-field");
		return box;
	}

	/** Bảng chỉ đọc vừa đủ cao cho các dòng (tối đa {@code maxRows} dòng rồi cuộn), dùng trong chi tiết chứng từ. */
	public static <S> TableView<S> table(String id, List<S> items, List<TableColumn<S, ?>> columns, int maxRows) {
		TableView<S> table = new TableView<>(FXCollections.observableArrayList(items));
		table.setId(id);
		table.getStyleClass().addAll("ob-table", "ob-lines", Styles.STRIPED, Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getColumns().setAll(columns);
		table.getColumns().forEach(column -> column.setReorderable(false));
		table.setFixedCellSize(ROW);
		fitHeight(table, items.size(), maxRows);
		table.setPlaceholder(Ui.label("Không có dòng nào", "text-muted"));
		return table;
	}

	public static void fitHeight(TableView<?> table, int rows, int maxRows) {
		double height = ROW * Math.max(1, Math.min(rows, maxRows)) + 40;
		table.setPrefHeight(height);
		table.setMinHeight(height);
		table.setMaxHeight(height);
	}

	/** Cột tiến độ: thanh ngang và "đã/tổng". */
	public static <S> TableColumn<S, S> progress(String title, ToIntFunction<S> done, ToIntFunction<S> total,
			double width) {
		TableColumn<S, S> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
		column.setCellFactory(c -> new TableCell<>() {
			private final ProgressBar bar = new ProgressBar();
			private final Label text = Ui.label("", "ob-progress-text");
			private final HBox box = new HBox(bar, text);

			{
				box.getStyleClass().add("ob-progress-cell");
				bar.setMaxWidth(Double.MAX_VALUE);
				HBox.setHgrow(bar, Priority.ALWAYS);
			}

			@Override
			protected void updateItem(S item, boolean empty) {
				super.updateItem(item, empty);
				setText(null);
				if (empty || item == null) {
					setGraphic(null);
					return;
				}
				int all = total.applyAsInt(item);
				int got = done.applyAsInt(item);
				bar.setProgress(all <= 0 ? 0 : Math.min(1, (double) got / all));
				text.setText(Formats.number(got) + "/" + Formats.number(all));
				box.getStyleClass().remove("complete");
				if (all > 0 && got >= all) {
					box.getStyleClass().add("complete");
				}
				setGraphic(box);
			}
		});
		column.setPrefWidth(width);
		return column;
	}

	/** Số có dấu (+3, −2) tô xanh/đỏ; trống khi {@code null} hoặc 0 (tuỳ {@code blankZero}). */
	public static <S> TableColumn<S, Number> signed(String title, Function<S, ? extends Number> value, double width,
			boolean blankZero) {
		TableColumn<S, Number> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
		column.setCellFactory(c -> new TableCell<>() {
			{
				getStyleClass().add("number");
			}

			@Override
			protected void updateItem(Number item, boolean empty) {
				super.updateItem(item, empty);
				getStyleClass().removeAll("qty-in", "qty-out");
				if (empty || item == null || blankZero && item.longValue() == 0) {
					setText(null);
					return;
				}
				long number = item.longValue();
				setText(signed(number));
				if (number > 0) {
					getStyleClass().add("qty-in");
				} else if (number < 0) {
					getStyleClass().add("qty-out");
				}
			}
		});
		column.setPrefWidth(width);
		column.getStyleClass().add("number");
		return column;
	}

	/** {@code +3}, {@code −2}, {@code 0}. */
	public static String signed(long number) {
		return number > 0 ? "+" + Formats.number(number) : number < 0 ? "−" + Formats.number(-number) : "0";
	}

	/** Số nguyên, trống khi 0 (hàng lỗi, đang về...). */
	public static String blankZero(int value) {
		return value == 0 ? "" : Formats.number(value);
	}

	/** Cột dòng hàng của phiếu trả hàng NCC, xuất huỷ: mã, tên, lấy từ, số lượng, đơn giá, thành tiền. */
	public static List<TableColumn<StockLineDto, ?>> stockLineColumns() {
		return List.of(Columns.text("Mã sản phẩm", StockLineDto::productId, 110),
				Columns.text("Tên sản phẩm", StockLineDto::productName, 240),
				Columns.label("Lấy từ", StockLineDto::bucket, 120),
				Columns.integer("Số lượng", StockLineDto::quantity, 80),
				Columns.money("Đơn giá", StockLineDto::unitCost, 110),
				Columns.money("Thành tiền", StockLineDto::lineTotal, 120));
	}

	public static String text(String value) {
		return value == null ? "" : value;
	}

	public static String orDash(String value) {
		return value == null || value.isBlank() ? "—" : value;
	}
}
