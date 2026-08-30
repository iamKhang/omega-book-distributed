package com.omegabook.fx.screens.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferLineDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DocumentView;
import com.omegabook.fx.view.EditingCell;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.LineEditor;
import com.omegabook.fx.view.ListQuery;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Chuyển kho giữa các cửa hàng (thay {@code StockTransfer_GUI}): cửa hàng chuyển xuất kho ngay khi lập phiếu; cửa
 * hàng nhận xác nhận số thực nhận (thiếu thì ghi chú); huỷ phiếu đang chuyển nhập lại kho cửa hàng chuyển. Chỉ
 * chuyển hàng bán được.
 */
public final class TransfersView extends DocumentView<TransferDto> {

	private final DocFilters filters = new DocFilters(Permission.TRANSFER_VIEW, false, TransferStatus.IN_TRANSIT,
			TransferStatus.RECEIVED, TransferStatus.CANCELLED);
	private final Opener opener = new Opener();

	public TransfersView() {
		StockStyles.apply(this);
		setId("transfers-view");
		build();
		filters.loadChoices();
	}

	@Override
	protected String title() {
		return "Chuyển kho";
	}

	@Override
	protected String subtitle() {
		return "Xuất chuyển sang cửa hàng khác; cửa hàng nhận xác nhận số thực nhận";
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu chuyển";
	}

	@Override
	protected List<Filter> filters() {
		return filters.filters();
	}

	@Override
	protected List<TableColumn<TransferDto, ?>> columns() {
		return List.of(Columns.text("Mã phiếu", TransferDto::transferId, 140),
				Columns.dateTime("Ngày lập", TransferDto::createdAt),
				Columns.text("Từ cửa hàng", TransferDto::fromStoreName, 150),
				Columns.text("Đến cửa hàng", TransferDto::toStoreName, 150),
				Columns.badge("Trạng thái", TransferDto::status, Tones::transfer, 120),
				Columns.integer("Số lượng", TransferDto::totalQuantity, 80),
				Columns.formatted("Thiếu", TransferDto::shortage, StockParts::blankZero, 70),
				Columns.text("Người lập", TransferDto::createdByName, 150));
	}

	@Override
	protected PageResponse<TransferDto> search(ListQuery query, int page, int size) {
		return api().transfers(filters.query(query), page, size);
	}

	@Override
	protected TransferDto load(String id) {
		return api().transfer(id);
	}

	@Override
	protected String idOf(TransferDto item) {
		return item.transferId();
	}

	@Override
	protected double drawerWidth() {
		return 860;
	}

	@Override
	protected String detailTitle(TransferDto value) {
		return "Phiếu chuyển kho " + value.transferId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.TRANSFERS), "Chưa có phiếu chuyển kho",
				"Lập phiếu chuyển để điều hàng bán được sang cửa hàng khác trong chuỗi.");
	}

	@Override
	protected Node detail(TransferDto transfer) {
		boolean received = transfer.status() == TransferStatus.RECEIVED;
		VBox box = new VBox(
				StockParts.docHero(transfer.transferId(),
						new StatusBadge(Formats.label(transfer.status()), Tones.transfer(transfer.status())),
						transfer.fromStoreName() + " → " + transfer.toStoreName()),
				new StatusTimeline(StatusTimeline.transfer(transfer)),
				StockParts.totalBar(
						StockParts.total("transfer-quantity", "Số lượng chuyển",
								Formats.number(transfer.totalQuantity()) + " cái", Tone.ACCENT),
						StockParts.total("transfer-shortage", "Nhận thiếu",
								received ? Formats.number(transfer.shortage()) : "—",
								received && transfer.shortage() > 0 ? Tone.DANGER : null)));
		if (received && transfer.shortage() > 0) {
			box.getChildren().add(StockParts.callout(Icons.WARNING, "Cửa hàng nhận báo thiếu "
					+ transfer.shortage() + " sản phẩm; số thiếu không nhập kho nơi nhận.", Tone.WARNING));
		}
		var grid = grid().field("Từ cửa hàng", transfer.fromStoreName()).field("Đến cửa hàng", transfer.toStoreName())
				.field("Người lập", transfer.createdByName() + " lúc " + Formats.dateTime(transfer.createdAt()));
		if (transfer.closedAt() != null) {
			grid.field(transfer.status() == TransferStatus.CANCELLED ? "Người huỷ" : "Người nhận",
					StockParts.text(transfer.closedByName()) + " lúc " + Formats.dateTime(transfer.closedAt()));
		}
		grid.wide("Ghi chú", transfer.note());
		if (transfer.receiveNote() != null) {
			grid.wide(transfer.status() == TransferStatus.CANCELLED ? "Lí do huỷ" : "Ghi chú khi nhận",
					transfer.receiveNote());
		}
		box.getChildren().addAll(StockParts.section("Thông tin", grid), StockParts.section(
				"Dòng hàng (" + transfer.lines().size() + ")",
				StockParts.table("transfer-lines", transfer.lines(), lineColumns(), 12)));
		box.getStyleClass().add("ob-doc");
		return box;
	}

	private static List<TableColumn<TransferLineDto, ?>> lineColumns() {
		return List.of(Columns.text("Mã sản phẩm", TransferLineDto::productId, 110),
				Columns.text("Tên sản phẩm", TransferLineDto::productName, 240),
				Columns.integer("Chuyển", TransferLineDto::quantity, 80),
				Columns.formatted("Thực nhận", TransferLineDto::receivedQuantity,
						value -> value == null ? "" : Formats.number(value), 90),
				StockParts.signed("Lệch", l -> l.receivedQuantity() == null ? null
						: l.receivedQuantity() - l.quantity(), 70, true),
				Columns.text("Ghi chú", TransferLineDto::note, 200));
	}

	// ---------------------------------------------------------------- thao tác

	private static boolean inTransit(TransferDto transfer) {
		return transfer != null && transfer.status() == TransferStatus.IN_TRANSIT;
	}

	@Override
	protected List<Action<TransferDto>> actions() {
		return List.of(Action.<TransferDto>global("Lập phiếu chuyển", Icons.ADD, this::create)
				.requires(Permission.TRANSFER_CREATE).primary(),
				Action.<TransferDto>onItem("Nhận hàng", Icons.SAVE, this::receive)
						.requires(Permission.TRANSFER_RECEIVE).visibleWhen(TransfersView::inTransit)
						.enabledWhen(t -> Stores.isHome(t.toStoreId()), "Chỉ cửa hàng nhận mới xác nhận nhận hàng")
						.primary(),
				Action.<TransferDto>onItem("Huỷ phiếu", Icons.DELETE, this::cancel)
						.requires(Permission.TRANSFER_CANCEL).visibleWhen(TransfersView::inTransit)
						.enabledWhen(t -> Stores.canAt(Permission.TRANSFER_CANCEL, t.fromStoreId()),
								"Chỉ cửa hàng chuyển mới huỷ được phiếu")
						.danger());
	}

	private void create() {
		opener.run(this, () -> api().stores(), stores -> {
			List<StoreDto> others = com.omegabook.fx.screens.staff.Staff.operating(stores, null).stream()
					.filter(s -> !Stores.isHome(s.storeId())).toList();
			if (others.isEmpty()) {
				Toasts.warning("Không có cửa hàng nào khác để chuyển hàng tới");
				return;
			}
			openCreate(this, api(), others).ifPresent(created -> {
				Toasts.success("Đã xuất chuyển " + created.transferId() + " đến " + created.toStoreName());
				reloadFirstPage(created.transferId());
			});
		}, "Không tải được danh sách cửa hàng: ");
	}

	static Optional<TransferDto> openCreate(Node owner, OmegaBookApi api, List<StoreDto> stores) {
		List<Choice<String>> choices = new ArrayList<>();
		for (StoreDto store : stores) {
			choices.add(new Choice<>(store.name(), store.storeId()));
		}
		ChoiceField<String> to = new ChoiceField<>(choices);
		to.setId("transfer-to");
		to.setPrefWidth(260);
		TextField note = new TextField();
		note.setId("transfer-note");
		note.setPromptText("Ghi chú cho cửa hàng nhận");
		LineEditor lines = new LineEditor();
		lines.setPrefHeight(320);
		VBox noteBox = StockParts.field("Ghi chú", note);
		HBox.setHgrow(noteBox, Priority.ALWAYS);
		HBox header = new HBox(Ui.SPACE_4, StockParts.field("Từ cửa hàng",
				Ui.label(StockParts.orDash(Stores.homeName()), "ob-scope")), StockParts.field("Đến cửa hàng", to),
				noteBox);
		header.getStyleClass().add("ob-form-row");
		VBox content = new VBox(Ui.SPACE_3, header, lines, StockParts.callout(Icons.INFO,
				"Hàng bán được được xuất khỏi kho ngay khi lập phiếu; cửa hàng nhận xác nhận số thực nhận để nhập kho.",
				Tone.INFO));
		content.getStyleClass().add("ob-doc-form");
		content.setPrefWidth(820);
		StockStyles.apply(content);
		@SuppressWarnings("unchecked")
		FormDialog<TransferDto>[] form = new FormDialog[1];
		form[0] = FormDialog.create(owner, "Lập phiếu chuyển kho", content, "Xuất chuyển", () -> {
			String toStore = to.selectedValue();
			if (toStore == null) {
				form[0].error("Chưa chọn cửa hàng nhận");
				return null;
			}
			String problem = lines.validateRows();
			if (problem != null) {
				form[0].error(problem);
				return null;
			}
			TransferRequest request = new TransferRequest(toStore, StockRequests.textOrNull(note.getText()),
					StockRequests.lines(lines.rows(), false));
			return () -> api.createTransfer(request);
		});
		return FitDialog.show(form[0]);
	}

	private void receive(TransferDto shown) {
		String id = shown.transferId();
		opener.run(this, () -> api().transfer(id), fresh -> {
			if (!inTransit(fresh)) {
				Toasts.warning("Phiếu " + id + " không còn đang chuyển (" + Formats.label(fresh.status()) + ")");
				display(fresh);
				reload(id);
				return;
			}
			openReceive(this, api(), fresh).ifPresent(done -> {
				Toasts.success("Đã nhận hàng " + done.transferId()
						+ (done.shortage() > 0 ? ", thiếu " + done.shortage() + " sản phẩm" : ""));
				display(done);
				reload(done.transferId());
			});
		}, "Không tải được phiếu chuyển: ");
	}

	static Optional<TransferDto> openReceive(Node owner, OmegaBookApi api, TransferDto transfer) {
		TransferReceipt plan = new TransferReceipt(transfer);
		TableView<TransferReceipt.Line> table = new TableView<>(FXCollections.observableArrayList(plan.lines()));
		table.setId("transfer-receive-table");
		table.setEditable(true);
		table.getStyleClass().addAll("ob-table", Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		TableColumn<TransferReceipt.Line, Integer> received = new TableColumn<>("Thực nhận");
		received.setCellValueFactory(cell -> cell.getValue().received);
		received.setCellFactory(c -> editable(new EditingCell<>(Converters.INTEGER, "number")));
		received.setOnEditCommit(e -> e.getRowValue().received.set(e.getNewValue()));
		received.setPrefWidth(100);
		TableColumn<TransferReceipt.Line, String> noteColumn = new TableColumn<>("Ghi chú");
		noteColumn.setCellValueFactory(cell -> cell.getValue().note);
		noteColumn.setCellFactory(c -> editable(new EditingCell<>(Converters.TEXT, null)));
		noteColumn.setOnEditCommit(e -> e.getRowValue().note.set(e.getNewValue()));
		noteColumn.setPrefWidth(220);
		TableColumn<TransferReceipt.Line, Number> shortage = new TableColumn<>("Thiếu");
		shortage.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().shortage()));
		shortage.setCellFactory(c -> new TableCell<>() {
			{
				getStyleClass().add("number");
			}

			@Override
			protected void updateItem(Number item, boolean empty) {
				super.updateItem(item, empty);
				getStyleClass().remove("qty-out");
				if (empty || item == null || item.intValue() == 0) {
					setText(null);
					return;
				}
				setText(Formats.number(item.intValue()));
				getStyleClass().add("qty-out");
			}
		});
		shortage.setPrefWidth(70);
		table.getColumns().setAll(List.of(Columns.text("Mã sản phẩm", l -> l.line().productId(), 110),
				Columns.text("Tên sản phẩm", l -> l.line().productName(), 240),
				Columns.integer("Chuyển", l -> l.line().quantity(), 80), received, shortage, noteColumn));
		table.setPrefHeight(Math.min(420, 44 + 40 * Math.max(3, plan.lines().size())));
		Label totalShortage = Ui.label("", "ob-total-value");
		totalShortage.setId("transfer-receive-shortage");
		Label totalReceived = Ui.label("", "ob-total-value");
		totalReceived.setId("transfer-receive-received");
		Runnable update = () -> {
			totalReceived.setText(Formats.number(plan.received()) + "/" + Formats.number(plan.sent()));
			totalShortage.setText(Formats.number(plan.shortage()));
			table.refresh();
		};
		plan.lines().forEach(line -> line.received.addListener((obs, old, now) -> update.run()));
		update.run();
		TextField note = new TextField();
		note.setId("transfer-receive-note");
		note.setPromptText("Ghi chú chung khi nhận");
		VBox noteBox = StockParts.field("Ghi chú", note);
		VBox receivedBox = new VBox(Ui.label("Thực nhận/chuyển", "ob-total-label"), totalReceived);
		receivedBox.getStyleClass().addAll("ob-total", Tone.ACCENT.styleClass());
		VBox shortageBox = new VBox(Ui.label("Thiếu (không nhập kho)", "ob-total-label"), totalShortage);
		shortageBox.getStyleClass().addAll("ob-total", Tone.DANGER.styleClass());
		VBox content = new VBox(Ui.SPACE_3,
				StockParts.callout(Icons.INFO, "Từ " + transfer.fromStoreName() + ". Số thực nhận mặc định bằng số"
						+ " chuyển; nhận thiếu thì sửa ô có nền màu và ghi chú lí do.", Tone.INFO),
				noteBox, table, StockParts.totalBar(receivedBox, shortageBox));
		content.getStyleClass().add("ob-doc-form");
		content.setPrefWidth(860);
		StockStyles.apply(content);
		@SuppressWarnings("unchecked")
		FormDialog<TransferDto>[] form = new FormDialog[1];
		form[0] = FormDialog.create(owner, "Nhận hàng chuyển kho " + transfer.transferId(), content,
				"Xác nhận nhận hàng", () -> {
					TransferReceipt.Problem problem = plan.validate();
					if (problem != null) {
						table.getSelectionModel().select(problem.index());
						table.scrollTo(problem.index());
						form[0].error(problem.message());
						return null;
					}
					var request = plan.request(note.getText());
					return (Callable<TransferDto>) () -> api.receiveTransfer(transfer.transferId(), request);
				});
		return FitDialog.show(form[0]);
	}

	private static <S, V> EditingCell<S, V> editable(EditingCell<S, V> cell) {
		cell.getStyleClass().add("editable-cell");
		return cell;
	}

	private void cancel(TransferDto transfer) {
		Dialogs.askReason(this, "Huỷ phiếu " + transfer.transferId(),
				"Hàng sẽ được nhập lại kho cửa hàng chuyển. Lí do huỷ:")
				.ifPresent(reason -> act(() -> api().cancelTransfer(transfer.transferId(), reason),
						"Đã huỷ phiếu " + transfer.transferId(), "Không huỷ được phiếu: "));
	}
}
