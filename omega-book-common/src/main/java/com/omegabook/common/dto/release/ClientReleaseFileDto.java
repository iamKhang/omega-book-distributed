package com.omegabook.common.dto.release;

/** Một file của bản phát hành (SHA-256 đã được máy chủ đối chiếu lúc tải lên). */
public record ClientReleaseFileDto(String path, long size, String sha256) {
}
