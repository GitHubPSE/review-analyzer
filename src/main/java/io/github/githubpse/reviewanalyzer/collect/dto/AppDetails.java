package io.github.githubpse.reviewanalyzer.collect.dto;

import java.time.LocalDate;
import java.util.Set;

/**
 * appdetails 파싱 결과. name 외 필드는 응답에 없으면 null.
 *
 * @param type  data.type ("game", "application", "dlc" 등)
 * @param price price_overview 가 없으면(무료·출시 전 등) null
 * @param contentDescriptorIds content_descriptors.ids (성인 콘텐츠 분류 번호). 없으면 빈 집합
 */
public record AppDetails(
		String type,
		String name,
		String shortDescription,
		String headerImageUrl,
		Boolean koreanTextSupported,
		Boolean koreanVoiceSupported,
		String releaseDateText,
		LocalDate releaseDate,
		Boolean comingSoon,
		Boolean free,
		PriceInfo price,
		Set<Integer> contentDescriptorIds) {

	public AppDetails {
		contentDescriptorIds = contentDescriptorIds == null ? Set.of() : Set.copyOf(contentDescriptorIds);
	}

	/** 게임이 아니면(소프트웨어, DLC 등, type 없음 포함) 정보·가격·리뷰를 수집하지 않는다. */
	public boolean isGame() {
		return "game".equals(type);
	}

	/** content_descriptors 에 excluded 중 하나라도 있으면 true. excluded 가 비어 있으면 항상 false */
	public boolean hasAnyContentDescriptor(Set<Integer> excluded) {
		return contentDescriptorIds.stream().anyMatch(excluded::contains);
	}
}
