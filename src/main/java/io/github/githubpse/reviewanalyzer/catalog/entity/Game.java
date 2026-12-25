package io.github.githubpse.reviewanalyzer.catalog.entity;

import io.github.githubpse.reviewanalyzer.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 추적 대상 게임. 등록 시에는 steamAppId 만 있고, 나머지 필드는 수집 배치가 채운다.
 * 수집 필드의 null 은 "아직 수집 안 됨"을 의미한다.
 */
@Getter
@Entity
@Table(name = "game")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Game extends BaseTimeEntity {

	/** appdetails data.type 중 수집 대상인 값 */
	public static final String APP_TYPE_GAME = "game";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "steam_app_id", nullable = false, unique = true)
	private Long steamAppId;

	/** appdetails data.type. null 이면 아직 모름. "game" 이 아니면 수집·조회에서 제외한다. */
	private String appType;

	private String name;

	private String shortDescription;

	private String headerImageUrl;

	private Boolean koreanTextSupported;

	private Boolean koreanVoiceSupported;

	private String releaseDateText;

	private LocalDate releaseDate;

	private Boolean comingSoon;

	@Column(name = "is_free")
	private Boolean free;

	/** 개발사, 응답 순서대로. 회사 이름 안에 쉼표가 있어 이어 붙이지 않고 배열(TEXT[])로 둔다 */
	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(columnDefinition = "text[]")
	private List<String> developers;

	/** 배급사, 응답 순서대로(TEXT[]) */
	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(columnDefinition = "text[]")
	private List<String> publishers;

	private Integer metacriticScore;

	/** 스크린샷 주소, 응답 순서대로(JSONB). null 이면 아직 수집 전, 빈 목록이면 스크린샷 없음 */
	@JdbcTypeCode(SqlTypes.JSON)
	private List<Screenshot> screenshots;

	private Integer reviewScore;

	private Integer totalPositive;

	private Integer totalNegative;

	private Integer totalReviews;

	private Instant lastSyncedAt;

	/** "도움이 됨 순" 리뷰를 마지막으로 수집한 시각. null 이면 아직 수집한 적 없음. */
	private Instant helpfulReviewsSyncedAt;

	/** 도움이 됨 순 차례에 Steam 이 0건을 돌려준 시각. 값이 있으면 요일과 상관없이 다음 실행에 다시 받는다 */
	private Instant helpfulReviewsEmptyAt;

	/**
	 * 현재 수집 대상에 든 게임의 Steam 상점 한국 "최고 인기" 순위를 게임만 센 번호(1부터 빈칸 없음). 대상 밖이면 null.
	 * 유료 게임은 유료 TOP N 안, 무료 게임은 게임 번호 free-max-rank 위 안일 때만 값이 있다.
	 */
	private Integer storeRank;

	/** 마지막으로 수집 대상 순위에 든 시각. 순위 밖으로 밀려나도 남긴다. */
	private Instant storeRankedAt;

	private Game(Long steamAppId) {
		this.steamAppId = Objects.requireNonNull(steamAppId, "steamAppId must not be null");
	}

	public static Game register(Long steamAppId) {
		return new Game(steamAppId);
	}

	public void updateAppType(String appType) {
		this.appType = appType;
	}

	/** Steam 이 게임이 아니라고(DLC, 소프트웨어 등) 알려준 앱이면 true. 아직 모르면 false. */
	public boolean isNonGame() {
		return appType != null && !APP_TYPE_GAME.equals(appType);
	}

	public void updateDetails(String name, String shortDescription, String headerImageUrl,
			Boolean koreanTextSupported, Boolean koreanVoiceSupported,
			String releaseDateText, LocalDate releaseDate, Boolean comingSoon, Boolean free) {
		this.name = name;
		this.shortDescription = shortDescription;
		this.headerImageUrl = headerImageUrl;
		this.koreanTextSupported = koreanTextSupported;
		this.koreanVoiceSupported = koreanVoiceSupported;
		this.releaseDateText = releaseDateText;
		this.releaseDate = releaseDate;
		this.comingSoon = comingSoon;
		this.free = free;
	}

	/** 개발사·배급사·메타크리틱 점수. 응답에 없으면 null 로 덮는다(다른 정보 필드와 같이 예전 값을 남기지 않는다) */
	public void updateCredits(List<String> developers, List<String> publishers, Integer metacriticScore) {
		this.developers = developers == null ? null : List.copyOf(developers);
		this.publishers = publishers == null ? null : List.copyOf(publishers);
		this.metacriticScore = metacriticScore;
	}

	/** 스크린샷을 통째로 바꾼다. 없으면 빈 목록을 넘겨 "수집했지만 없음"으로 남긴다 */
	public void updateScreenshots(List<Screenshot> screenshots) {
		this.screenshots = List.copyOf(screenshots);
	}

	public void updateReviewSummary(Integer reviewScore, Integer totalPositive,
			Integer totalNegative, Integer totalReviews) {
		this.reviewScore = reviewScore;
		this.totalPositive = totalPositive;
		this.totalNegative = totalNegative;
		this.totalReviews = totalReviews;
	}

	public void markSynced(Instant syncedAt) {
		this.lastSyncedAt = Objects.requireNonNull(syncedAt, "syncedAt must not be null");
	}

	/** 도움이 됨 순을 받았다(0건 재시도 표시를 지운다) */
	public void markHelpfulReviewsSynced(Instant syncedAt) {
		this.helpfulReviewsSyncedAt = Objects.requireNonNull(syncedAt, "syncedAt must not be null");
		this.helpfulReviewsEmptyAt = null;
	}

	/** 도움이 됨 순 차례에 Steam 이 0건을 돌려줬다. 수집 시각은 그대로 두고 다음 날 요일과 상관없이 다시 받는다 */
	public void markHelpfulReviewsEmpty(Instant at) {
		this.helpfulReviewsEmptyAt = Objects.requireNonNull(at, "at must not be null");
	}

	/** 오늘 수집 대상 순위에 들었다. */
	public void rankInStore(int rank, Instant rankedAt) {
		this.storeRank = rank;
		this.storeRankedAt = Objects.requireNonNull(rankedAt, "rankedAt must not be null");
	}

	/** 수집 대상 순위 밖으로 밀려났다. 마지막으로 순위에 든 시각(storeRankedAt)은 남긴다. */
	public void dropFromStoreRanking() {
		this.storeRank = null;
	}

	public boolean isRanked() {
		return storeRank != null;
	}
}
