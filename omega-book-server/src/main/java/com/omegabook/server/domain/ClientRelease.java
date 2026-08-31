package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.ClientReleaseStatus;
import com.omegabook.common.release.ReleaseBundle.SignatureState;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Một bản phát hành máy quầy (V14). File nằm ở {@code {omega.storage.dir}/client-releases/{platform}/{version}/};
 * {@link #getManifest()} là đúng các byte đã ký.
 */
@Entity
@Table(name = "ClientRelease")
public class ClientRelease {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "releaseID")
	private Long id;

	@Column(name = "platform", nullable = false, length = 20)
	private String platform;

	@Column(name = "version", nullable = false, length = 40)
	private String version;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private ClientReleaseStatus status;

	@Column(name = "notes", columnDefinition = "text")
	private String notes;

	@Column(name = "builtAt")
	private LocalDateTime builtAt;

	@Column(name = "fileCount", nullable = false)
	private int fileCount;

	@Column(name = "totalBytes", nullable = false)
	private long totalBytes;

	@Column(name = "manifest", nullable = false, columnDefinition = "bytea")
	private byte[] manifest;

	@Column(name = "signature", nullable = false, length = 200)
	private String signature;

	@Enumerated(EnumType.STRING)
	@Column(name = "signatureState", nullable = false, length = 20)
	private SignatureState signatureState;

	@Column(name = "rollback", nullable = false)
	private boolean rollback;

	@Column(name = "uploadedBy")
	private String uploadedBy;

	@Column(name = "uploadedAt", nullable = false)
	private LocalDateTime uploadedAt;

	@Column(name = "publishedBy")
	private String publishedBy;

	@Column(name = "publishedAt")
	private LocalDateTime publishedAt;

	@Column(name = "withdrawnBy")
	private String withdrawnBy;

	@Column(name = "withdrawnAt")
	private LocalDateTime withdrawnAt;

	@Column(name = "withdrawReason")
	private String withdrawReason;

	protected ClientRelease() {
	}

	public ClientRelease(String platform, String version, String notes, LocalDateTime builtAt, int fileCount,
			long totalBytes, byte[] manifest, String signature, SignatureState signatureState, boolean rollback,
			String uploadedBy, LocalDateTime uploadedAt) {
		this.platform = platform;
		this.version = version;
		this.status = ClientReleaseStatus.DRAFT;
		this.notes = notes;
		this.builtAt = builtAt;
		this.fileCount = fileCount;
		this.totalBytes = totalBytes;
		this.manifest = manifest;
		this.signature = signature;
		this.signatureState = signatureState;
		this.rollback = rollback;
		this.uploadedBy = uploadedBy;
		this.uploadedAt = uploadedAt;
	}

	public void publish(String actorId, LocalDateTime now) {
		status = ClientReleaseStatus.PUBLISHED;
		publishedBy = actorId;
		publishedAt = now;
		withdrawnBy = null;
		withdrawnAt = null;
		withdrawReason = null;
	}

	public void withdraw(String actorId, LocalDateTime now, String reason) {
		status = ClientReleaseStatus.WITHDRAWN;
		withdrawnBy = actorId;
		withdrawnAt = now;
		withdrawReason = reason;
	}

	public Long getId() {
		return id;
	}

	public String getPlatform() {
		return platform;
	}

	public String getVersion() {
		return version;
	}

	public ClientReleaseStatus getStatus() {
		return status;
	}

	public String getNotes() {
		return notes;
	}

	public LocalDateTime getBuiltAt() {
		return builtAt;
	}

	public int getFileCount() {
		return fileCount;
	}

	public long getTotalBytes() {
		return totalBytes;
	}

	public byte[] getManifest() {
		return manifest;
	}

	public String getSignature() {
		return signature;
	}

	public SignatureState getSignatureState() {
		return signatureState;
	}

	public boolean isRollback() {
		return rollback;
	}

	public String getUploadedBy() {
		return uploadedBy;
	}

	public LocalDateTime getUploadedAt() {
		return uploadedAt;
	}

	public String getPublishedBy() {
		return publishedBy;
	}

	public LocalDateTime getPublishedAt() {
		return publishedAt;
	}

	public String getWithdrawnBy() {
		return withdrawnBy;
	}

	public LocalDateTime getWithdrawnAt() {
		return withdrawnAt;
	}

	public String getWithdrawReason() {
		return withdrawReason;
	}
}
