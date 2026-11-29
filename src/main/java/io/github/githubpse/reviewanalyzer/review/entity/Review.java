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
				@Index(name = "idx_review_game_written_at", columnList = "game_id, written_at DESC"),
				@Index(name = "idx_review_game_lang_votes", columnList = "game_id, language, votes_up DESC, id DESC")
		})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review {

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

	private Review(Game game, String steamReviewId, String language, Boolean positive, String content,
			Integer playtimeAtReview, Integer votesUp, Instant writtenAt, Instant collectedAt) {
		this.game = game;
		this.steamReviewId = steamReviewId;
		this.language = language;
		this.positive = positive;
		this.content = content;
		this.playtimeAtReview = playtimeAtReview;
		this.votesUp = votesUp;
		this.writtenAt = writtenAt;
		this.collectedAt = collectedAt;
	}

	public static Review of(Game game, String steamReviewId, String language, Boolean positive, String content,
			Integer playtimeAtReview, Integer votesUp, Instant writtenAt, Instant collectedAt) {
		return new Review(game, steamReviewId, language, positive, content,
				playtimeAtReview, votesUp, writtenAt, collectedAt);
	}
}
