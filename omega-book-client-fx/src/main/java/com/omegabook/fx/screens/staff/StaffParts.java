package com.omegabook.fx.screens.staff;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.format.Formats;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionScope;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Mảnh giao diện dùng chung của các màn hình Nhân viên, phân quyền và Quỹ tiền mặt: phần chi tiết, ô số liệu, khung
 * thông báo, ảnh đại diện bằng chữ cái đầu, nhãn phạm vi quyền, bảng chỉ đọc vừa khít số dòng.
 */
public final class StaffParts {

	private static final double ROW = 36;

	private StaffParts() {
	}

	public static Label sectionTitle(String text) {
		return Ui.label(text.toUpperCase(Locale.forLanguageTag("vi")), "ob-section-title");
	}

	public static VBox section(String title, Node... content) {
		VBox box = new VBox(sectionTitle(title));
		box.getChildren().addAll(content);
		box.getStyleClass().add("ob-section");
		return box;
	}

	/** Khối đầu chi tiết: mã/tên lớn, nhãn trạng thái, dòng phụ; {@code lead} (ảnh đại diện) đứng trước nếu có. */
	public static HBox hero(Node lead, String title, StatusBadge badge, String subtitle) {
		Label titleLabel = Ui.label(title, "ob-doc-id");
		titleLabel.setId("doc-id");
		HBox head = new HBox(Ui.SPACE_3, titleLabel);
		head.setAlignment(Pos.CENTER_LEFT);
		if (badge != null) {
			badge.setId("doc-status");
			head.getChildren().add(badge);
		}
		VBox texts = new VBox(head);
		texts.getStyleClass().add("ob-doc-hero");
		if (subtitle != null && !subtitle.isBlank()) {
			Label sub = Ui.label(subtitle, "ob-doc-sub");
			sub.setId("doc-sub");
			texts.getChildren().add(sub);
		}
		HBox box = new HBox(Ui.SPACE_4);
		box.setAlignment(Pos.CENTER_LEFT);
		if (lead != null) {
			box.getChildren().add(lead);
		}
		box.getChildren().add(texts);
		return box;
	}

	/** Ảnh đại diện tròn bằng chữ cái đầu của tên; người đã nghỉ việc có màu xám. */
	public static Label avatar(String name, boolean active, boolean large) {
		Label avatar = Ui.label(Ui.initials(name), large ? "ob-avatar-lg" : "ob-avatar");
		if (!active) {
			avatar.getStyleClass().add("inactive");
		}
		avatar.setMinSize(Label.USE_PREF_SIZE, Label.USE_PREF_SIZE);
		return avatar;
	}

	/** Ô số liệu nhỏ (giá trị đậm, nhãn phụ); {@code tone} ({@code null}: mặc định) tô màu giá trị. */
	public static VBox stat(String id, String value, String label, Tone tone) {
		Label valueLabel = Ui.label(value, "ob-stat-value");
		if (id != null) {
			valueLabel.setId(id);
		}
		VBox box = new VBox(valueLabel, Ui.label(label, "ob-stat-label"));
		box.getStyleClass().add("ob-stat");
		if (tone != null) {
			box.getStyleClass().add(tone.styleClass());
		}
		HBox.setHgrow(box, Priority.ALWAYS);
		box.setMaxWidth(Double.MAX_VALUE);
		return box;
	}

	public static HBox stats(Node... stats) {
		HBox row = new HBox(stats);
		row.getStyleClass().add("ob-stat-row");
		return row;
	}

	/** Số tiền cỡ lớn; {@code tone} ({@code null}: chữ thường) tô màu. */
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
		label.setMaxWidth(Double.MAX_VALUE);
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

	/** Nhãn phạm vi của quyền: "Toàn chuỗi", "Theo cửa hàng", "Tại cửa hàng gốc" (chú thích giải thích phạm vi). */
	public static Label scopePill(Permission permission) {
		PermissionScope scope = permission.scope();
		Label pill = Ui.label(scope.displayName(), "ob-scope-pill");
		if (scope == PermissionScope.CHAIN) {
			pill.getStyleClass().add("chain");
		} else if (scope == PermissionScope.HOME) {
			pill.getStyleClass().add("home");
		}
		pill.setMinWidth(Label.USE_PREF_SIZE);
		pill.setTooltip(new Tooltip(scopeHint(permission)));
		return pill;
	}

	/** Giải thích phạm vi của một quyền (như bản Swing). */
	public static String scopeHint(Permission permission) {
		return switch (permission.scope()) {
		case CHAIN -> "Toàn chuỗi: có ở một phân công bất kỳ là có";
		case STORE -> "Theo cửa hàng: chỉ có hiệu lực tại cửa hàng được phân công (phân công toàn chuỗi: mọi cửa hàng)";
		case HOME -> "Tại cửa hàng gốc: chỉ làm ở cửa hàng gốc của nhân viên, và phải được phân công tại đó";
		};
	}

	/** Bảng chỉ đọc vừa đủ cao cho các dòng (tối đa {@code maxRows} dòng rồi cuộn). */
	public static <S> TableView<S> table(String id, List<S> items, List<TableColumn<S, ?>> columns, int maxRows) {
		TableView<S> table = new TableView<>(FXCollections.observableArrayList(items));
		table.setId(id);
		table.getStyleClass().addAll("ob-table", "ob-lines", Styles.STRIPED, Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getColumns().setAll(columns);
		table.getColumns().forEach(column -> column.setReorderable(false));
		table.setFixedCellSize(ROW);
		double height = ROW * Math.max(1, Math.min(items.size(), maxRows)) + 40;
		table.setPrefHeight(height);
		table.setMinHeight(height);
		table.setMaxHeight(height);
		table.setPlaceholder(Ui.label("Không có dòng nào", "text-muted"));
		return table;
	}

	/**
	 * Cột chênh lệch tiền: "Khớp" (xanh), "Thừa …" (cam), "Thiếu …" (đỏ); trống khi chưa có số.
	 */
	public static <S> TableColumn<S, Double> variance(String title, Function<S, Double> value, double width) {
		TableColumn<S, Double> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
		column.setCellFactory(c -> new TableCell<>() {
			{
				getStyleClass().add("money");
			}

			@Override
			protected void updateItem(Double item, boolean empty) {
				super.updateItem(item, empty);
				getStyleClass().removeAll("variance-short", "variance-over", "variance-ok");
				if (empty || item == null) {
					setText(null);
					return;
				}
				setText(varianceText(item));
				getStyleClass().add(varianceClass(item));
			}
		});
		column.setPrefWidth(width);
		column.getStyleClass().add("money");
		return column;
	}

	/** Chênh lệch nhỏ hơn nửa đồng coi như khớp (cùng ngưỡng với server). */
	public static final double EPSILON = 0.5;

	public static boolean hasVariance(Double variance) {
		return variance != null && Math.abs(variance) >= EPSILON;
	}

	/** "Khớp", "Thừa 10.000 ₫", "Thiếu 5.000 ₫"; rỗng khi {@code null}. */
	public static String varianceText(Double variance) {
		if (variance == null) {
			return "";
		}
		if (!hasVariance(variance)) {
			return "Khớp";
		}
		return (variance > 0 ? "Thừa " : "Thiếu ") + Formats.money(Math.abs(variance));
	}

	/** Lớp CSS của ô chênh lệch. */
	public static String varianceClass(double variance) {
		return !hasVariance(variance) ? "variance-ok" : variance > 0 ? "variance-over" : "variance-short";
	}

	/** Sắc thái của chênh lệch: khớp xanh, thừa cam, thiếu đỏ, chưa có số trung tính. */
	public static Tone varianceTone(Double variance) {
		if (variance == null) {
			return Tone.NEUTRAL;
		}
		return !hasVariance(variance) ? Tone.SUCCESS : variance > 0 ? Tone.WARNING : Tone.DANGER;
	}

	public static String text(String value) {
		return value == null ? "" : value;
	}

	public static String money(Double value) {
		return value == null ? "—" : Formats.money(value);
	}
}
