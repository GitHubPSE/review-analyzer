package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Screenshot;

/**
 * 상세 화면 스크린샷 한 장.
 *
 * @param thumbnailUrl 작은 그림 주소
 * @param fullUrl      큰 그림 주소
 */
public record ScreenshotResponse(String thumbnailUrl, String fullUrl) {

	public static ScreenshotResponse from(Screenshot screenshot) {
		return new ScreenshotResponse(screenshot.thumbnailUrl(), screenshot.fullUrl());
	}
}
