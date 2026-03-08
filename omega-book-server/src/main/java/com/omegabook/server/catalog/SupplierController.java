package com.omegabook.server.catalog;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;

import jakarta.validation.Valid;

@RestController
public class SupplierController {

	private final SupplierService supplierService;

	public SupplierController(SupplierService supplierService) {
		this.supplierService = supplierService;
	}

	@GetMapping(ApiPaths.SUPPLIERS)
	public List<SupplierDto> list(@RequestParam(required = false) String search) {
		return supplierService.list(search);
	}

	@GetMapping(ApiPaths.SUPPLIERS + "/{supplierId}")
	public SupplierDto supplier(@PathVariable String supplierId) {
		return supplierService.get(supplierId);
	}

	@PostMapping(ApiPaths.SUPPLIERS)
	@ResponseStatus(HttpStatus.CREATED)
	public SupplierDto create(@Valid @RequestBody SupplierRequest request) {
		return supplierService.create(request);
	}

	@PutMapping(ApiPaths.SUPPLIERS + "/{supplierId}")
	public SupplierDto update(@PathVariable String supplierId, @Valid @RequestBody SupplierRequest request) {
		return supplierService.update(supplierId, request);
	}
}
