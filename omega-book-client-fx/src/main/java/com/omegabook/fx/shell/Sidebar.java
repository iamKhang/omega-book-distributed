package com.omegabook.fx.shell;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.menu.Area;
import com.omegabook.client.menu.Feature;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Thanh menu bên trái: nhóm theo nghiệp vụ ({@link Area}), chỉ hiện chức năng nhân viên có quyền (bảng quyền dùng chung
 * {@link Feature}), thu gọn được còn icon (nhớ trong Preferences). Chỉ dùng trên luồng JavaFX.
 */
public final class Sidebar extends VBox {

	public static final String HOME = "home";
	public static final String GALLERY = "gallery";
	private static final String COLLAPSED_KEY = "sidebar.collapsed";

	private final VBox nav = new VBox();
	private final ToggleGroup group = new ToggleGroup();
	private final Map<String, ToggleButton> items = new LinkedHashMap<>();
	private final Label brandName = Ui.label("Omega Book", "ob-brand-name");
	private final Consumer<String> onOpen;
	private final boolean dev;

	/** @param onOpen nhận khoá của mục được bấm: {@link #HOME}, {@link #GALLERY} hoặc tên {@link Feature} */
	public Sidebar(Consumer<String> onOpen, boolean dev) {
		this.onOpen = onOpen;
		this.dev = dev;
		setId("sidebar");
		getStyleClass().add("ob-sidebar");
		StackPane mark = new StackPane(Icons.of(Icons.BRAND));
		mark.getStyleClass().add("ob-brand-mark");
		HBox brand = new HBox(mark, brandName);
		brand.getStyleClass().add("ob-sidebar-brand");
		nav.getStyleClass().add("ob-sidebar-nav");
		ScrollPane scroll = new ScrollPane(nav);
		scroll.setFitToWidth(true);
		scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
		scroll.getStyleClass().add("ob-scroll");
		VBox.setVgrow(scroll, Priority.ALWAYS);
		getChildren().addAll(brand, scroll);
		// Giữ một mục luôn được chọn (bấm lại mục đang mở không bỏ chọn)
		group.selectedToggleProperty().addListener((obs, old, selected) -> {
			if (selected == null && old != null && items.containsValue(old)) {
				old.setSelected(true);
			}
		});
		setCollapsed(Theme.preferences().getBoolean(COLLAPSED_KEY, false));
	}

	/** Dựng lại theo quyền hiện tại; giữ mục đang chọn nếu còn quyền. */
	public void rebuild(Predicate<Feature> allowed) {
		String selected = selectedKey();
		nav.getChildren().clear();
		items.clear();
		group.getToggles().clear();
		add(HOME, "Trang chủ", Icons.HOME);
		for (Area area : Area.values()) {
			List<Feature> features = Feature.of(area).stream().filter(allowed).toList();
			if (features.isEmpty()) {
				continue;
			}
			Label section = Ui.label(area.displayName().toUpperCase(java.util.Locale.forLanguageTag("vi")),
					"ob-sidebar-section");
			section.setId("section-" + area.name());
			nav.getChildren().add(section);
			for (Feature feature : features) {
				add(feature.name(), feature.title(), Icons.feature(feature));
			}
		}
		if (dev) {
			nav.getChildren().add(Ui.label("PHÁT TRIỂN", "ob-sidebar-section"));
			add(GALLERY, "Mẫu giao diện", Icons.WIDGETS);
		}
		select(selected != null && items.containsKey(selected) ? selected : HOME);
	}

	private void add(String key, String title, Ikon icon) {
		ToggleButton item = new ToggleButton(title, Icons.of(icon));
		item.setId("nav-" + key);
		item.getStyleClass().add("ob-nav-item");
		item.setToggleGroup(group);
		item.setMaxWidth(Double.MAX_VALUE);
		item.setAlignment(Pos.CENTER_LEFT);
		item.setTooltip(new Tooltip(title));
		item.setFocusTraversable(true);
		item.setOnAction(e -> {
			item.setSelected(true);
			onOpen.accept(key);
		});
		items.put(key, item);
		nav.getChildren().add(item);
	}

	/** Đánh dấu mục đang mở (không mở màn hình). */
	public void select(String key) {
		ToggleButton item = items.get(key);
		if (item != null) {
			item.setSelected(true);
		} else {
			group.selectToggle(null);
		}
	}

	public String selectedKey() {
		for (Map.Entry<String, ToggleButton> entry : items.entrySet()) {
			if (entry.getValue().isSelected()) {
				return entry.getKey();
			}
		}
		return null;
	}

	/** Khoá của các mục đang hiện, theo thứ tự (cho test). */
	public List<String> keys() {
		return List.copyOf(items.keySet());
	}

	public boolean isCollapsed() {
		return getStyleClass().contains("collapsed");
	}

	public void setCollapsed(boolean collapsed) {
		getStyleClass().remove("collapsed");
		if (collapsed) {
			getStyleClass().add("collapsed");
		}
		Ui.show(!collapsed, brandName);
		Theme.preferences().putBoolean(COLLAPSED_KEY, collapsed);
	}

	public void toggleCollapsed() {
		setCollapsed(!isCollapsed());
	}
}
