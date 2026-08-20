package com.omegabook.fx.screens.catalog.customers;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.omegabook.client.api.CustomerQuery;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.catalog.CatalogFiles;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.Lists;
import com.omegabook.fx.screens.catalog.Parts;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Khách hàng (thay {@code CustomerManagement_GUI}): tìm theo mã, số điện thoại (bắt đầu bằng) hoặc tên, lọc giới tính,
 * hạng, độ tuổi; chi tiết có điểm tích luỹ, hạng và khoảng cách tới hạng sau; thêm, sửa cần
 * {@link Permission#CUSTOMER_EDIT}; khách hàng mặc định (khách vãng lai) không sửa được; xuất Excel đúng danh sách đang
 * lọc.
 */
public final class CustomersView extends ListDetailView<CustomerDto, CustomerDto> {

	private final FilterChip<Gender> gender = FilterChip.ofEnum("Giới tính", Gender.values());
	private final FilterChip<CustomerRank> rank = FilterChip.ofEnum("Hạng", CustomerRank.values());
	private final FilterChip<AgeGroup> age = FilterChip.ofEnum("Độ tuổi", AgeGroup.values());
	/** Bộ lọc của lần tìm gần nhất (để xuất Excel đúng danh sách đang xem). */
	private volatile CustomerQuery lastQuery = CustomerQuery.ALL;
	private volatile long lastTotal;

	public CustomersView() {
		CatalogStyles.apply(this);
		setId("customers-view");
		build();
	}

	@Override
	protected String title() {
		return "Khách hàng";
	}

	@Override
	protected String subtitle() {
		return "Thành viên, điểm tích luỹ và hạng";
	}

	@Override
	protected String searchHint() {
		return "Mã, số điện thoại hoặc tên khách hàng";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(gender, rank, age);
	}

	@Override
	protected List<TableColumn<CustomerDto, ?>> columns() {
		return List.of(Columns.text("Mã", CustomerDto::customerId, 110),
				Columns.text("Tên khách hàng", CustomerDto::name, 220),
				Columns.text("Số điện thoại", CustomerDto::phoneNumber, 130),
				Columns.date("Ngày sinh", CustomerDto::dateOfBirth), Columns.label("Giới tính", CustomerDto::gender, 90),
				Columns.integer("Điểm", CustomerDto::score, 90),
				Columns.badge("Hạng", CustomerDto::rank, CustomersView::tone, 110));
	}

	static Tone tone(CustomerRank value) {
		return switch (value) {
		case NOTHING -> Tone.NEUTRAL;
		case SILVER -> Tone.INFO;
		case GOLD -> Tone.WARNING;
		case DIAMOND -> Tone.ACCENT;
		};
	}

	@Override
	protected PageResponse<CustomerDto> search(ListQuery query, int page, int size) {
		CustomerQuery customerQuery = new CustomerQuery(query.text(), query.value(gender), query.value(rank),
				query.value(age));
		PageResponse<CustomerDto> result = api().searchCustomers(customerQuery, page, size);
		lastQuery = customerQuery;
		lastTotal = result.totalElements();
		return result;
	}

	@Override
	protected String idOf(CustomerDto item) {
		return item.customerId();
	}

	@Override
	protected CustomerDto load(CustomerDto item) {
		return api().customer(item.customerId());
	}

	@Override
	protected String detailId(CustomerDto value) {
		return value.customerId();
	}

	@Override
	protected String detailTitle(CustomerDto value) {
		return "Khách hàng " + value.customerId();
	}

	@Override
	protected Node detail(CustomerDto customer) {
		HBox badges = Parts.badges(Parts.badge("Hạng " + customer.rank().displayName(), tone(customer.rank())));
		if (customer.defaultCustomer()) {
			badges.getChildren().add(Parts.badge("Khách vãng lai", Tone.NEUTRAL));
		}
		VBox hero = Parts.hero(customer.name(), badges);
		VBox box = new VBox(Ui.SPACE_4, Ui.row(Ui.SPACE_4, Parts.avatar(customer.name()), hero));
		if (customer.defaultCustomer()) {
			box.getChildren().add(Parts.callout(Icons.INFO,
					"Khách hàng mặc định dùng cho khách lẻ ở quầy: không tích điểm và không sửa được.", Tone.INFO));
		} else {
			box.getChildren().add(points(customer));
		}
		box.getChildren().add(Parts.section("Thông tin",
				grid().field("Mã khách hàng", customer.customerId()).field("Số điện thoại", customer.phoneNumber())
						.field("Ngày sinh", birthday(customer.dateOfBirth(), LocalDate.now()))
						.field("Giới tính", Formats.label(customer.gender())).wide("Địa chỉ", customer.address())));
		return CatalogStyles.apply(box);
	}

	/** Điểm tích luỹ và thanh tiến độ tới hạng sau. */
	private static Node points(CustomerDto customer) {
		CustomerRank next = nextRank(customer.rank());
		VBox box = new VBox(Ui.SPACE_2,
				Parts.stats(Parts.stat(Formats.number(customer.score()), "điểm tích luỹ"),
						Parts.stat(customer.rank().displayName(), "hạng thành viên")));
		if (next != null) {
			int from = customer.rank().minScore();
			double progress = (double) (customer.score() - from) / (next.minScore() - from);
			ProgressBar bar = new ProgressBar(Math.max(0, Math.min(1, progress)));
			bar.getStyleClass().add("ob-rank-progress");
			bar.setMaxWidth(Double.MAX_VALUE);
			box.getChildren().addAll(bar, Parts.note(toNextRank(customer.score(), next)));
		} else {
			box.getChildren().add(Parts.note("Đã ở hạng cao nhất."));
		}
		return box;
	}

	static CustomerRank nextRank(CustomerRank rank) {
		CustomerRank[] all = CustomerRank.values();
		return rank.ordinal() + 1 < all.length ? all[rank.ordinal() + 1] : null;
	}

	static String toNextRank(int score, CustomerRank next) {
		return "Còn " + Formats.number(Math.max(0, next.minScore() - score)) + " điểm để lên hạng "
				+ next.displayName();
	}

	/** "01/02/1990 · 35 tuổi". */
	static String birthday(LocalDate date, LocalDate today) {
		if (date == null) {
			return "";
		}
		return Formats.date(date) + " · " + Period.between(date, today).getYears() + " tuổi";
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.CUSTOMERS), "Chưa có khách hàng nào",
				"Khách hàng mới được thêm ở đây hoặc ngay ở quầy bán hàng.");
	}

	@Override
	protected List<Action<CustomerDto>> actions() {
		return List.of(Action.<CustomerDto>global("Xuất Excel", Icons.EXPORT, this::export),
				Action.<CustomerDto>global("Thêm khách hàng", Icons.ADD, this::create)
						.requires(Permission.CUSTOMER_EDIT).primary(),
				Action.<CustomerDto>onItem("Sửa", Icons.EDIT, this::edit).requires(Permission.CUSTOMER_EDIT)
						.enabledWhen(customer -> !customer.defaultCustomer(),
								"Không được sửa khách hàng mặc định (khách vãng lai)"));
	}

	private void create() {
		CustomerForm.open(this, api(), null).ifPresent(customer -> {
			Toasts.success("Đã thêm khách hàng " + customer.customerId());
			Lists.searchNow(this, customer.customerId());
		});
	}

	private void edit(CustomerDto current) {
		if (current.defaultCustomer()) {
			Toasts.warning("Không được sửa khách hàng mặc định (khách vãng lai)");
			return;
		}
		CustomerForm.open(this, api(), current).ifPresent(customer -> {
			Toasts.success("Đã cập nhật thông tin khách hàng " + customer.customerId());
			display(customer);
			reload(customer.customerId());
		});
	}

	/** Xuất đúng danh sách đang hiển thị theo bộ lọc hiện tại (mọi trang). */
	private void export() {
		if (lastTotal == 0) {
			Toasts.warning("Danh sách khách hàng đang trống, không có gì để xuất");
			return;
		}
		Path file = CatalogFiles.picker().saveExcel(this, "DanhSachKhachHang.xlsx");
		if (file == null) {
			return;
		}
		CustomerQuery query = lastQuery;
		Tasks.call(() -> {
			List<CustomerDto> all = api().allCustomers(query);
			excelTable(all).writeTo(file, LocalDateTime.now());
			return all.size();
		}).waitCursor(this).onSuccess(count -> Toasts.success("Đã xuất " + Formats.number(count) + " khách hàng ra "
				+ file.getFileName())).errorPrefix("Không thể xuất file Excel: ").start();
	}

	static ExcelTable excelTable(List<CustomerDto> list) {
		List<List<Object>> rows = new ArrayList<>();
		for (CustomerDto customer : list) {
			rows.add(Arrays.asList(customer.customerId(), customer.name(), customer.score(),
					customer.gender().displayName(), customer.dateOfBirth(), customer.phoneNumber(),
					customer.rank().displayName(), customer.address()));
		}
		return new ExcelTable("Danh sách khách hàng", List.of("Mã khách hàng", "Tên", "Điểm tích lũy", "Giới tính",
				"Ngày sinh", "Số điện thoại", "Hạng", "Địa chỉ"), rows);
	}
}
