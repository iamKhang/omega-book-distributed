package com.omegabook.server.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;

/**
 * Mã chứng từ: tiền tố + ddMMyyyy + 4 chữ số, ví dụ DDH141220260000. Hai giao dịch cùng sinh một mã thì giao
 * dịch sau vi phạm khoá chính và được {@link TransactionRetry} chạy lại với mã kế tiếp.
 */
@Component
public class DocumentIds {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("ddMMyyyy");

	/** Loại chứng từ: tiền tố, bảng và cột mã (hằng số trong code, không lấy từ người dùng). */
	public enum Type {
		PURCHASE_ORDER("DDH", "PurchaseOrder", "purchaseOrderID"),
		GOODS_RECEIPT("PNK", "GoodsReceipt", "receiptID"),
		SUPPLIER_RETURN("PTN", "SupplierReturn", "supplierReturnID"),
		TRANSFER("PCK", "StockTransfer", "transferID"),
		STOCKTAKE("PKK", "Stocktake", "stocktakeID"),
		WRITE_OFF("PXH", "StockWriteOff", "writeOffID"),
		SUPPLIER_PAYMENT("PCN", "SupplierTransaction", "referenceID"),
		/** Mã cũ dạng KM + 2 chữ số + ngày + 4 số nên không trùng tiền tố với mã mới. */
		PROMOTION("KM", "Promotion", "promotionID"),
		CASH_SESSION("CA", "CashSession", "sessionID"),
		CASH_DROP("NT", "CashDrop", "dropID"),
		DAY_CLOSE("KTN", "DayClose", "dayCloseID"),
		/** Đợt phát hành voucher (mã voucher không dùng cách này: đoán trước được, tối đa 9.999 mỗi ngày). */
		VOUCHER_BATCH("VC", "VoucherBatch", "batchID"),
		/** Lần nhập sản phẩm từ Excel. */
		PRODUCT_IMPORT("NSP", "ProductImport", "importID"),
		/** Lần tạo mã QR thanh toán qua cổng (PayOS, MoMo). */
		PAYMENT_ATTEMPT("TT", "PaymentAttempt", "attemptID"),
		/** Phiếu chi quỹ tiền mặt (V17); cùng bảng với phiếu thu, khác tiền tố. */
		PETTY_CASH_OUT("PC", "PettyCash", "pettyCashID"),
		/** Phiếu thu quỹ tiền mặt (V17). */
		PETTY_CASH_IN("PT", "PettyCash", "pettyCashID");

		private final String prefix;
		private final String table;
		private final String column;

		Type(String prefix, String table, String column) {
			this.prefix = prefix;
			this.table = table;
			this.column = column;
		}

		public String prefix() {
			return prefix;
		}

		String table() {
			return table;
		}

		String column() {
			return column;
		}
	}

	private final EntityManager entityManager;

	public DocumentIds(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	public String next(Type type, LocalDateTime now) {
		String prefix = type.prefix + DATE.format(now);
		// Điều kiện khoảng theo byte + chỉ mục text_pattern_ops (V9): xem IdPrefixes.
		List<?> last = entityManager
				.createNativeQuery("SELECT " + type.column + " FROM " + type.table + " WHERE " + type.column
						+ " ~>=~ :prefix AND " + type.column + " ~<~ :upper ORDER BY " + type.column
						+ " USING ~>~ LIMIT 1")
				.setParameter("prefix", prefix).setParameter("upper", IdPrefixes.upperBound(prefix)).getResultList();
		return SequentialIds.next(prefix, last.isEmpty() ? null : (String) last.get(0));
	}
}
