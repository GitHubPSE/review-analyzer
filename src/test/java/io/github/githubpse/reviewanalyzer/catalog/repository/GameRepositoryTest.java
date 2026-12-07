package io.github.githubpse.reviewanalyzer.catalog.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@RepositoryTest
class GameRepositoryTest {

	@Autowired
	GameRepository gameRepository;

	@Autowired
	EntityManager em;

	@Test
	void 등록_직후에는_steamAppId만_있고_수집_필드는_null이며_감사_시각이_채워진다() {
		Game saved = gameRepository.saveAndFlush(Game.register(999_001L));
		em.clear();

		Game found = gameRepository.findBySteamAppId(999_001L).orElseThrow();

		assertThat(found.getId()).isEqualTo(saved.getId());
		assertThat(found.getName()).isNull();
		assertThat(found.getKoreanTextSupported()).isNull();
		assertThat(found.getLastSyncedAt()).isNull();
		assertThat(found.getCreatedAt()).isNotNull();
		assertThat(found.getUpdatedAt()).isNotNull();
	}

	@Test
	void 수집_정보를_갱신하면_저장된다() {
		Game game = gameRepository.saveAndFlush(Game.register(999_002L));
		Instant syncedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

		game.updateDetails("ELDEN RING", "설명", "https://example.com/header.jpg",
				true, false, "2022년 2월 24일", LocalDate.of(2022, 2, 24), false, false);
		game.updateReviewSummary(9, 900, 100, 1000);
		game.markSynced(syncedAt);
		gameRepository.flush();
		em.clear();

		Game found = gameRepository.findBySteamAppId(999_002L).orElseThrow();
		assertThat(found.getName()).isEqualTo("ELDEN RING");
		assertThat(found.getKoreanTextSupported()).isTrue();
		assertThat(found.getKoreanVoiceSupported()).isFalse();
		assertThat(found.getReleaseDate()).isEqualTo(LocalDate.of(2022, 2, 24));
		assertThat(found.getFree()).isFalse();
		assertThat(found.getTotalReviews()).isEqualTo(1000);
		assertThat(found.getLastSyncedAt()).isEqualTo(syncedAt);
	}

	@Test
	void 목록_대상은_순위가_있는_게임만_순위순이고_비게임과_순위_밖은_뺀다() {
		Instant now = Instant.parse("2026-11-28T00:00:00Z");
		Game third = Game.register(999_011L);              // 아직 수집 전(type 모름)이어도 순위가 있으면 포함
		third.rankInStore(3, now);
		Game first = Game.register(999_012L);
		first.updateAppType("game");
		first.rankInStore(1, now);
		Game rankedDlc = Game.register(999_013L);
		rankedDlc.updateAppType("dlc");
		rankedDlc.rankInStore(2, now);
		Game dropped = Game.register(999_014L);            // 순위 밖
		dropped.updateAppType("game");
		gameRepository.saveAllAndFlush(List.of(third, first, rankedDlc, dropped));
		em.clear();

		assertThat(gameRepository.findRanked())
				.extracting(Game::getSteamAppId)
				.containsExactly(999_012L, 999_011L);
	}

	@Test
	void 무료_포함_목록은_순위_범위_안만_유료만_목록은_무료를_뺀다() {
		Instant now = Instant.parse("2026-11-28T00:00:00Z");
		Game paid = Game.register(999_031L);
		paid.updateDetails("Paid", null, null, null, null, null, null, false, false);
		paid.rankInStore(1, now);
		Game free = Game.register(999_032L);
		free.updateDetails("Free", null, null, null, null, null, null, false, true);
		free.rankInStore(2, now);
		Game collecting = Game.register(999_033L);          // 무료 여부를 아직 모르면 유료 목록에 넣는다
		collecting.rankInStore(3, now);
		Game paidBeyond = Game.register(999_034L);
		paidBeyond.updateDetails("Paid Beyond", null, null, null, null, null, null, false, false);
		paidBeyond.rankInStore(150, now);
		gameRepository.saveAllAndFlush(List.of(paid, free, collecting, paidBeyond));
		em.clear();

		assertThat(gameRepository.findRankedWithin(100)).extracting(Game::getSteamAppId)
				.containsExactly(999_031L, 999_032L, 999_033L);
		assertThat(gameRepository.findRankedPaid()).extracting(Game::getSteamAppId)
				.containsExactly(999_031L, 999_033L, 999_034L);
	}

	@Test
	void 순위_밖으로_밀려나면_순위는_비우고_마지막으로_순위에_든_시각은_남긴다() {
		Instant rankedAt = Instant.parse("2026-11-27T16:00:00Z");
		Game game = Game.register(999_015L);
		game.rankInStore(7, rankedAt);

		game.dropFromStoreRanking();

		assertThat(game.isRanked()).isFalse();
		assertThat(game.getStoreRank()).isNull();
		assertThat(game.getStoreRankedAt()).isEqualTo(rankedAt);
	}

	@Test
	void 게임_전체는_type이_game인_앱만_준다() {
		Game unknown = Game.register(999_021L);
		Game game = Game.register(999_022L);
		game.updateAppType("game");
		Game app = Game.register(999_023L);
		app.updateAppType("application");
		gameRepository.saveAllAndFlush(List.of(unknown, game, app));
		em.clear();

		assertThat(gameRepository.findAllGames())
				.extracting(Game::getSteamAppId)
				.contains(999_022L)
				.doesNotContain(999_021L, 999_023L);
	}

	@Test
	void steamAppId가_중복되면_예외가_발생한다() {
		gameRepository.saveAndFlush(Game.register(999_099L));

		assertThatThrownBy(() -> gameRepository.saveAndFlush(Game.register(999_099L)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
