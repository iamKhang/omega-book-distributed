package com.omegabook.fx.screens.inventory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeLineDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferLineDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.fx.testing.StubServer;

/** Dữ liệu mẫu cho test Nhập hàng và Kho. Cửa hàng gốc của người đăng nhập là {@value StubServer#STORE}. */
public final class StockData {

	public static final String HOME = StubServer.STORE;
	public static final String OTHER = "CH02";
	public static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 9, 0);

	private StockData() {
	}

	public static List<StoreDto> stores() {
		return List.of(new StoreDto(HOME, "Omega Quận 1", "1 Lê Lợi"), new StoreDto(OTHER, "Omega Thủ Đức", "2 Võ Văn Ngân"));
	}

	public static SupplierDto supplier() {
		return new SupplierDto("NCC01", "NXB Trẻ", "161B Lý Chính Thắng", "028 3931 6289", "info@nxbtre.vn",
				"0301234567", 30, 45);
	}

	public static SupplierDto supplier(String id, double discount) {
		return new SupplierDto(id, "Nhà cung cấp " + id, "", "", "", "", discount, 30);
	}

	public static ProductDto book(String id, String name, double price, double cost) {
		return new ProductDto(id, name, ProductKind.BOOK, price, 5, 10, 10, cost, false, List.of(), null, null,
				"978" + id, null);
	}

	public static ProductDto pen(String id, String name, double price, double cost) {
		return new ProductDto(id, name, ProductKind.STATIONERY, price, 10, 10, 10, cost, false, List.of(), null, null,
				null, "893" + id);
	}

	/** Dòng đơn: đặt {@code quantity}, đã nhận {@code received}, giá nhập {@code unitCost}. */
	public static PurchaseOrderLineDto line(String id, int quantity, int received, double unitCost) {
		return new PurchaseOrderLineDto(id, "Sách " + id, ProductKind.BOOK, 100000, quantity, 30.0, unitCost,
				unitCost * quantity, received, quantity - received);
	}

	public static PurchaseOrderDto order(String id, PurchaseOrderStatus status, String storeId,
			List<PurchaseOrderLineDto> lines, List<GoodsReceiptDto> receipts) {
		double total = lines.stream().mapToDouble(PurchaseOrderLineDto::lineTotal).sum();
		double received = lines.stream().mapToDouble(l -> l.unitCost() * l.receivedQuantity()).sum();
		return new PurchaseOrderDto(id, status, "NCC01", "NXB Trẻ", storeId,
				HOME.equals(storeId) ? "Omega Quận 1" : "Omega Thủ Đức", T0, "Nguyễn Văn An",
				status == PurchaseOrderStatus.DRAFT ? null : T0.plusHours(1),
				received > 0 ? T0.plusDays(1) : null, null, null, null, total, received, lines, receipts);
	}

	public static GoodsReceiptDto receipt(String id, String orderId, double total) {
		return new GoodsReceiptDto(id, orderId, "NCC01", "NXB Trẻ", HOME, "Omega Quận 1", T0.plusDays(1),
				"Nguyễn Văn An", "HD001", null, total, 0, List.of());
	}

	public static TransferDto transfer(String id, TransferStatus status, String from, String to,
			List<TransferLineDto> lines) {
		int total = lines.stream().mapToInt(TransferLineDto::quantity).sum();
		int shortage = lines.stream().mapToInt(l -> l.receivedQuantity() == null ? 0 : l.quantity() - l.receivedQuantity())
				.sum();
		return new TransferDto(id, status, from, name(from), to, name(to), T0, "Trần Thị Bình",
				status == TransferStatus.IN_TRANSIT ? null : T0.plusDays(1), status == TransferStatus.IN_TRANSIT ? null
						: "Lê Văn Cường", "Chuyển bổ sung", null, total, shortage, lines);
	}

	public static String name(String store) {
		return HOME.equals(store) ? "Omega Quận 1" : "Omega Thủ Đức";
	}

	/** Dòng kiểm kê: {@code counted} {@code null} là chưa đếm. */
	public static StocktakeLineDto count(String id, int system, Integer counted, String reason) {
		Integer difference = counted == null ? null : counted - system;
		return new StocktakeLineDto(id, "Sản phẩm " + id, counted == null ? null : system, counted, difference,
				reason, 10000, difference == null ? 0 : difference * 10000.0, counted == null ? null : T0,
				counted == null ? null : "Nguyễn Văn An");
	}

	public static StocktakeDto stocktake(String id, StocktakeStatus status, String store, List<StocktakeLineDto> lines) {
		int counted = (int) lines.stream().filter(l -> l.countedQuantity() != null).count();
		int surplus = 0;
		int shortage = 0;
		for (StocktakeLineDto line : lines) {
			if (line.difference() != null && line.difference() > 0) {
				surplus += line.difference();
			} else if (line.difference() != null) {
				shortage -= line.difference();
			}
		}
		return new StocktakeDto(id, status, store, name(store), "Toàn bộ", T0, "Nguyễn Văn An",
				status == StocktakeStatus.OPEN ? null : T0.plusDays(1), null, null, lines.size(), counted, surplus,
				shortage, surplus * 10000.0, shortage * 10000.0, new ArrayList<>(lines));
	}
}
