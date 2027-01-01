package io.github.githubpse.reviewanalyzer.catalog.service;

import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameDetailResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameFeature;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameSummaryResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.PriceResponse;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameTagRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class GameQueryService {

	/** 상세 화면 가격 추이 기간(일, 오늘 포함) */
	static final int PRICE_HISTORY_DAYS = 90;
	/** collected_date 가 Asia/Seoul 기준이므로 기간 계산도 같은 기준을 쓴다. */
	private static final ZoneId PRICE_ZONE = ZoneId.of("Asia/Seoul");

	private final GameRepository gameRepository;
	private final GamePriceHistoryRepository priceHistoryRepository;
	private final GameTagRepository gameTagRepository;
	private final GameAspectReader gameAspectReader;
	private final Clock clock;
	/** 무료 포함 목록의 범위: 상점 순위 이 위 안(무료 게임을 수집하는 범위와 같다) */
	private final int freeMaxRank;

	public GameQueryService(GameRepository gameRepository, GamePriceHistoryRepository priceHistoryRepository,
			GameTagRepository gameTagRepository, GameAspectReader gameAspectReader, Clock clock,
			@Value("${steam.collect.free-max-rank}") int freeMaxRank) {
		this.gameRepository = gameRepository;
		this.priceHistoryRepository = priceHistoryRepository;
		this.gameTagRepository = gameTagRepository;
		this.gameAspectReader = gameAspectReader;
		this.clock = clock;
		this.freeMaxRank = freeMaxRank;
	}

	/**
	 * 목록. 상점 순위순. 가격·장르·항목별 평가는 목록에 든 게임 전체를 한 번에 읽는다(게임 수와 상관없이 쿼리 수가 같다).
	 *
	 * @param includeFree true 면 게임 번호 free-max-rank 위 안의 유료·무료 게임(화면 순위 = 저장된 순위, 1부터 빈칸 없음),
	 *                    false 면 순위에 든 유료 게임(화면 순위 = 1부터 다시 매김)
	 */
	public List<GameSummaryResponse> getGames(boolean includeFree) {
		List<Game> ranked = includeFree ? gameRepository.findRankedWithin(freeMaxRank) : gameRepository.findRankedPaid();
		List<Long> gameIds = ranked.stream().map(Game::getId).toList();
		Map<Long, GamePriceHistory> latestPrices = priceHistoryRepository.findLatestOf(gameIds.toArray(Long[]::new)).stream()
				.collect(Collectors.toMap(p -> p.getGame().getId(), Function.identity()));
		Map<Long, List<String>> genres = gameTagRepository.findGenreNames(gameIds);
		Map<Long, GameAspectSummary> aspects = gameAspectReader.findSummaries(gameIds);
		return IntStream.range(0, ranked.size())
				.mapToObj(i -> {
					Game game = ranked.get(i);
					int rank = includeFree ? game.getStoreRank() : i + 1;
					return GameSummaryResponse.of(game, rank, priceOf(game, latestPrices.get(game.getId())),
							genres.getOrDefault(game.getId(), List.of()), aspects.get(game.getId()));
				})
				.toList();
	}

	public GameDetailResponse getGame(Long gameId) {
		Game game = gameRepository.findById(gameId)
				.filter(g -> !g.isNonGame())
				.orElseThrow(() -> new GameNotFoundException(gameId));
		List<String> genres = gameTagRepository.findGenreNames(List.of(gameId)).getOrDefault(gameId, List.of());
		List<GameFeature> features = GameFeature.of(gameTagRepository.findCategoryIds(gameId));
		if (!game.isRanked()) {
			// 순위 밖: 바뀌지 않는 정보만 준다(가격·순위·평가·메타크리틱·스크린샷은 응답에서 숨긴다)
			return GameDetailResponse.of(game, genres, features, null, null, List.of());
		}
		if (Boolean.TRUE.equals(game.getFree())) {
			return GameDetailResponse.of(game, genres, features, null, null, List.of());
		}
		int paidRank = Math.toIntExact(gameRepository.countRankedPaidUpTo(game.getStoreRank()));

		LocalDate today = LocalDate.ofInstant(clock.instant(), PRICE_ZONE);
		LocalDate from = today.minusDays(PRICE_HISTORY_DAYS - 1);
		List<PriceResponse> history = priceHistoryRepository
				.findByGameIdAndCollectedDateGreaterThanEqualOrderByCollectedDateAsc(gameId, from).stream()
				.map(PriceResponse::from)
				.toList();
		// 최근 가격은 기간과 관계없이 가장 마지막 수집값 (수집이 오래 실패했어도 마지막으로 알려진 가격을 보여준다)
		PriceResponse latest = priceHistoryRepository.findFirstByGameIdOrderByCollectedDateDesc(gameId)
				.map(PriceResponse::from)
				.orElse(null);
		return GameDetailResponse.of(game, genres, features, paidRank, latest, history);
	}

	/** 무료로 바뀐 게임은 예전 가격 이력이 남아 있어도 가격을 보여주지 않는다. */
	private PriceResponse priceOf(Game game, GamePriceHistory latest) {
		if (latest == null || Boolean.TRUE.equals(game.getFree())) {
			return null;
		}
		return PriceResponse.from(latest);
	}
}
