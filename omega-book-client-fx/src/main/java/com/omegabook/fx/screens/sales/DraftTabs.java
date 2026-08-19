package com.omegabook.fx.screens.sales;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftLineDto;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Đơn tạm của cửa hàng dạng tab ở đầu màn hình Bán hàng: tab "Đơn mới" (đơn đang lập chưa lưu) và mỗi đơn tạm một
 * tab (khách, số sản phẩm, giờ lưu; di chuột xem các dòng). Bấm tab để mở đơn đó, nút × để xoá. Quá nhiều đơn thì các
 * đơn sau vào menu "Đơn tạm khác". F3 mở danh sách đơn tạm bằng bàn phím.
 */
final class DraftTabs extends HBox {

	/** Việc của màn hình. */
	interface Actions {
		void openNew();

		void open(String draftId);

		void delete(String draftId);

		void deleteMine();

		void reload();
	}

	static final int MAX_TABS = 5;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM");

	private final Actions actions;
	private final Map<String, DraftDto> details = new HashMap<>();
	private List<DraftSummaryDto> drafts = List.of();
	private String activeId;
	private int newOrderItems;

	DraftTabs(Actions actions) {
		this.actions = actions;
		getStyleClass().add("ob-draft-tabs");
		setId("draft-tab-strip");
		render();
	}

	/** Danh sách đơn tạm mới tải từ server. */
	void setDrafts(List<DraftSummaryDto> list) {
		drafts = List.copyOf(list);
		details.keySet().retainAll(drafts.stream().map(DraftSummaryDto::orderId).toList());
		render();
	}

	/** Đơn đang mở ({@code null}: đơn mới) và số sản phẩm của đơn mới (hiện trên tab). */
	void setActive(String draftId, int items) {
		if (java.util.Objects.equals(activeId, draftId) && newOrderItems == items) {
			return;
		}
		activeId = draftId;
		newOrderItems = items;
		render();
	}

	List<DraftSummaryDto> drafts() {
		return drafts;
	}

	private void render() {
		getChildren().clear();
		getChildren().add(newTab());
		int shown = 0;
		List<DraftSummaryDto> overflow = new java.util.ArrayList<>();
		for (DraftSummaryDto draft : drafts) {
			if (shown < MAX_TABS || draft.orderId().equals(activeId)) {
				getChildren().add(tab(draft));
				shown++;
			} else {
				overflow.add(draft);
			}
		}
		MenuButton more = new MenuButton(overflow.isEmpty() ? null : "Đơn tạm khác (" + overflow.size() + ")");
		more.setId("draft-more");
		more.getStyleClass().add("ob-icon-button");
		more.setGraphic(Icons.of(Icons.MORE, 16));
		more.setFocusTraversable(false);
		for (DraftSummaryDto draft : overflow) {
			MenuItem item = new MenuItem(title(draft) + " · " + meta(draft));
			item.setOnAction(e -> actions.open(draft.orderId()));
			more.getItems().add(item);
		}
		if (!overflow.isEmpty()) {
			more.getItems().add(new SeparatorMenuItem());
		}
		more.getItems().addAll(commonItems());
		getChildren().add(more);
	}

	private List<MenuItem> commonItems() {
		MenuItem reload = new MenuItem("Tải lại danh sách đơn tạm", Icons.of(Icons.REFRESH));
		reload.setOnAction(e -> actions.reload());
		MenuItem deleteMine = new MenuItem("Xóa toàn bộ đơn tạm của tôi", Icons.of(Icons.DELETE));
		deleteMine.setId("draft-delete-mine");
		deleteMine.setOnAction(e -> actions.deleteMine());
		return List.of(reload, deleteMine);
	}

	private Node newTab() {
		Label title = Ui.label("Đơn mới", "ob-draft-tab-title");
		Label meta = Ui.label(activeId == null && newOrderItems > 0 ? newOrderItems + " sản phẩm" : "Đang lập",
				"ob-draft-tab-meta");
		HBox tab = new HBox(Icons.of(SalesIcons.CART, 16), new VBox(0, title, meta));
		tab.getStyleClass().add("ob-draft-tab");
		if (activeId == null) {
			tab.getStyleClass().add("active");
		}
		tab.setId("draft-tab-new");
		tab.setOnMouseClicked(e -> actions.openNew());
		return tab;
	}

	private Node tab(DraftSummaryDto draft) {
		Label title = Ui.label(title(draft), "ob-draft-tab-title");
		title.setMaxWidth(150);
		Label meta = Ui.label(meta(draft), "ob-draft-tab-meta");
		Button close = Ui.iconButton(Icons.CLOSE, "Xoá đơn tạm " + draft.orderId());
		close.setId("draft-delete-" + draft.orderId());
		close.setFocusTraversable(false);
		close.setOnAction(e -> {
			e.consume();
			actions.delete(draft.orderId());
		});
		HBox tab = new HBox(Icons.of(SalesIcons.DRAFT, 16), new VBox(0, title, meta), close);
		tab.getStyleClass().add("ob-draft-tab");
		if (draft.orderId().equals(activeId)) {
			tab.getStyleClass().add("active");
		}
		tab.setId("draft-tab-" + draft.orderId());
		tab.setOnMouseClicked(e -> actions.open(draft.orderId()));
		Tooltip tooltip = new Tooltip(tooltipText(draft, details.get(draft.orderId())));
		tooltip.setOnShowing(e -> loadDetail(draft, tooltip));
		Tooltip.install(tab, tooltip);
		return tab;
	}

	private void loadDetail(DraftSummaryDto draft, Tooltip tooltip) {
		if (details.containsKey(draft.orderId())) {
			return;
		}
		Tasks.call(() -> ClientContext.api().draft(draft.orderId())).onSuccess(detail -> {
			details.put(draft.orderId(), detail);
			tooltip.setText(tooltipText(draft, detail));
		}).onError(error -> tooltip.setText(tooltipText(draft, null) + "\nKhông tải được chi tiết")).start();
	}

	static String title(DraftSummaryDto draft) {
		return draft.customerName() == null || draft.customerName().isBlank() ? draft.orderId()
				: draft.customerName();
	}

	static String meta(DraftSummaryDto draft) {
		return draft.itemCount() + " sp · " + (draft.createdAt() == null ? draft.orderId()
				: TIME.format(draft.createdAt()));
	}

	static String tooltipText(DraftSummaryDto draft, DraftDto detail) {
		StringBuilder text = new StringBuilder(draft.orderId()).append(" · ").append(title(draft));
		if (draft.employeeName() != null) {
			text.append("\nNgười lưu: ").append(draft.employeeName());
		}
		if (detail != null) {
			for (DraftLineDto line : detail.lines()) {
				text.append("\n").append(line.quantity()).append(" × ").append(line.productName());
			}
			if (detail.voucherCode() != null && !detail.voucherCode().isBlank()) {
				text.append("\nVoucher: ").append(detail.voucherCode());
			}
		}
		return text.toString();
	}

	/** F3: menu chọn đơn tạm bằng bàn phím. */
	void showMenu() {
		ContextMenu menu = new ContextMenu();
		menu.setId("draft-menu");
		MenuItem fresh = new MenuItem("Đơn mới");
		fresh.setOnAction(e -> actions.openNew());
		menu.getItems().add(fresh);
		for (DraftSummaryDto draft : drafts) {
			MenuItem item = new MenuItem(draft.orderId() + " · " + title(draft) + " · " + meta(draft));
			item.setOnAction(e -> actions.open(draft.orderId()));
			menu.getItems().add(item);
		}
		menu.getItems().add(new SeparatorMenuItem());
		menu.getItems().addAll(commonItems());
		menu.show(this, Side.BOTTOM, 0, 0);
	}
}
