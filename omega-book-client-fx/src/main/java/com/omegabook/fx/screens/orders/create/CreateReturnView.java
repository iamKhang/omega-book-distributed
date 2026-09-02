package com.omegabook.fx.screens.orders.create;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.print.ReturnPdfWriter;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnQuoteDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.orders.OrderFiles;
import com.omegabook.fx.screens.orders.OrderParts;
import com.omegabook.fx.screens.orders.OrderText;
import com.omegabook.fx.screens.orders.OrdersNav;
import com.omegabook.fx.screens.orders.OrdersStyles;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Tạo đơn đổi trả từng bước (thay {@code CreateReturnOrder_GUI}): 1. tìm hoá đơn (hạn 7 ngày, số lượng còn lại);
 * 2. chọn hàng trả, số lượng, phần còn nguyên vẹn (nhập lại kho) và hàng lỗi; 3. trả hàng (hoàn tiền) hoặc đổi sang
 * hàng khác (có thể đắt hơn hay rẻ hơn); 4. xem tiền hoàn / tiền khách trả thêm do server tính, nhập lí do và tài khoản
 * nhận tiền hoàn, rồi lập đơn (đơn chờ xác nhận). Bảng tóm tắt bên phải luôn hiện số tiền.
 * <p>
 * Đổi hoá đơn thì mọi lựa chọn bị xoá. Mọi số tiền do server tính lại sau mỗi thay đổi; kết quả cũ về muộn bị bỏ qua,
 * và không lập đơn khi số tiền đang hiện chưa khớp với lựa chọn.
 */
public final class CreateReturnView extends BorderPane {

	static final int STEPS = 4;
	private static final String[] STEP_NAMES = { "Hoá đơn", "Hàng trả", "Hình thức", "Xác nhận" };

	private final OmegaBookApi api = ClientContext.api();

	// bước 1
	private final CustomTextField billField = new CustomTextField();
	private final Button find = Ui.primary("Tìm hoá đơn", Icons.SEARCH);
	private final VBox billCard = new VBox(Ui.SPACE_3);
	// bước 2
	private final VBox linesBox = new VBox(Ui.SPACE_2);
	private final List<LineRow> rows = new ArrayList<>();
	// bước 3
	private final ToggleGroup typeGroup = new ToggleGroup();
	private final ToggleButton refundType = new ToggleButton("Trả hàng (hoàn tiền)");
	private final ToggleButton exchangeType = new ToggleButton("Đổi hàng");
	private final TextField exchangeCode = new TextField();
	private final Spinner<Integer> exchangeQuantity = new Spinner<>(new IntegerSpinnerValueFactory(1, 999, 1));
	private final Button exchangeAdd = Ui.button("Thêm", Icons.ADD);
	private final VBox exchangeArea = new VBox(Ui.SPACE_3);
	private final VBox exchangeItems = new VBox(Ui.SPACE_2);
	private final HBox refundInfo = OrderParts.callout(Icons.INFO,
			"Khách trả hàng và nhận lại tiền qua chuyển khoản. Muốn đổi sang sản phẩm khác, chọn \"Đổi hàng\".",
			Tone.INFO);
	// bước 4
	private final VBox review = new VBox(Ui.SPACE_2);
	private final TextArea reason = new TextArea();
	private final Label reasonError = Ui.label("", "ob-field-error");
	private final TextField bankName = new TextField();
	private final TextField bankNumber = new TextField();
	private final TextField bankHolder = new TextField();
	private final Label bankNameError = Ui.label("", "ob-field-error");
	private final Label bankNumberError = Ui.label("", "ob-field-error");
	private final Label bankHolderError = Ui.label("", "ob-field-error");
	private final VBox bankBox = new VBox(Ui.SPACE_2);
	private final VBox notes = new VBox(Ui.SPACE_2);
	// tóm tắt, điều hướng
	private final VBox summary = new VBox(Ui.SPACE_3);
	private final Button[] stepButtons = new Button[STEPS];
	private final StackPane page = new StackPane();
	private final VBox[] pages = new VBox[STEPS];
	private final Button back = Ui.button("Quay lại", Icons.BACK);
	private final Button next = Ui.primary("Tiếp tục", Icons.NEXT);
	private final Button submit = Ui.primary("Tạo đơn đổi trả", Icons.SAVE);
	private final HBox nav = new HBox();
	private final PauseTransition quoteDelay = new PauseTransition(Duration.millis(250));

	private ReturnableBillDto bill;
	private BillDto fullBill;
	private ReturnDraft draft;
	private ReturnQuoteDto quote;
	private ReturnQuoteRequest quotedFor;
	private String quoteError;
	private boolean quoting;
	private boolean loadingBill;
	private boolean submitting;
	private boolean printing;
	private int billRequest;
	private int quoteRequest;
	private int step = 1;
	private ReturnOrderDto created;

	public CreateReturnView() {
		OrdersStyles.apply(this);
		setId("create-return-view");
		getStyleClass().add("ob-create-return");
		build();
		render();
		String pending = OrdersNav.takePendingReturnBill();
		if (pending != null) {
			billField.setText(pending);
			findBill();
		} else {
			Platform.runLater(billField::requestFocus);
		}
	}

	// ---------------------------------------------------------------- dựng

	private void build() {
		VBox titles = new VBox(2, Ui.label("Tạo đơn đổi trả", "ob-page-title"),
				Ui.label("Đổi hoặc trả hàng trong 7 ngày kể từ ngày mua. Đơn chờ xác nhận ở Quản lí đơn đổi trả.",
						"ob-page-subtitle"));
		HBox steps = new HBox();
		steps.getStyleClass().add("orders-steps");
		for (int i = 0; i < STEPS; i++) {
			int target = i + 1;
			Label index = Ui.label(String.valueOf(target), "orders-step-index");
			Button button = new Button(STEP_NAMES[i], index);
			button.getStyleClass().add("orders-step");
			button.setId("return-step-" + target);
			button.setOnAction(e -> go(target));
			stepButtons[i] = button;
			if (i > 0) {
				Region line = new Region();
				line.getStyleClass().add("orders-step-line");
				steps.getChildren().add(line);
			}
			steps.getChildren().add(button);
		}

		pages[0] = billPage();
		pages[1] = linesPage();
		pages[2] = typePage();
		pages[3] = confirmPage();

		ScrollPane scroll = new ScrollPane(page);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		HBox.setHgrow(scroll, Priority.ALWAYS);

		summary.setId("return-summary");
		Card side = new Card("Tóm tắt");
		side.body(summary);
		side.setPrefWidth(340);
		side.setMinWidth(300);
		side.setMaxWidth(360);
		HBox body = new HBox(Ui.SPACE_4, scroll, side);
		VBox.setVgrow(body, Priority.ALWAYS);

		back.setId("return-back");
		next.setId("return-next");
		submit.setId("return-submit");
		back.setOnAction(e -> go(step - 1));
		next.setOnAction(e -> go(step + 1));
		submit.setOnAction(e -> submit());
		nav.getStyleClass().add("orders-nav");
		nav.getChildren().addAll(back, Ui.spacer(), next, submit);

		VBox root = new VBox(titles, steps, body, nav);
		root.getStyleClass().add("orders-wizard");
		setCenter(root);
		quoteDelay.setOnFinished(e -> requestQuote());
	}

	private VBox billPage() {
		billField.setId("return-bill-id");
		billField.setPromptText("Mã hoá đơn (HD...)");
		billField.setLeft(Icons.of(Icons.RECEIPT));
		billField.setOnAction(e -> findBill());
		HBox.setHgrow(billField, Priority.ALWAYS);
		find.setId("return-find");
		find.setOnAction(e -> findBill());
		HBox search = Ui.row(Ui.SPACE_2, billField, find);
		search.getStyleClass().add("orders-bill-search");
		Card searchCard = new Card("Tìm hoá đơn", "Nhập hoặc quét mã trên hoá đơn khách mang tới");
		searchCard.body(search);
		billCard.setId("return-bill-card");
		return new VBox(Ui.SPACE_4, searchCard, billCard);
	}

	private VBox linesPage() {
		linesBox.setId("return-lines");
		return new VBox(Ui.SPACE_3, OrderParts.callout(Icons.INFO,
				"Nhập \"SL trả\" cho sản phẩm khách mang lại; \"Nguyên vẹn\" là số được nhập lại kho, phần còn lại là "
						+ "hàng lỗi. Hàng khuyến mãi \"chỉ đổi hàng lỗi 1-1\" chỉ đổi đúng sản phẩm đó, cùng số lượng "
						+ "(tự thêm vào hàng đổi), không hoàn tiền.",
				Tone.INFO), linesBox);
	}

	private VBox typePage() {
		refundType.setId("return-type-refund");
		exchangeType.setId("return-type-exchange");
		refundType.setUserData(ReturnType.REFUND);
		exchangeType.setUserData(ReturnType.EXCHANGE);
		refundType.setToggleGroup(typeGroup);
		exchangeType.setToggleGroup(typeGroup);
		refundType.getStyleClass().add(Styles.LEFT_PILL);
		exchangeType.getStyleClass().add(Styles.RIGHT_PILL);
		refundType.setGraphic(Icons.of(Icons.MONEY, 16));
		exchangeType.setGraphic(Icons.of(org.kordamp.ikonli.material2.Material2OutlinedMZ.SWAP_HORIZ, 16));
		typeGroup.selectedToggleProperty().addListener((obs, old, now) -> {
			if (now == null) {
				if (old != null) {
					old.setSelected(true);
				}
				return;
			}
			if (draft != null && draft.type() != now.getUserData()) {
				changeType((ReturnType) now.getUserData());
			}
		});
		HBox segment = new HBox(refundType, exchangeType);
		segment.getStyleClass().add("orders-segment");

		exchangeCode.setId("exchange-code");
		exchangeCode.setPromptText("Mã sản phẩm, ISBN hoặc mã vạch");
		exchangeCode.setOnAction(e -> addExchange());
		HBox.setHgrow(exchangeCode, Priority.ALWAYS);
		exchangeQuantity.setId("exchange-qty");
		exchangeQuantity.setEditable(true);
		exchangeQuantity.setPrefWidth(100);
		exchangeQuantity.focusedProperty().addListener((obs, was, focused) -> {
			if (!focused) {
				LineRow.commit(exchangeQuantity);
			}
		});
		exchangeAdd.setId("exchange-add");
		exchangeAdd.setOnAction(e -> addExchange());
		exchangeItems.setId("exchange-items");
		Card exchangeCard = new Card("Hàng khách nhận", "Theo giá bán hiện tại (có giảm giá sản phẩm)");
		exchangeCard.body(Ui.row(Ui.SPACE_2, exchangeCode, Ui.label("SL", "text-muted"), exchangeQuantity,
				exchangeAdd)).body(exchangeItems);
		exchangeArea.getChildren().add(exchangeCard);
		return new VBox(Ui.SPACE_4, new VBox(Ui.SPACE_2, Ui.label("Khách muốn", "text-strong"), segment), refundInfo,
				exchangeArea);
	}

	private VBox confirmPage() {
		review.setId("return-review");
		reason.setId("return-reason");
		reason.setPromptText("Ví dụ: sách bị rách bìa, khách đổi ý...");
		reason.setPrefRowCount(3);
		reason.setWrapText(true);
		reason.textProperty().addListener((obs, old, text) -> hideError(reason, reasonError));
		Ui.show(false, reasonError);
		bankName.setId("return-bank-name");
		bankNumber.setId("return-bank-number");
		bankHolder.setId("return-bank-holder");
		bankName.setPromptText("VD: Vietcombank");
		bankNumber.setPromptText("6-20 chữ số");
		bankHolder.setPromptText("VD: NGUYEN VAN A");
		bankName.textProperty().addListener((obs, old, text) -> hideError(bankName, bankNameError));
		bankNumber.textProperty().addListener((obs, old, text) -> hideError(bankNumber, bankNumberError));
		bankHolder.textProperty().addListener((obs, old, text) -> hideError(bankHolder, bankHolderError));
		Ui.show(false, bankNameError, bankNumberError, bankHolderError);
		bankBox.setId("return-bank");
		bankBox.getChildren().addAll(field("Ngân hàng", bankName, bankNameError),
				field("Số tài khoản", bankNumber, bankNumberError), field("Chủ tài khoản", bankHolder, bankHolderError),
				OrderParts.note("Kế toán chuyển khoản trong 7 ngày sau khi đơn được xác nhận. Nhân viên không chi "
						+ "tiền mặt từ két."));
		notes.setId("return-notes");
		Card reasonCard = new Card("Lí do đổi trả");
		reasonCard.body(new VBox(Ui.SPACE_1, reason, reasonError));
		Card bankCard = new Card("Tài khoản nhận tiền hoàn", "Tiền hoàn chỉ chuyển khoản");
		bankCard.body(bankBox);
		bankCard.setId("return-bank-card");
		Card reviewCard = new Card("Kiểm tra lại");
		reviewCard.body(review);
		return new VBox(Ui.SPACE_4, reviewCard, reasonCard, bankCard, notes);
	}

	private static VBox field(String label, Node control, Label error) {
		return new VBox(2, Ui.label(label, "ob-field-label"), control, error);
	}

	private static void hideError(Node control, Label error) {
		control.getStyleClass().remove("ob-invalid");
		Ui.show(false, error);
	}

	private static void showError(Node control, Label error, String message) {
		error.setText(message);
		Ui.show(true, error);
		if (!control.getStyleClass().contains("ob-invalid")) {
			control.getStyleClass().add("ob-invalid");
		}
	}

	// ---------------------------------------------------------------- hoá đơn

	/** Hoá đơn đổi trả được và hoá đơn đầy đủ (voucher; {@code null} nếu không tải được). */
	private record Loaded(ReturnableBillDto returnable, BillDto bill) {
	}

	private void findBill() {
		String orderId = billField.getText() == null ? "" : billField.getText().trim();
		if (orderId.isEmpty()) {
			Toasts.warning("Vui lòng nhập mã hóa đơn");
			billField.requestFocus();
			return;
		}
		load(orderId, true);
	}

	/** Tải hoá đơn; {@code announce}: báo khi hoá đơn không còn đổi trả được. */
	private void load(String orderId, boolean announce) {
		int request = ++billRequest;
		loadingBill = true;
		billCard.getChildren().setAll(Skeleton.lines(5, 360));
		render();
		Tasks.call(() -> new Loaded(api.returnableBill(orderId), optionalBill(orderId))).disable(find, billField)
				.onSuccess(loaded -> {
					if (request != billRequest) {
						return;
					}
					loadingBill = false;
					show(loaded, announce);
				}).onError(error -> {
					if (request != billRequest) {
						return;
					}
					loadingBill = false;
					reset(null, null);
					billCard.getChildren().setAll(new EmptyState(Icons.SEARCH, "Không tải được hoá đơn",
							Toasts.message(error)));
					Toasts.error("Không thể tải hóa đơn: ", error);
					render();
				}).start();
	}

	/** Hoá đơn gốc trả bằng ví MoMo: tiền hoàn đi qua API hoàn tiền của MoMo. */
	private boolean refundsToWallet() {
		return fullBill != null && fullBill.paymentMethod() == com.omegabook.common.enums.PaymentMethod.MOMO;
	}

	private BillDto optionalBill(String orderId) {
		try {
			return api.bill(orderId);
		} catch (RuntimeException e) {
			return null; // chỉ để biết voucher của hoá đơn
		}
	}

	private void show(Loaded loaded, boolean announce) {
		reset(loaded.returnable(), loaded.bill());
		renderBillCard();
		if (announce && !bill.returnable()) {
			Toasts.warning(bill.notReturnableReason());
		}
		render();
	}

	/** Đổi hoá đơn: xoá mọi lựa chọn, số tiền, lí do, tài khoản. */
	private void reset(ReturnableBillDto value, BillDto full) {
		bill = value;
		fullBill = full;
		draft = value == null ? null : new ReturnDraft(value);
		created = null;
		quote = null;
		quotedFor = null;
		quoteError = null;
		quoting = false;
		quoteRequest++;
		quoteDelay.stop();
		step = 1;
		reason.clear();
		bankName.clear();
		bankNumber.clear();
		bankHolder.clear();
		exchangeCode.clear();
		exchangeQuantity.getValueFactory().setValue(1);
		typeGroup.selectToggle(refundType);
		rows.clear();
		linesBox.getChildren().clear();
		if (draft != null) {
			for (int i = 0; i < draft.lines().size(); i++) {
				int index = i;
				LineRow row = new LineRow(draft.lines().get(i), draft.editable(),
						value2 -> changeQuantity(index, value2), value2 -> changeRestock(index, value2),
						() -> returnAll(index));
				rows.add(row);
				linesBox.getChildren().add(row);
			}
		}
		if (value == null) {
			billCard.getChildren().clear();
		}
	}

	private void renderBillCard() {
		if (bill == null) {
			billCard.getChildren().setAll(new EmptyState(Icons.RECEIPT, "Nhập mã hoá đơn để bắt đầu",
					"Chỉ hoá đơn đã thanh toán, trong 7 ngày kể từ ngày mua."));
			return;
		}
		List<Node> badges = new ArrayList<>();
		var state = OrderParts.badge(bill.returnable() ? "Còn được đổi trả" : "Không đổi trả được",
				bill.returnable() ? Tone.SUCCESS : Tone.DANGER);
		state.setId("return-bill-state");
		badges.add(state);
		if (fullBill != null && fullBill.voucherCode() != null) {
			badges.add(OrderParts.badge("Voucher " + fullBill.voucherCode(), Tone.ACCENT));
		}
		Card card = new Card();
		card.body(OrderParts.hero(bill.orderId(), "Mua lúc " + Formats.dateTime(bill.orderAt()),
				OrderParts.badges(badges.toArray(Node[]::new))));
		card.body(new com.omegabook.fx.view.DetailGrid().field("Khách hàng", OrderText.customer(bill.customer()))
				.field("Khách đã trả", Formats.money(bill.totalDue()))
				.field("Hạn đổi trả", Formats.date(bill.returnDeadline()) + " (tính cả ngày đó)")
				.field("Sản phẩm", bill.lines().size() + " dòng"));
		if (!bill.returnable()) {
			HBox reasonBox = OrderParts.callout(Icons.ERROR, bill.notReturnableReason(), Tone.DANGER);
			reasonBox.setId("return-not-returnable");
			card.body(reasonBox);
		}
		billCard.getChildren().setAll(card);
	}

	// ---------------------------------------------------------------- hàng trả, hình thức

	private void changeQuantity(int index, int value) {
		if (draft == null) {
			return;
		}
		boolean switched = draft.setQuantity(index, value);
		rows.get(index).set(draft.quantity(index), draft.restock(index));
		if (switched) {
			Toasts.info("Hàng khuyến mãi không đổi trả: chỉ được đổi hàng lỗi lấy đúng sản phẩm đó");
		}
		changed();
	}

	private void changeRestock(int index, int value) {
		if (draft == null) {
			return;
		}
		draft.setRestock(index, value);
		rows.get(index).set(draft.quantity(index), draft.restock(index));
		changed();
	}

	private void returnAll(int index) {
		if (draft == null) {
			return;
		}
		changeQuantity(index, draft.lines().get(index).remainingQuantity());
	}

	private void changeType(ReturnType type) {
		if (!draft.setType(type)) {
			Toasts.info("Đang có hàng khuyến mãi đổi 1-1 nên đơn phải là \"Đổi hàng\"");
		}
		changed();
	}

	private void addExchange() {
		if (draft == null || !draft.editable()) {
			return;
		}
		String code = exchangeCode.getText() == null ? "" : exchangeCode.getText().trim();
		if (code.isEmpty()) {
			Toasts.warning("Vui lòng nhập mã sản phẩm khách nhận");
			exchangeCode.requestFocus();
			return;
		}
		if (draft.selectedLines().isEmpty()) {
			Toasts.warning("Hãy chọn sản phẩm khách trả trước");
			return;
		}
		LineRow.commit(exchangeQuantity);
		int quantity = exchangeQuantity.getValue();
		ReturnDraft target = draft;
		Tasks.call(() -> api.productByCode(code)).disable(exchangeAdd, exchangeCode).onSuccess(product -> {
			if (target != draft) {
				return;
			}
			String problem = draft.exchangeProblem(product.productId());
			if (problem != null) {
				Toasts.warning(problem);
				return;
			}
			Map<String, Integer> candidate = draft.withExchange(product.productId(), quantity);
			ReturnQuoteRequest request = draft.exchangeQuoteRequest(candidate);
			// Chỉ thêm khi server tính được giá (đủ tồn kho)
			Tasks.call(() -> api.quoteReturn(request)).disable(exchangeAdd, exchangeCode).onSuccess(result -> {
				if (target != draft || !Objects.equals(request, draft.exchangeQuoteRequest(candidate))) {
					return; // đơn đã đổi trong lúc chờ: bỏ qua
				}
				draft.setExchange(candidate);
				exchangeCode.clear();
				exchangeQuantity.getValueFactory().setValue(1);
				quoteDelay.stop();
				quoteRequest++;
				quote = result;
				quotedFor = request;
				quoteError = null;
				quoting = false;
				render();
			}).errorPrefix("Không thể thêm sản phẩm đổi: ").start();
		}).errorPrefix("Không thể thêm sản phẩm đổi: ").start();
	}

	private void removeExchange(String productId) {
		if (draft == null) {
			return;
		}
		if (!draft.removeExchange(productId)) {
			Toasts.info("Hàng đổi 1-1 cho sản phẩm lỗi: đặt \"SL trả\" về 0 để bỏ");
			return;
		}
		changed();
	}

	// ---------------------------------------------------------------- tính tiền (server)

	/** Lựa chọn vừa đổi: tính lại tiền sau một chút (gõ, bấm liên tục chỉ gọi server một lần). */
	private void changed() {
		quoteRequest++;
		if (draft != null && draft.quotable()) {
			quoting = true;
			quoteDelay.playFromStart();
		} else {
			quoteDelay.stop();
			quoting = false;
			quote = null;
			quotedFor = null;
			quoteError = null;
		}
		render();
	}

	private void requestQuote() {
		ReturnQuoteRequest request = draft == null ? null : draft.quoteRequest();
		int token = ++quoteRequest;
		if (request == null) {
			quoting = false;
			quote = null;
			quotedFor = null;
			render();
			return;
		}
		quoting = true;
		render();
		Tasks.call(() -> api.quoteReturn(request)).onSuccess(result -> {
			if (token != quoteRequest) {
				return;
			}
			quoting = false;
			quote = result;
			quotedFor = request;
			quoteError = null;
			render();
		}).onError(error -> {
			if (token != quoteRequest) {
				return;
			}
			quoting = false;
			quote = null;
			quotedFor = null;
			quoteError = Toasts.message(error);
			Toasts.error(null, error);
			if (billChanged(error)) {
				reloadBill();
			}
			render();
		}).start();
	}

	/** Số tiền đang hiện khớp với lựa chọn hiện tại. */
	boolean quoteFresh() {
		return draft != null && quote != null && !quoting && Objects.equals(quotedFor, draft.quoteRequest());
	}

	/** Lỗi cho thấy hoá đơn vừa thay đổi ở nơi khác (hết hạn, quầy khác vừa lập đơn): cần tải lại. */
	private static boolean billChanged(Throwable error) {
		return error instanceof ApiException api && (api.is(ApiErrorCode.RETURN_WINDOW_EXPIRED)
				|| api.is(ApiErrorCode.RETURN_QUANTITY_EXCEEDED) || api.is(ApiErrorCode.BILL_NOT_FOUND));
	}

	private void reloadBill() {
		if (bill != null) {
			Toasts.info("Đã tải lại hoá đơn " + bill.orderId() + ", vui lòng chọn lại hàng trả");
			load(bill.orderId(), true);
		}
	}

	// ---------------------------------------------------------------- bước

	/** Bước xa nhất được tới (các bước trước đã đủ). */
	int reachable() {
		if (created != null) {
			return STEPS;
		}
		if (draft == null || !draft.editable() || loadingBill) {
			return 1;
		}
		if (draft.selectedLines().isEmpty()) {
			return 2;
		}
		if (draft.problem() != null) {
			return 3;
		}
		return 4;
	}

	private void go(int target) {
		if (created != null || target < 1 || target > STEPS) {
			return;
		}
		if (target > reachable()) {
			String problem = target > 1 && (draft == null || !draft.editable())
					? bill == null ? "Vui lòng tìm hóa đơn cần đổi trả" : bill.notReturnableReason()
					: draft == null ? null : draft.problem();
			if (problem != null) {
				Toasts.warning(problem);
			}
			return;
		}
		step = target;
		render();
		if (step == 4) {
			Platform.runLater(reason::requestFocus);
		} else if (step == 3 && draft != null && draft.type() == ReturnType.EXCHANGE) {
			Platform.runLater(exchangeCode::requestFocus);
		}
	}

	// ---------------------------------------------------------------- lập đơn

	private void submit() {
		if (submitting || created != null) {
			return;
		}
		if (draft == null) {
			Toasts.warning("Vui lòng tìm hóa đơn cần đổi trả");
			return;
		}
		String problem = draft.problem();
		if (problem != null) {
			Toasts.warning(problem);
			return;
		}
		if (!quoteFresh()) {
			Toasts.warning(quoteError != null ? "Chưa tính được tiền: " + quoteError : "Đang tính tiền, vui lòng chờ");
			return;
		}
		String reasonProblem = ReturnDraft.reasonProblem(reason.getText());
		boolean ok = true;
		if (reasonProblem != null) {
			showError(reason, reasonError, reasonProblem);
			ok = false;
		}
		BankAccount bank = null;
		if (quote.refund() > 0 && refundsToWallet() && bankName.getText().isBlank() && bankNumber.getText().isBlank()
				&& bankHolder.getText().isBlank()) {
			// Hoá đơn trả bằng ví MoMo: server hoàn thẳng về ví, không cần tài khoản ngân hàng
		} else if (quote.refund() > 0) {
			bank = ReturnDraft.bankAccount(bankName.getText(), bankNumber.getText(), bankHolder.getText());
			Map<String, String> problems = ReturnDraft.bankProblems(bank);
			markBank(problems);
			if (!problems.isEmpty()) {
				ok = false;
				Toasts.warning("Vui lòng nhập đủ tài khoản ngân hàng của khách để nhận tiền hoàn");
			}
		}
		if (!ok) {
			(reasonProblem != null ? reason : bankName).requestFocus();
			return;
		}
		ReturnRequest request = draft.request(reason.getText(), bank);
		ReturnDraft target = draft;
		submitting = true;
		render();
		Tasks.call(() -> api.createReturn(request)).disable(submit, back, next, find, billField).onSuccess(order -> {
			submitting = false;
			if (target != draft) {
				return;
			}
			created = order;
			render();
			refreshBillQuietly(order.orderId());
		}).onError(error -> {
			submitting = false;
			markServerErrors(error);
			Toasts.error("Không thể tạo đơn đổi trả: ", error);
			if (billChanged(error)) {
				reloadBill();
			}
			render();
		}).start();
	}

	private void markBank(Map<String, String> problems) {
		mark(bankName, bankNameError, problems.get("bankName"));
		mark(bankNumber, bankNumberError, problems.get("accountNumber"));
		mark(bankHolder, bankHolderError, problems.get("accountHolder"));
	}

	private static void mark(Node control, Label error, String message) {
		if (message == null) {
			hideError(control, error);
		} else {
			showError(control, error, message);
		}
	}

	/** Lỗi kiểm tra dữ liệu của server theo từng ô (lí do, tài khoản ngân hàng). */
	private void markServerErrors(Throwable error) {
		if (!(error instanceof ApiException api) || api.error() == null || api.error().errors() == null) {
			return;
		}
		Map<String, String> errors = api.error().errors();
		if (errors.containsKey("reason")) {
			showError(reason, reasonError, errors.get("reason"));
		}
		if (errors.containsKey("bankAccount.bankName")) {
			showError(bankName, bankNameError, errors.get("bankAccount.bankName"));
		}
		if (errors.containsKey("bankAccount.accountNumber")) {
			showError(bankNumber, bankNumberError, errors.get("bankAccount.accountNumber"));
		}
		if (errors.containsKey("bankAccount.accountHolder")) {
			showError(bankHolder, bankHolderError, errors.get("bankAccount.accountHolder"));
		}
	}

	/** Sau khi lập đơn: tải lại số lượng còn lại của hoá đơn (để lập tiếp đơn khác) mà không xoá màn hình kết quả. */
	private void refreshBillQuietly(String orderId) {
		int request = ++billRequest;
		Tasks.call(() -> api.returnableBill(orderId)).onSuccess(value -> {
			if (request == billRequest && created != null) {
				bill = value;
				render();
			}
		}).onError(error -> {
			// không cần báo: lần tìm sau sẽ tải lại
		}).start();
	}

	private void again() {
		if (bill == null) {
			return;
		}
		billField.setText(bill.orderId());
		load(bill.orderId(), true);
	}

	private void startOver() {
		billRequest++;
		loadingBill = false;
		reset(null, null);
		billField.clear();
		render();
		billField.requestFocus();
	}

	private void print(ReturnOrderDto order) {
		if (printing) {
			return;
		}
		printing = true;
		Tasks.call(() -> {
			Path file = ReturnPdfWriter.write(order);
			return OrderFiles.picker().open(file) ? null : file;
		}).onSuccess(notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu phiếu tại " + notOpened);
			}
		}).errorPrefix("Không thể xuất phiếu đổi trả: ").onFinally(() -> printing = false).start();
	}

	// ---------------------------------------------------------------- hiển thị

	private void render() {
		int reach = reachable();
		if (created == null && step > reach) {
			step = reach;
		}
		for (int i = 0; i < STEPS; i++) {
			Button button = stepButtons[i];
			button.getStyleClass().removeAll("active", "done");
			int index = i + 1;
			if (created != null || index < step) {
				button.getStyleClass().add("done");
			} else if (index == step) {
				button.getStyleClass().add("active");
			}
			button.setDisable(created != null || index > reach || submitting);
		}
		if (created != null) {
			page.getChildren().setAll(donePage());
		} else {
			if (step == 1 && bill == null && !loadingBill && billCard.getChildren().isEmpty()) {
				renderBillCard();
			}
			if (step == 3) {
				renderType();
			}
			if (step == 4) {
				renderConfirm();
			}
			page.getChildren().setAll(pages[step - 1]);
		}
		Ui.show(created == null, nav);
		back.setDisable(step <= 1 || submitting);
		Ui.show(step < STEPS, next);
		Ui.show(step == STEPS, submit);
		next.setDisable(step + 1 > reach || submitting);
		submit.setDisable(submitting || draft == null || draft.problem() != null || !quoteFresh());
		if (draft != null) {
			ToggleButton selected = draft.type() == ReturnType.EXCHANGE ? exchangeType : refundType;
			if (typeGroup.getSelectedToggle() != selected) {
				typeGroup.selectToggle(selected);
			}
			refundType.setDisable(!draft.editable() || draft.hasDefectSwaps());
		}
		renderSummary();
	}

	private void renderType() {
		boolean exchanging = draft != null && draft.type() == ReturnType.EXCHANGE;
		Ui.show(exchanging, exchangeArea);
		Ui.show(!exchanging, refundInfo);
		exchangeItems.getChildren().clear();
		if (draft == null || !exchanging) {
			return;
		}
		Map<String, Integer> swaps = draft.defectSwaps();
		Map<String, Integer> received = draft.received();
		if (received.isEmpty()) {
			exchangeItems.getChildren().add(OrderParts.note("Chưa có hàng khách nhận. Nhập mã sản phẩm rồi bấm Thêm."));
			return;
		}
		List<ExchangeLineDto> priced = quoteFresh() ? quote.exchangeItems() : List.of();
		for (Map.Entry<String, Integer> entry : received.entrySet()) {
			String productId = entry.getKey();
			ExchangeLineDto line = priced.stream().filter(item -> item.productId().equals(productId)).findFirst()
					.orElse(null);
			Label name = Ui.label(line == null ? productId : line.productName(), "orders-line-name");
			Label meta = Ui.label(productId + " · SL " + entry.getValue()
					+ (line == null ? "" : " · " + Formats.money(line.unitPrice()) + "/SP"
							+ (line.unitDiscount() > 0 ? " (giảm " + Formats.money(line.unitDiscount()) + ")" : "")),
					"orders-line-meta");
			VBox info = new VBox(2, name, meta);
			HBox.setHgrow(info, Priority.ALWAYS);
			info.setMaxWidth(Double.MAX_VALUE);
			if (swaps.containsKey(productId)) {
				info.getChildren().add(OrderParts.badges(OrderParts.badge("Đổi 1-1 hàng lỗi", Tone.WARNING)));
			}
			Label total = Ui.label(line == null ? "…" : Formats.money(line.lineTotal()), "orders-line-amount");
			HBox row = new HBox(info, total);
			row.getStyleClass().add("orders-line");
			row.setId("exchange-item-" + productId);
			if (draft.exchange().containsKey(productId)) {
				Button remove = Ui.iconButton(Icons.DELETE, "Bỏ dòng");
				remove.setId("exchange-remove-" + productId);
				remove.setOnAction(e -> removeExchange(productId));
				row.getChildren().add(remove);
			}
			exchangeItems.getChildren().add(row);
		}
	}

	private void renderConfirm() {
		review.getChildren().clear();
		notes.getChildren().clear();
		if (draft == null) {
			return;
		}
		List<List<String>> lines = new ArrayList<>();
		for (int i = 0; i < draft.lines().size(); i++) {
			if (draft.quantity(i) > 0) {
				ReturnableLineDto line = draft.lines().get(i);
				lines.add(List.of(line.productName() + "\n" + line.productId(), String.valueOf(draft.quantity(i)),
						String.valueOf(draft.restock(i)), String.valueOf(draft.damaged(i))));
			}
		}
		review.getChildren().add(OrderParts.table(List.of("Hàng trả", "SL", "Nguyên vẹn", "Lỗi"),
				java.util.Set.of(1, 2, 3), lines));
		if (draft.type() == ReturnType.EXCHANGE) {
			List<List<String>> items = new ArrayList<>();
			draft.received().forEach((productId, quantity) -> {
				String name = quote == null ? productId : quote.exchangeItems().stream()
						.filter(item -> item.productId().equals(productId)).map(ExchangeLineDto::productName)
						.findFirst().orElse(productId);
				items.add(List.of(name + "\n" + productId, String.valueOf(quantity)));
			});
			review.getChildren().add(OrderParts.table(List.of("Hàng khách nhận", "SL"), java.util.Set.of(1), items));
		}
		boolean refund = quoteFresh() && quote.refund() > 0;
		if (refund && refundsToWallet()) {
			notes.getChildren().add(OrderParts.callout(Icons.MONEY, "Hoá đơn trả bằng ví MoMo: khi đơn được xác nhận, "
					+ Formats.money(quote.refund()) + " tự hoàn về ví MoMo của khách. Tài khoản ngân hàng không bắt buộc: "
					+ "chỉ dùng khi MoMo từ chối hoàn và kế toán phải chuyển khoản tay.", Tone.INFO));
		}
		bankName.setDisable(!refund);
		bankNumber.setDisable(!refund);
		bankHolder.setDisable(!refund);
		Node bankCard = pages[3].lookup("#return-bank-card");
		if (bankCard != null) {
			Ui.show(refund, bankCard);
		}
		if (quoteFresh() && quote.amountDue() > 0) {
			notes.getChildren().add(OrderParts.callout(Icons.MONEY, "Khách trả thêm "
					+ Formats.money(quote.amountDue()) + " khi đơn được xác nhận (tiền mặt hoặc ATM, cần ca đang mở).",
					Tone.WARNING));
		}
		String voucher = fullBill == null ? null : fullBill.voucherCode();
		if (voucher != null) {
			HBox note = draft.returnsWholeBill()
					? OrderParts.callout(Icons.INFO, "Đơn này trả hết hoá đơn: sau khi đơn được xác nhận, mã voucher "
							+ voucher + " được khôi phục nếu mã còn hạn và đợt chưa dừng. Phần giảm voucher không hoàn "
							+ "bằng tiền.", Tone.INFO)
					: OrderParts.callout(Icons.INFO, "Hoá đơn dùng voucher " + voucher + ": phần giảm voucher không "
							+ "hoàn bằng tiền; trả một phần hoặc đổi hàng không khôi phục mã.", Tone.INFO);
			note.setId("return-voucher-note");
			notes.getChildren().add(note);
		}
	}

	private void renderSummary() {
		summary.getChildren().clear();
		if (bill == null) {
			summary.getChildren().add(OrderParts.note(loadingBill ? "Đang tải hoá đơn…"
					: "Tìm hoá đơn để bắt đầu. Số tiền hoàn hoặc khách trả thêm hiện ở đây."));
			return;
		}
		summary.getChildren().add(new VBox(2, Ui.label(bill.orderId(), "text-strong"),
				Ui.label(OrderText.customer(bill.customer()), "text-muted")));
		ReturnQuoteDto shown = created != null ? null : quote;
		if (created != null) {
			summary.getChildren().add(OrderParts.money("return-headline", OrderText.headline(created)));
			return;
		}
		if (draft == null || draft.selectedLines().isEmpty()) {
			summary.getChildren().add(OrderParts.note(draft != null && draft.editable()
					? "Chọn hàng khách trả ở bước 2." : Formats.text(bill.notReturnableReason())));
			return;
		}
		Label count = Ui.label("Hàng trả: " + draft.returnedCount() + " sản phẩm", "text-muted");
		count.setId("return-summary-count");
		summary.getChildren().add(count);
		if (quoting) {
			summary.getChildren().addAll(Skeleton.line(260, 64), Skeleton.lines(2, 260));
			return;
		}
		if (quoteError != null) {
			HBox error = OrderParts.callout(Icons.ERROR, quoteError, Tone.DANGER);
			error.setId("return-quote-error");
			summary.getChildren().add(error);
			return;
		}
		if (shown == null || !quoteFresh()) {
			summary.getChildren().add(OrderParts.note(draft.type() == ReturnType.EXCHANGE && draft.received().isEmpty()
					? "Chọn hàng khách nhận ở bước 3." : "Chưa tính tiền."));
			return;
		}
		summary.getChildren().add(OrderParts.money("return-headline", OrderText.headline(shown.refund(),
				shown.amountDue())));
		List<String[]> rowsText = new ArrayList<>();
		rowsText.add(new String[] { "Tiền hàng trả", Formats.money(shown.returnValue()) });
		if (draft.type() == ReturnType.EXCHANGE) {
			rowsText.add(new String[] { "Tiền hàng đổi", Formats.money(shown.exchangeValue()) });
		}
		summary.getChildren().add(OrderParts.breakdown(rowsText));
	}

	private Node donePage() {
		ReturnOrderDto order = created;
		StackPane icon = new StackPane(Icons.of(Icons.SUCCESS));
		icon.getStyleClass().add("orders-done-icon");
		Label title = Ui.label("Đã tạo đơn " + order.returnOrderId(), "orders-done-title");
		Label message = new Label(OrderText.createdMessage(order));
		message.setWrapText(true);
		message.setId("return-done-message");
		Button print = Ui.button("In phiếu", Icons.PRINT);
		print.setId("return-print");
		print.setOnAction(e -> print(order));
		Button open = Ui.button("Mở Quản lí đơn đổi trả", Icons.feature(Feature.RETURNS));
		open.setId("return-open-list");
		open.setOnAction(e -> OrdersNav.open(this, Feature.RETURNS));
		Ui.show(OrdersNav.canOpen(this, Feature.RETURNS), open);
		Button again = Ui.button("Đổi trả tiếp hoá đơn này", Icons.REFRESH);
		again.setId("return-again");
		again.setOnAction(e -> again());
		Ui.show(bill != null && bill.returnable(), again);
		Button fresh = Ui.primary("Lập đơn mới", Icons.ADD);
		fresh.setId("return-new");
		fresh.setOnAction(e -> startOver());
		Card card = new Card();
		card.setId("return-done");
		card.body(new VBox(Ui.SPACE_3, icon, title, message,
				OrderParts.money("return-done-amount", OrderText.headline(order)),
				Ui.row(Ui.SPACE_2, print, open, Ui.spacer(), again, fresh)));
		return new VBox(card);
	}

	// ---------------------------------------------------------------- cho test

	int step() {
		return step;
	}

	ReturnDraft draft() {
		return draft;
	}

	ReturnQuoteDto quote() {
		return quote;
	}

	ReturnOrderDto created() {
		return created;
	}

	boolean busy() {
		return loadingBill || quoting || submitting;
	}

	TextInputControl billInput() {
		return billField;
	}
}
