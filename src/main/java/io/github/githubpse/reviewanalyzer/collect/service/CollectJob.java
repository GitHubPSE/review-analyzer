package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.collect.client.SteamClient;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.ChartRank;
import io.github.githubpse.reviewanalyzer.collect.exception.AppNotAvailableException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamBlockedException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import io.github.githubpse.reviewanalyzer.collect.parser.MostPlayedGamesParser;
import io.github.githubpse.reviewanalyzer.collect.service.CollectDataWriter.RankedGame;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 하루 수집 1회.
 *
 * <ol>
 *   <li>Steam 최고 동시접속자 차트를 받아 순위대로 훑으며 게임 top-games 개를 정보·가격·리뷰까지 수집한다.
 *       비게임 앱, 무료 게임, 한국 가격이 없는 게임(출시 전 등), 한국 상점에 없는 앱(appdetails success=false), 설정의 제외 앱(excluded-app-ids)은 건너뛰고
 *       다음 순위로 넘어간다. 수집에 실패한 게임은 한 자리로 센다.</li>
 *   <li>이번에 고른 게임에 순위를 기록하고, 나머지는 순위를 비운다(목록 API 는 순위가 있는 게임만 보여 준다).</li>
 *   <li>TOP 밖의 유료 게임(한 번이라도 게임으로 확인된 앱)은 정보·가격만 수집한다. 가격 이력은 다시 받을 수 없기 때문이다.</li>
 * </ol>
 *
 * 차트 요청이 실패하면 마지막으로 기록된 순위로 수집하고 순위는 바꾸지 않는다.
 * 한 게임이 실패해도 로그만 남기고 다음 게임으로 넘어간다.
 * 단, 재시도 뒤에도 차단 응답이 계속되면({@link SteamBlockedException}) 그날 수집을 멈춘다. 남은 게임은 요청하지 않고,
 * TOP 단계에서 멈췄으면 순위도 바꾸지 않는다(기존 데이터로 운영). 차트 요청이 차단돼도 마지막 순위로 넘어가지 않고 멈춘다.
 */
@Slf4j
@Component
public class CollectJob {

	private final GameRepository gameRepository;
	private final GameCollectService gameCollectService;
	private final CollectDataWriter writer;
	private final SteamClient steamClient;
	private final MostPlayedGamesParser chartParser;
	private final int topGames;
	private final Set<Long> excludedAppIds;
	private final Clock clock;

	public CollectJob(GameRepository gameRepository, GameCollectService gameCollectService, CollectDataWriter writer,
			SteamClient steamClient, MostPlayedGamesParser chartParser, SteamProperties properties, Clock clock) {
		this.gameRepository = gameRepository;
		this.gameCollectService = gameCollectService;
		this.writer = writer;
		this.steamClient = steamClient;
		this.chartParser = chartParser;
		this.topGames = properties.collect().topGames();
		this.excludedAppIds = properties.collect().excludedAppIds();
		this.clock = clock;
	}

	public Result run() {
		long startedAt = System.nanoTime();
		steamClient.resetBlockStats();
		Counter top = new Counter();
		Counter priceOnly = new Counter();
		boolean blocked = false;
		try {
			collectAll(top, priceOnly);
		} catch (SteamBlockedException e) {
			blocked = true;
			log.warn("[collect] 차단이 계속돼 오늘 수집 중단 (남은 요청 보내지 않음, 기존 데이터로 운영) 사유={}", e.getMessage());
		}

		Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
		SteamClient.BlockStats blockStats = steamClient.blockStats();
		log.info("[collect] 완료 TOP 성공={} 건너뜀(비게임·무료·가격없음·한국상점없음)={} 실패={} | 순위밖 정보·가격 성공={} 실패={}"
						+ " | 차단응답={}회 대기={}s 중단={} | 소요={}s",
				top.succeeded, top.skipped, top.failed, priceOnly.succeeded, priceOnly.failed,
				blockStats.responses(), blockStats.waited().toSeconds(), blocked, elapsed.toSeconds());
		return new Result(top.succeeded, top.skipped, top.failed, priceOnly.succeeded, priceOnly.failed, blocked);
	}

	/** TOP 수집 → 순위 기록 → 순위 밖 정보·가격. 차단되면 SteamBlockedException 이 그대로 올라간다 */
	private void collectAll(Counter top, Counter priceOnly) {
		Ranking ranking = loadRanking();
		log.info("[collect] 시작 수집목표=게임 {}개 ({} 응답 {}개에서 선정, 비게임 앱 포함)", topGames,
				ranking.fromChart() ? "차트" : "마지막 순위", ranking.ranks().size());

		List<RankedGame> selected = new ArrayList<>();
		Set<Long> visitedIds = new HashSet<>();   // 오늘 TOP 단계에서 이미 appdetails 를 요청한 게임
		for (ChartRank rank : ranking.ranks()) {
			if (selected.size() >= topGames || interrupted()) {
				break;
			}
			if (excludedAppIds.contains(rank.appId())) {
				continue;
			}
			Game game = gameRepository.findBySteamAppId(rank.appId())
					.orElseGet(() -> gameRepository.save(Game.register(rank.appId())));
			if (game.isNonGame()) {
				continue;
			}
			visitedIds.add(game.getId());
			CollectOutcome outcome = collectSafely(game, top, () -> gameCollectService.collect(game));
			if (takesSlot(outcome)) {
				selected.add(new RankedGame(game.getId(), rank.rank(), rank.peakPlayers()));
			}
		}
		if (selected.size() < topGames) {
			log.warn("[collect] 차트에서 게임을 {}개만 찾음 (목표 {}개)", selected.size(), topGames);
		}
		if (ranking.fromChart()) {
			writer.updateChartRanks(selected, clock.instant());
		}

		for (Game game : gameRepository.findAllGames()) {
			if (interrupted()) {
				break;
			}
			// 오늘 이미 요청한 게임은 다시 요청하지 않는다. 무료 게임은 받을 가격이 없다(유료로 바뀌면 차트에 들었을 때 다시 확인된다)
			if (visitedIds.contains(game.getId()) || excludedAppIds.contains(game.getSteamAppId())
					|| Boolean.TRUE.equals(game.getFree())) {
				continue;
			}
			collectSafely(game, priceOnly, () -> gameCollectService.collectDetailsOnly(game));
		}
	}

	/** 차트를 받는다. 실패하면 마지막으로 기록된 순위(DB)를 쓴다. */
	private Ranking loadRanking() {
		try {
			return new Ranking(chartParser.parse(steamClient.fetchMostPlayedGames()), true);
		} catch (SteamBlockedException e) {
			throw e;   // 차단이면 마지막 순위로 이어 가지 않고 멈춘다
		} catch (Exception e) {
			log.warn("[collect] 차트 요청 실패, 마지막 순위로 수집 사유={}: {}", e.getClass().getSimpleName(), e.getMessage());
			List<ChartRank> last = gameRepository.findRanked().stream()
					.map(g -> new ChartRank(g.getChartRank(), g.getSteamAppId(), g.getChartPeakPlayers()))
					.toList();
			if (last.isEmpty()) {
				log.error("[collect] 마지막 순위도 없음. 순위 밖 게임의 정보·가격만 수집한다");
			}
			return new Ranking(last, false);
		}
	}

	private CollectOutcome collectSafely(Game game, Counter counter, CollectTask task) {
		try {
			CollectOutcome outcome = task.run();
			if (outcome == CollectOutcome.SKIPPED_NOT_GAME || outcome == CollectOutcome.SKIPPED_FREE
					|| outcome == CollectOutcome.SKIPPED_NO_PRICE) {
				counter.skipped++;
			} else {
				counter.succeeded++;
			}
			return outcome;
		} catch (AppNotAvailableException e) {
			// 한국 상점 미판매·삭제된 앱: 실패가 아니라 건너뜀. TOP 자리를 세지 않는다
			counter.skipped++;
			log.info("[collect] 한국 상점에 없음, 건너뜀 appId={}", game.getSteamAppId());
			return CollectOutcome.NOT_AVAILABLE;
		} catch (SteamBlockedException e) {
			counter.failed++;
			throw e;
		} catch (SteamResponseException e) {
			counter.failed++;
			log.warn("[collect] 건너뜀 appId={} 사유=응답 형식 이상: {}", game.getSteamAppId(), e.getMessage());
		} catch (Exception e) {
			counter.failed++;
			log.warn("[collect] 실패 appId={} 사유={}: {}",
					game.getSteamAppId(), e.getClass().getSimpleName(), e.getMessage(), e);
		}
		return null;
	}

	/** 성공한 게임과 실패한 게임(null)은 자리를 차지한다. 비게임·무료·한국 가격 없음·한국 상점에 없는 앱은 다음 순위로 넘긴다 */
	private static boolean takesSlot(CollectOutcome outcome) {
		return outcome != CollectOutcome.SKIPPED_NOT_GAME && outcome != CollectOutcome.SKIPPED_FREE
				&& outcome != CollectOutcome.SKIPPED_NO_PRICE && outcome != CollectOutcome.NOT_AVAILABLE;
	}

	private boolean interrupted() {
		if (Thread.currentThread().isInterrupted()) {
			log.warn("[collect] 인터럽트로 중단");
			return true;
		}
		return false;
	}

	@FunctionalInterface
	private interface CollectTask {
		CollectOutcome run();
	}

	private static final class Counter {
		int succeeded;
		int skipped;
		int failed;
	}

	private record Ranking(List<ChartRank> ranks, boolean fromChart) {
	}

	/**
	 * @param succeeded         TOP 게임 정보·가격·리뷰 수집 성공
	 * @param skipped           비게임·무료·한국 가격 없음으로 판정되거나 한국 상점에 없어 건너뛴 앱(설정의 제외 앱은 세지 않는다)
	 * @param failed            TOP 게임 수집 실패
	 * @param priceOnlySucceeded TOP 밖 게임 정보·가격 수집 성공
	 * @param priceOnlyFailed   TOP 밖 게임 정보·가격 수집 실패
	 * @param blocked           차단 응답이 계속돼 중간에 멈췄으면 true
	 */
	public record Result(int succeeded, int skipped, int failed, int priceOnlySucceeded, int priceOnlyFailed,
			boolean blocked) {
	}
}
