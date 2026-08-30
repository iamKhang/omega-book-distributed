package com.omegabook.server.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Thông tin doanh nghiệp (một dòng, mã 1). */
@Entity
@Table(name = "CompanyInfo")
public class CompanyInfo {

	public static final short ID = 1;

	@Id
	@Column(name = "companyID")
	private short id;

	@Column(name = "name", nullable = false, length = 100)
	private String name;

	@Column(name = "slogan", length = 150)
	private String slogan;

	@Column(name = "taxCode", length = 20)
	private String taxCode;

	@Column(name = "address", length = 255)
	private String address;

	@Column(name = "hotline", length = 20)
	private String hotline;

	@Column(name = "website", length = 255)
	private String website;

	@Column(name = "receiptFooter", length = 200)
	private String receiptFooter;

	@Column(name = "updatedAt")
	private LocalDateTime updatedAt;

	@Column(name = "updatedBy")
	private String updatedBy;

	protected CompanyInfo() {
	}

	public CompanyInfo(String name) {
		this.id = ID;
		this.name = name;
	}

	public String getName() {
		return name;
	}

	public String getSlogan() {
		return slogan;
	}

	public String getTaxCode() {
		return taxCode;
	}

	public String getAddress() {
		return address;
	}

	public String getHotline() {
		return hotline;
	}

	public String getWebsite() {
		return website;
	}

	public String getReceiptFooter() {
		return receiptFooter;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public String getUpdatedBy() {
		return updatedBy;
	}

	public void update(String name, String slogan, String taxCode, String address, String hotline, String website,
			String receiptFooter, String employeeId, LocalDateTime now) {
		this.name = name;
		this.slogan = slogan;
		this.taxCode = taxCode;
		this.address = address;
		this.hotline = hotline;
		this.website = website;
		this.receiptFooter = receiptFooter;
		this.updatedBy = employeeId;
		this.updatedAt = now;
	}
}
