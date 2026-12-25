package io.github.githubpse.reviewanalyzer.collect.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Screenshot;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * appdetails 파싱 결과. name 외 필드는 응답에 없으면 null.
 *
 * @param type  data.type ("game", "application", "dlc" 등)
 * @param price price_overview 가 없으면(무료·출시 전 등) null
 * @param contentDescriptorIds content_descriptors.ids (성인 콘텐츠 분류 번호). 없으면 빈 집합
 * @param developers 개발사, 응답 순서대로. 없거나 비어 있으면 null
 * @param publishers 배급사, 응답 순서대로. 없거나 비어 있으면 null
 * @param metacriticScore metacritic.score. 없으면 null
 * @param genres 장르. 없으면 빈 목록
 * @param categories 카테고리. 없으면 빈 목록
 * @param screenshots 스크린샷 앞쪽 몇 장, 응답 순서대로. 없으면 빈 목록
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
		Set<Integer> contentDescriptorIds,
		List<String> developers,
		List<String> publishers,
		Integer metacriticScore,
		List<SteamTag> genres,
		List<SteamTag> categories,
		List<Screenshot> screenshots) {

	public AppDetails {
		contentDescriptorIds = contentDescriptorIds == null ? Set.of() : Set.copyOf(contentDescriptorIds);
		developers = developers == null || developers.isEmpty() ? null : List.copyOf(developers);
		publishers = publishers == null || publishers.isEmpty() ? null : List.copyOf(publishers);
		genres = genres == null ? List.of() : List.copyOf(genres);
		categories = categories == null ? List.of() : List.copyOf(categories);
		screenshots = screenshots == null ? List.of() : List.copyOf(screenshots);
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
