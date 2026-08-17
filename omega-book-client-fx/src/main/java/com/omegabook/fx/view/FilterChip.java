package com.omegabook.fx.view;

import java.util.List;
import java.util.Objects;

import com.omegabook.fx.ui.Ui;

import javafx.scene.Node;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;

/**
 * Chip lọc dạng viên thuốc "Trạng thái: Tất cả ▾": bấm mở danh sách lựa chọn. Chip đổi màu khi đang lọc (khác lựa chọn
 * đầu tiên). Danh sách lựa chọn có thể nạp sau (cửa hàng, nhà cung cấp tải từ server).
 */
public final class FilterChip<V> implements Filter {

	private final String name;
	private final MenuButton button = new MenuButton();
	private final ToggleGroup group = new ToggleGroup();
	private List<Choice<V>> choices = List.of();
	private Choice<V> selected;
	private Runnable onChange = () -> {
	};

	public FilterChip(String name, List<Choice<V>> choices) {
		this.name = name;
		button.getStyleClass().add("ob-chip");
		button.setId("filter-" + Ui.slug(name));
		setChoices(choices);
	}

	@SafeVarargs
	public static <E extends Enum<E>> FilterChip<E> ofEnum(String name, E... values) {
		return new FilterChip<>(name, Choice.ofEnum("Tất cả", values));
	}

	/** Thay danh sách lựa chọn, giữ lựa chọn cũ nếu còn. */
	public void setChoices(List<Choice<V>> values) {
		V previous = selected == null ? null : selected.value();
		choices = List.copyOf(values);
		button.getItems().clear();
		group.getToggles().clear();
		for (Choice<V> choice : choices) {
			RadioMenuItem item = new RadioMenuItem(choice.label());
			item.setToggleGroup(group);
			item.setUserData(choice);
			item.setOnAction(e -> choose(choice, true));
			button.getItems().add(item);
		}
		Choice<V> keep = choices.stream().filter(c -> Objects.equals(c.value(), previous)).findFirst()
				.orElse(choices.isEmpty() ? null : choices.get(0));
		choose(keep, false);
	}

	private void choose(Choice<V> choice, boolean notify) {
		selected = choice;
		group.getToggles().forEach(toggle -> toggle.setSelected(toggle.getUserData() == choice));
		button.setText(name + ": " + (choice == null ? "" : choice.label()));
		button.getStyleClass().remove("active");
		if (active()) {
			button.getStyleClass().add("active");
		}
		if (notify) {
			onChange.run();
		}
	}

	/** Chọn giá trị (không báo thay đổi). */
	public void select(V value) {
		choices.stream().filter(c -> Objects.equals(c.value(), value)).findFirst().ifPresent(c -> choose(c, false));
	}

	@Override
	public V value() {
		return selected == null ? null : selected.value();
	}

	@Override
	public boolean active() {
		return selected != null && !choices.isEmpty() && selected != choices.get(0);
	}

	@Override
	public void reset() {
		choose(choices.isEmpty() ? null : choices.get(0), false);
	}

	@Override
	public Node node() {
		return button;
	}

	@Override
	public void setOnChange(Runnable action) {
		onChange = action == null ? () -> {
		} : action;
	}

	public List<Choice<V>> choices() {
		return choices;
	}
}
