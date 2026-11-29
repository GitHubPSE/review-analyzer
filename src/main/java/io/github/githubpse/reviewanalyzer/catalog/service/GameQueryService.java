package io.github.githubpse.reviewanalyzer.catalog.service;

import io.github.githubpse.reviewanalyzer.catalog.dto.GameDetailResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameStatus;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameSummaryResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.PriceResponse;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
	private final Clock clock;

	public GameQueryService(GameRepository gameRepository, GamePriceHistoryRepository priceHistoryRepository,
			Clock clock) {
		this.gameRepository = gameRepository;
		this.priceHistoryRepository = priceHistoryRepository;
		this.clock = clock;
	}

	public List<GameSummaryResponse> getGames() {
		Map<Long, GamePriceHistory> latestPrices = priceHistoryRepository.findLatestOfEachGame().stream()
				.collect(Collectors.toMap(p -> p.getGame().getId(), Function.identity()));

		// 현재 TOP N(차트 순위가 있는 게임)만, 순위순. 화면 순위는 목록 안 순서(1위부터)
		List<Game> ranked = gameRepository.findRanked();
		return IntStream.range(0, ranked.size())
				.mapToObj(i -> {
					Game game = ranked.get(i);
					return GameSummaryResponse.of(game, i + 1, priceOf(game, latestPrices.get(game.getId())));
				})
				.toList();
	}

	public GameDetailResponse getGame(Long gameId) {
		Game game = gameRepository.findById(gameId)
				.filter(g -> !g.isNonGame())
				.orElseThrow(() -> new GameNotFoundException(gameId));
		Integer rank = game.isInChart() ? (int) gameRepository.countRankedBefore(game.getChartRank()) + 1 : null;
		if (Boolean.TRUE.equals(game.getFree())) {
			return GameDetailResponse.of(game, rank, null, List.of());
		}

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
		return GameDetailResponse.of(game, rank, latest, history);
	}

	/** 무료로 바뀐 게임은 예전 가격 이력이 남아 있어도 가격을 보여주지 않는다. */
	private PriceResponse priceOf(Game game, GamePriceHistory latest) {
		if (latest == null || Boolean.TRUE.equals(game.getFree())) {
			return null;
		}
		return PriceResponse.from(latest);
	}
}
