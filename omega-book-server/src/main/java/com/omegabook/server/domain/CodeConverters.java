package com.omegabook.server.domain;

import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.common.enums.SupplierTransactionType;
import com.omegabook.common.enums.TransferStatus;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Lưu các enum của giai đoạn 4 bằng mã số ({@code code()}) thay vì thứ tự khai báo. */
public final class CodeConverters {

	private CodeConverters() {
	}

	abstract static class IntCode<E extends Enum<E>> implements AttributeConverter<E, Integer> {
		private final ToIntFunction<E> toCode;
		private final IntFunction<E> fromCode;

		IntCode(ToIntFunction<E> toCode, IntFunction<E> fromCode) {
			this.toCode = toCode;
			this.fromCode = fromCode;
		}

		@Override
		public Integer convertToDatabaseColumn(E value) {
			return value == null ? null : toCode.applyAsInt(value);
		}

		@Override
		public E convertToEntityAttribute(Integer code) {
			return code == null ? null : fromCode.apply(code);
		}
	}

	@Converter
	public static class StockBucketConverter extends IntCode<StockBucket> {
		public StockBucketConverter() {
			super(StockBucket::code, StockBucket::fromCode);
		}
	}

	@Converter
	public static class MovementTypeConverter extends IntCode<MovementType> {
		public MovementTypeConverter() {
			super(MovementType::code, MovementType::fromCode);
		}
	}

	@Converter
	public static class TransferStatusConverter extends IntCode<TransferStatus> {
		public TransferStatusConverter() {
			super(TransferStatus::code, TransferStatus::fromCode);
		}
	}

	@Converter
	public static class StocktakeStatusConverter extends IntCode<StocktakeStatus> {
		public StocktakeStatusConverter() {
			super(StocktakeStatus::code, StocktakeStatus::fromCode);
		}
	}

	@Converter
	public static class SupplierTransactionTypeConverter extends IntCode<SupplierTransactionType> {
		public SupplierTransactionTypeConverter() {
			super(SupplierTransactionType::code, SupplierTransactionType::fromCode);
		}
	}

	@Converter
	public static class SupplierPaymentMethodConverter extends IntCode<SupplierPaymentMethod> {
		public SupplierPaymentMethodConverter() {
			super(SupplierPaymentMethod::code, SupplierPaymentMethod::fromCode);
		}
	}

	/** Cột {@code PurchaseOrder.status} là smallint của CSDL cũ. */
	@Converter
	public static class PurchaseOrderStatusConverter implements AttributeConverter<PurchaseOrderStatus, Short> {
		@Override
		public Short convertToDatabaseColumn(PurchaseOrderStatus status) {
			return status == null ? null : (short) status.code();
		}

		@Override
		public PurchaseOrderStatus convertToEntityAttribute(Short code) {
			return code == null ? PurchaseOrderStatus.ORDERED : PurchaseOrderStatus.fromCode(code);
		}
	}
}
