package com.omegabook.fx.screens.inventory;

import java.util.List;
import java.util.Optional;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DocumentView;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.LineEditor;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Xuất huỷ hàng hỏng, mất (thay {@code WriteOff_GUI}): trừ kho ngay khi lập phiếu, giá trị tính theo giá vốn. Mặc
 * định lấy từ hàng lỗi; đổi sang hàng bán được ở cột "Lấy từ" (mất hàng, hư hỏng chưa tách).
 */
public final class WriteOffsView extends DocumentView<WriteOffDto> {

	private final DocFilters filters = new DocFilters(Permission.WRITE_OFF_VIEW, false);
	private final Opener opener = new Opener();

	public WriteOffsView() {
		StockStyles.apply(this);
		setId("write-offs-view");
		build();
		filters.loadChoices();
	}

	@Override
	protected String title() {
		return "Xuất huỷ";
	}

	@Override
	protected String subtitle() {
		return "Huỷ hàng hỏng, mất; trừ kho ngay theo giá vốn";
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu xuất huỷ";
	}

	@Override
	protected List<Filter> filters() {
		return filters.filters();
	}

	@Override
	protected List<TableColumn<WriteOffDto, ?>> columns() {
		return List.of(Columns.text("Mã phiếu", WriteOffDto::writeOffId, 140),
				Columns.dateTime("Ngày lập", WriteOffDto::createdAt),
				Columns.text("Cửa hàng", WriteOffDto::storeName, 150),
				Columns.text("Người lập", WriteOffDto::employeeName, 150),
				Columns.text("Lí do", WriteOffDto::reason, 240), Columns.money("Giá trị", WriteOffDto::total, 120));
	}

	@Override
	protected PageResponse<WriteOffDto> search(ListQuery query, int page, int size) {
		return api().writeOffs(filters.query(query), page, size);
	}

	@Override
	protected WriteOffDto load(String id) {
		return api().writeOff(id);
	}

	@Override
	protected String idOf(WriteOffDto item) {
		return item.writeOffId();
	}

	@Override
	protected double drawerWidth() {
		return 820;
	}

	@Override
	protected String detailTitle(WriteOffDto value) {
		return "Phiếu xuất huỷ " + value.writeOffId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.WRITE_OFFS), "Chưa có phiếu xuất huỷ",
				"Lập phiếu khi hàng hỏng không trả được nhà cung cấp hoặc bị mất.");
	}

	@Override
	protected Node detail(WriteOffDto item) {
		VBox box = new VBox(StockParts.docHero(item.writeOffId(), null, item.storeName()),
				StockParts.totalBar(StockParts.total("write-off-total", "Giá trị (giá vốn)",
						Formats.money(item.total()), Tone.DANGER)),
				StockParts.section("Thông tin", grid().field("Cửa hàng", item.storeName())
						.field("Người lập", item.employeeName() + " lúc " + Formats.dateTime(item.createdAt()))
						.wide("Lí do", item.reason())),
				StockParts.section("Dòng hàng (" + item.lines().size() + ")",
						StockParts.table("write-off-lines", item.lines(), StockParts.stockLineColumns(), 12)));
		box.getStyleClass().add("ob-doc");
		return box;
	}

	@Override
	protected List<Action<WriteOffDto>> actions() {
		return List.of(Action.<WriteOffDto>global("Lập phiếu xuất huỷ", Icons.ADD, this::create)
				.requires(Permission.WRITE_OFF_CREATE).primary());
	}

	private void create() {
		opener.run(() -> open(this, api()).ifPresent(created -> {
			Toasts.success("Đã xuất huỷ " + created.writeOffId() + ", giá trị " + Formats.money(created.total()));
			reloadFirstPage(created.writeOffId());
		}));
	}

	static Optional<WriteOffDto> open(Node owner, OmegaBookApi api) {
		TextField reason = new TextField();
		reason.setId("write-off-reason");
		reason.setPromptText("Ví dụ: sách rách, ướt không bán được");
		LineEditor lines = new LineEditor(LineEditor.Option.BUCKET).defaultBucket(StockBucket.DAMAGED);
		lines.setPrefHeight(320);
		VBox content = new VBox(Ui.SPACE_3, StockParts.field("Lí do xuất huỷ", reason), lines,
				StockParts.callout(Icons.WARNING, "Hàng bị trừ khỏi kho ngay và không khôi phục được. Mặc định lấy"
						+ " từ hàng lỗi; đổi cột \"Lấy từ\" nếu huỷ hàng bán được.", Tone.WARNING));
		content.getStyleClass().add("ob-doc-form");
		content.setPrefWidth(820);
		StockStyles.apply(content);
		@SuppressWarnings("unchecked")
		FormDialog<WriteOffDto>[] form = new FormDialog[1];
		form[0] = FormDialog.create(owner, "Lập phiếu xuất huỷ", content, "Xuất huỷ", () -> {
			if (reason.getText() == null || reason.getText().isBlank()) {
				form[0].error("Vui lòng nhập lí do xuất huỷ");
				reason.requestFocus();
				return null;
			}
			String problem = lines.validateRows();
			if (problem != null) {
				form[0].error(problem);
				return null;
			}
			WriteOffRequest request = new WriteOffRequest(reason.getText().trim(),
					StockRequests.lines(lines.rows(), true));
			if (!Dialogs.confirmDanger(lines, "Xuất huỷ", "Hàng sẽ bị trừ khỏi kho và không khôi phục được. Tiếp tục?",
					null, "Xuất huỷ")) {
				return null;
			}
			return () -> api.createWriteOff(request);
		});
		return FitDialog.show(form[0]);
	}
}
