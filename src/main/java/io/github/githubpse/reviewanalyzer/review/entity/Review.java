package io.github.githubpse.reviewanalyzer.review.entity;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Steam 리뷰. 작성자 정보(author.steamid 등)는 개인정보라 저장하지 않는다.
 */
@Getter
@Entity
@Table(name = "review",
		indexes = {
				@Index(name = "idx_review_game_written_at", columnList = "game_id, written_at DESC")
		})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review {

	/** Steam 언어 코드: 한국어 */
	public static final String KOREAN = "koreana";
	/** Steam 언어 코드: 영어 */
	public static final String ENGLISH = "english";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "game_id", nullable = false)
	private Game game;

	@Column(nullable = false, unique = true, length = 32)
	private String steamReviewId;

	@Column(nullable = false, length = 32)
	private String language;

	@Column(name = "is_positive", nullable = false)
	private Boolean positive;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String content;

	private Integer playtimeAtReview;

	@Column(nullable = false)
	private Integer votesUp;

	@Column(nullable = false)
	private Instant writtenAt;

	@Column(nullable = false)
	private Instant collectedAt;

	/** Steam 의 마지막 수정 시각. 다시 받았을 때 값이 다르면 본문을 덮어쓰고 다시 분석한다. NULL 이면 아직 모름(V3 이전 행) */
	private Instant steamUpdatedAt;

	/** 마지막 도움이 됨 순 수집에서 품질 기준을 통과한 순서(언어마다 1부터). 그 수집에 없었으면 NULL */
	private Integer helpfulRank;

	/** 최신순으로 받은 적이 있으면 true. 최신순 칸 후보이고, 최신순 기준 시각 계산에 쓴다 */
	@Column(nullable = false)
	private boolean recentFetched;

	/** 게임 리뷰 박스(도움이 됨 순 칸 + 최신순 칸) 안이면 true. 수집이 끝날 때마다 게임 단위로 다시 계산한다 */
	@Column(nullable = false)
	private boolean inBox;

	private Review(Game game, String steamReviewId, String language, Boolean positive, String content,
			Integer playtimeAtReview, Integer votesUp, Instant writtenAt, Instant steamUpdatedAt, Instant collectedAt) {
		this.game = game;
		this.steamReviewId = steamReviewId;
		this.language = language;
		this.positive = positive;
		this.content = content;
		this.playtimeAtReview = playtimeAtReview;
		this.votesUp = votesUp;
		this.writtenAt = writtenAt;
		this.steamUpdatedAt = steamUpdatedAt;
		this.collectedAt = collectedAt;
	}

	public static Review of(Game game, String steamReviewId, String language, Boolean positive, String content,
			Integer playtimeAtReview, Integer votesUp, Instant writtenAt, Instant steamUpdatedAt, Instant collectedAt) {
		return new Review(game, steamReviewId, language, positive, content,
				playtimeAtReview, votesUp, writtenAt, steamUpdatedAt, collectedAt);
	}

	/**
	 * 다시 받은 내용으로 갱신한다. 도움이 됨 수는 늘 새 값으로 바꾼다.
	 * Steam 수정 시각이 저장된 값과 다르면 본문·추천 여부를 덮어쓴다. 저장된 값이 없으면(V3 이전 행) 값만 채운다.
	 *
	 * @return 본문을 덮어썼으면 true(호출하는 쪽이 예전 분석을 지워 다시 분석하게 한다)
	 */
	public boolean refresh(Boolean positive, String content, Integer votesUp, Instant steamUpdatedAt) {
		this.votesUp = votesUp;
		if (steamUpdatedAt == null) {
			return false;
		}
		if (this.steamUpdatedAt == null) {
			this.steamUpdatedAt = steamUpdatedAt;
			return false;
		}
		if (this.steamUpdatedAt.equals(steamUpdatedAt)) {
			return false;
		}
		this.positive = positive;
		this.content = content;
		this.steamUpdatedAt = steamUpdatedAt;
		return true;
	}

	/** 이번 도움이 됨 순 수집에서 통과한 순서를 기록한다 */
	public void rankInHelpful(int rank) {
		this.helpfulRank = rank;
	}

	/** 최신순으로 받았다 */
	public void markRecentFetched() {
		this.recentFetched = true;
	}

	/** 다시 받았는데 품질 기준에 걸렸다(고친 내용이 걸린 경우 등). 두 칸 후보에서 모두 빠진다 */
	public void excludeFromSlots() {
		this.helpfulRank = null;
		this.recentFetched = false;
	}
}
