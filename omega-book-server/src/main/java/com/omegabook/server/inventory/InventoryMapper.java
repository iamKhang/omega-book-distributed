package com.omegabook.server.inventory;

import static com.omegabook.server.inventory.DocumentAccess.name;

import java.util.List;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeLineDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferLineDto;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.server.domain.StockMovement;
import com.omegabook.server.domain.StockTransfer;
import com.omegabook.server.domain.StockWriteOff;
import com.omegabook.server.domain.Stocktake;
import com.omegabook.server.domain.StocktakeLine;
import com.omegabook.server.domain.Store;
import com.omegabook.server.purchasing.PurchasingMapper;

@Component
public class InventoryMapper {

	public StoreDto toDto(Store store) {
		return new StoreDto(store.getStoreId(), store.getName(), store.getAddress(), store.getPhoneNumber(), store.isActive());
	}

	public StockMovementDto toDto(StockMovement movement) {
		return new StockMovementDto(movement.getId(), movement.getCreatedAt(), movement.getStoreId(),
				movement.getProduct().getProductId(), movement.getProduct().getName(), movement.getType(),
				movement.getBucket(), movement.getQuantity(), movement.getBalanceAfter(), movement.getUnitCost(),
				movement.getReferenceId(), name(movement.getEmployee()), movement.getNote());
	}

	public TransferDto toDto(StockTransfer transfer, boolean details) {
		List<TransferLineDto> lines = !details ? List.of()
				: transfer.getDetails().stream().map(d -> new TransferLineDto(d.getProductId(),
						d.getProduct().getName(), d.getQuantity(), d.getReceivedQuantity(), d.getNote())).toList();
		return new TransferDto(transfer.getTransferId(), transfer.getStatus(), transfer.getFromStore().getStoreId(),
				transfer.getFromStore().getName(), transfer.getToStore().getStoreId(), transfer.getToStore().getName(),
				transfer.getCreatedAt(), name(transfer.getCreatedBy()), transfer.getClosedAt(),
				name(transfer.getClosedBy()), transfer.getNote(), transfer.getReceiveNote(), transfer.totalQuantity(),
				transfer.shortage(), lines);
	}

	public StocktakeDto toDto(Stocktake stocktake, boolean details) {
		int counted = 0;
		int surplus = 0;
		int shortage = 0;
		double surplusValue = 0;
		double shortageValue = 0;
		for (StocktakeLine line : stocktake.getLines()) {
			Integer difference = line.difference();
			if (difference == null) {
				continue;
			}
			counted++;
			double value = difference * line.getProduct().getCostPrice();
			if (difference > 0) {
				surplus += difference;
				surplusValue += value;
			} else {
				shortage -= difference;
				shortageValue -= value;
			}
		}
		List<StocktakeLineDto> lines = !details ? List.of()
				: stocktake.getLines().stream().map(InventoryMapper::toDto).toList();
		return new StocktakeDto(stocktake.getStocktakeId(), stocktake.getStatus(), stocktake.getStore().getStoreId(),
				stocktake.getStore().getName(), stocktake.getScope(), stocktake.getCreatedAt(),
				name(stocktake.getCreatedBy()), stocktake.getClosedAt(), name(stocktake.getClosedBy()),
				stocktake.getNote(), stocktake.getLines().size(), counted, surplus, shortage, surplusValue,
				shortageValue, lines);
	}

	private static StocktakeLineDto toDto(StocktakeLine line) {
		Integer difference = line.difference();
		double costPrice = line.getProduct().getCostPrice();
		return new StocktakeLineDto(line.getProductId(), line.getProduct().getName(), line.getSystemQuantity(),
				line.getCountedQuantity(), difference, line.getReason(), costPrice,
				difference == null ? 0 : difference * costPrice, line.getCountedAt(), name(line.getCountedBy()));
	}

	public WriteOffDto toDto(StockWriteOff writeOff, boolean details) {
		return new WriteOffDto(writeOff.getWriteOffId(), writeOff.getStore().getStoreId(),
				writeOff.getStore().getName(), writeOff.getCreatedAt(), name(writeOff.getEmployee()),
				writeOff.getReason(), writeOff.getTotal(),
				details ? PurchasingMapper.lines(writeOff.getDetails()) : List.of());
	}
}
