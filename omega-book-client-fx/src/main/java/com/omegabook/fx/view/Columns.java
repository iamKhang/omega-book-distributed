package com.omegabook.fx.view;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.Function;

import com.omegabook.client.format.Formats;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;

/**
 * Tạo cột bảng chỉ đọc theo kiểu dữ liệu: chữ, tiền ({@code 1.234.000 ₫}, canh phải), số, ngày, tên enum tiếng Việt,
 * nhãn trạng thái. Sắp xếp theo giá trị gốc (tiền theo số, không theo chữ).
 */
public final class Columns {

	private Columns() {
	}

	public static <S> TableColumn<S, String> text(String title, Function<S, String> value, double width) {
		TableColumn<S, String> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(Formats.text(value.apply(cell.getValue()))));
		column.setPrefWidth(width);
		return column;
	}

	public static <S> TableColumn<S, Number> money(String title, Function<S, ? extends Number> value, double width) {
		return number(title, value, width, number -> Formats.money(number.doubleValue()), "money");
	}

	public static <S> TableColumn<S, Number> integer(String title, Function<S, ? extends Number> value,
			double width) {
		return number(title, value, width, number -> Formats.number(number.longValue()), "number");
	}

	private static <S> TableColumn<S, Number> number(String title, Function<S, ? extends Number> value, double width,
			Function<Number, String> format, String styleClass) {
		TableColumn<S, Number> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
		column.setCellFactory(c -> new TableCell<>() {
			{
				getStyleClass().add(styleClass);
			}

			@Override
			protected void updateItem(Number item, boolean empty) {
				super.updateItem(item, empty);
				setText(empty || item == null ? null : format.apply(item));
			}
		});
		column.setPrefWidth(width);
		column.getStyleClass().add(styleClass);
		return column;
	}

	public static <S> TableColumn<S, LocalDate> date(String title, Function<S, LocalDate> value) {
		return formatted(title, value, Formats::date, 110);
	}

	public static <S> TableColumn<S, LocalDateTime> dateTime(String title, Function<S, LocalDateTime> value) {
		return formatted(title, value, Formats::dateTime, 140);
	}

	/** Tên tiếng Việt của enum ({@code displayName()}). */
	public static <S, E> TableColumn<S, E> label(String title, Function<S, E> value, double width) {
		return formatted(title, value, Formats::label, width);
	}

	public static <S, V> TableColumn<S, V> formatted(String title, Function<S, V> value, Function<V, String> format,
			double width) {
		TableColumn<S, V> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
		column.setCellFactory(c -> new TableCell<>() {
			@Override
			protected void updateItem(V item, boolean empty) {
				super.updateItem(item, empty);
				setText(empty || item == null ? null : format.apply(item));
			}
		});
		column.setPrefWidth(width);
		return column;
	}

	/** Nhãn trạng thái dạng viên thuốc, màu theo {@code tone}. */
	public static <S, V> TableColumn<S, V> badge(String title, Function<S, V> value, Function<V, Tone> tone,
			double width) {
		TableColumn<S, V> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
		column.setCellFactory(c -> new TableCell<>() {
			private final StatusBadge badge = new StatusBadge("", Tone.NEUTRAL);

			@Override
			protected void updateItem(V item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setGraphic(null);
				} else {
					badge.set(Formats.label(item), tone.apply(item));
					setGraphic(badge);
				}
				setText(null);
			}
		});
		column.setPrefWidth(width);
		return column;
	}
}
