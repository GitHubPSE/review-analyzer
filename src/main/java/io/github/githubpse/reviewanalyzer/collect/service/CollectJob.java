package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.collect.client.SteamClient;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.StoreRank;
import io.github.githubpse.reviewanalyzer.collect.dto.StoreRankPage;
import io.github.githubpse.reviewanalyzer.collect.exception.AppNotAvailableException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamBlockedException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import io.github.githubpse.reviewanalyzer.collect.parser.TopSellersParser;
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
 *   <li>Steam 상점 한국 "최고 인기" 순위를 페이지(page-size)씩 받아 위에서부터 내려가며 수집한다.
 *       유료 게임은 top-games 개가 찰 때까지, 무료 게임은 전체 순위 free-max-rank 위 안의 것만 정보·가격·리뷰까지 받는다.
 *       max-rank 위까지만 본다. 비게임 앱, 한국 가격이 없는 게임(출시 전 등), 한국 상점에 없는 앱(appdetails success=false),
 *       설정의 제외 앱(excluded-app-ids), free-max-rank 위 밖의 무료 게임은 순위를 기록하지 않고 넘어간다.
 *       수집에 실패한 게임은 순위를 기록하고, 무료로 알려진 게임이 아니면 유료 한 자리로 센다.</li>
 *   <li>이번에 고른 게임에 상점 순위를 기록하고, 나머지는 순위를 비운다(목록 API 는 순위가 있는 게임만 보여 준다).</li>
 *   <li>순위 밖의 유료 게임(한 번이라도 게임으로 확인된 앱)은 정보·가격만 수집한다. 가격 이력은 다시 받을 수 없기 때문이다.</li>
 * </ol>
 *
 * 첫 페이지 요청이 실패하면 마지막으로 기록된 순위(DB)로 수집하고 순위는 바꾸지 않는다.
 * 둘째 페이지부터 실패하면 순위 단계를 거기서 멈추고 순위는 바꾸지 않는다(반쯤 모은 순위로 덮지 않는다).
 * 한 게임이 실패해도 로그만 남기고 다음 게임으로 넘어간다.
 * 단, 재시도 뒤에도 차단 응답이 계속되면({@link SteamBlockedException}) 그날 수집을 멈춘다. 남은 게임은 요청하지 않고,
 * 순위 단계에서 멈췄으면 순위도 바꾸지 않는다(기존 데이터로 운영). 순위 요청이 차단돼도 마지막 순위로 넘어가지 않고 멈춘다.
 */
@Slf4j
@Component
public class CollectJob {

	private final GameRepository gameRepository;
	private final GameCollectService gameCollectService;
	private final CollectDataWriter writer;
	private final SteamClient steamClient;
	private final TopSellersParser topSellersParser;
	private final int topGames;
	private final int freeMaxRank;
	private final int maxRank;
	private final int pageSize;
	private final Set<Long> excludedAppIds;
	private final Clock clock;

	public CollectJob(GameRepository gameRepository, GameCollectService gameCollectService, CollectDataWriter writer,
			SteamClient steamClient, TopSellersParser topSellersParser, SteamProperties properties, Clock clock) {
		this.gameRepository = gameRepository;
		this.gameCollectService = gameCollectService;
		this.writer = writer;
		this.steamClient = steamClient;
		this.topSellersParser = topSellersParser;
		this.topGames = properties.collect().topGames();
		this.freeMaxRank = properties.collect().freeMaxRank();
		this.maxRank = properties.collect().maxRank();
		this.pageSize = properties.collect().pageSize();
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
		log.info("[collect] 완료 순위 성공={}(무료 {}) 건너뜀(비게임·순위밖무료·가격없음·한국상점없음)={} 실패={}"
						+ " | 순위밖 정보·가격 성공={} 실패={} | 차단응답={}회 대기={}s 중단={} | 소요={}s",
				top.succeeded, top.free, top.skipped, top.failed, priceOnly.succeeded, priceOnly.failed,
				blockStats.responses(), blockStats.waited().toSeconds(), blocked, elapsed.toSeconds());
		if (top.noReviews > 0) {
			log.warn("[collect] 도움순 리뷰 0건 게임={}개 (수집 완료로 기록하지 않고 다음 날 다시 시도)", top.noReviews);
		}
		return new Result(top.succeeded, top.skipped, top.failed, priceOnly.succeeded, priceOnly.failed, blocked,
				top.noReviews);
	}

	/** 순위 수집 → 순위 기록 → 순위 밖 정보·가격. 차단되면 SteamBlockedException 이 그대로 올라간다 */
	private void collectAll(Counter top, Counter priceOnly) {
		Set<Long> visitedIds = new HashSet<>();   // 오늘 순위 단계에서 이미 appdetails 를 요청한 게임
		collectRanked(top, visitedIds);

		for (Game game : gameRepository.findAllGames()) {
			if (interrupted()) {
				break;
			}
			// 오늘 이미 요청한 게임은 다시 요청하지 않는다. 무료 게임은 받을 가격이 없다(순위에 들면 그때 다시 확인된다)
			if (visitedIds.contains(game.getId()) || excludedAppIds.contains(game.getSteamAppId())
					|| Boolean.TRUE.equals(game.getFree())) {
				continue;
			}
			collectSafely(game, priceOnly, () -> gameCollectService.collectDetailsOnly(game));
		}
	}

	/** 상점 순위를 내려가며 수집하고, 순위를 끝까지 받았으면 기록한다 */
	private void collectRanked(Counter top, Set<Long> visitedIds) {
		Ranking ranking = loadFirstPage();
		log.info("[collect] 시작 수집목표=유료 게임 {}개 + 무료는 {}위 안 ({} {}개부터, 최대 {}위)", topGames, freeMaxRank,
				ranking.fromStore() ? "상점 순위 첫 페이지" : "마지막 순위", ranking.ranks().size(), maxRank);

		List<RankedGame> selected = new ArrayList<>();
		int paid = 0;
		List<StoreRank> ranks = ranking.ranks();
		StoreRankPage page = ranking.page();
		int start = 0;
		while (true) {
			for (StoreRank rank : ranks) {
				if (paid >= topGames || rank.rank() > maxRank || interrupted()) {
					break;
				}
				Slot slot = collectRank(rank, top, visitedIds);
				if (slot != Slot.NONE) {
					selected.add(new RankedGame(slot.gameId, rank.rank()));
				}
				if (slot.paid) {
					paid++;
				}
			}
			start += pageSize;
			if (!ranking.fromStore() || paid >= topGames || start >= maxRank || isLastPage(page, start)
					|| Thread.currentThread().isInterrupted()) {
				break;
			}
			try {
				page = topSellersParser.parse(steamClient.fetchTopSellers(start, pageSize), start);
				ranks = page.ranks();
			} catch (SteamBlockedException e) {
				throw e;
			} catch (Exception e) {
				log.warn("[collect] 상점 순위 {}위부터 요청 실패, 순위 단계를 멈추고 순위는 그대로 둠 사유={}: {}",
						start + 1, e.getClass().getSimpleName(), e.getMessage());
				return;
			}
		}
		if (paid < topGames) {
			log.warn("[collect] 상점 순위 {}위 안에서 유료 게임을 {}개만 찾음 (목표 {}개)", maxRank, paid, topGames);
		}
		if (ranking.fromStore()) {
			writer.updateStoreRanks(selected, clock.instant());
		}
	}

	/** 순위 한 줄 수집. 순위를 기록할 게임이면 그 id 와 유료 자리 여부를 돌려준다 */
	private Slot collectRank(StoreRank rank, Counter top, Set<Long> visitedIds) {
		if (excludedAppIds.contains(rank.appId())) {
			return Slot.NONE;
		}
		boolean freeAllowed = rank.rank() <= freeMaxRank;
		Game game = gameRepository.findBySteamAppId(rank.appId()).orElse(null);
		if (game == null) {
			game = gameRepository.save(Game.register(rank.appId()));
		} else if (game.isNonGame()) {
			return Slot.NONE;
		} else if (!freeAllowed && Boolean.TRUE.equals(game.getFree())) {
			// 순위 밖 무료 게임으로 이미 알려졌으면 요청하지 않는다(무료 여부는 free-max-rank 안에 들면 다시 확인된다)
			top.skipped++;
			return Slot.NONE;
		}
		Game target = game;
		boolean knownFree = Boolean.TRUE.equals(target.getFree());
		visitedIds.add(target.getId());
		CollectOutcome outcome = collectSafely(target, top, () -> gameCollectService.collect(target, freeAllowed));
		if (outcome == null) {
			return new Slot(target.getId(), !knownFree);   // 실패: 자리를 차지한다
		}
		if (outcome == CollectOutcome.COLLECTED_NO_REVIEWS || outcome == CollectOutcome.COLLECTED_FREE_NO_REVIEWS) {
			top.noReviews++;
		}
		return switch (outcome) {
			case COLLECTED, COLLECTED_NO_REVIEWS -> new Slot(target.getId(), true);
			case COLLECTED_FREE, COLLECTED_FREE_NO_REVIEWS -> {
				top.free++;
				yield new Slot(target.getId(), false);
			}
			default -> Slot.NONE;
		};
	}

	/** 받은 줄이 요청한 개수보다 적거나 전체 개수에 닿았으면 다음 페이지가 없다 */
	private boolean isLastPage(StoreRankPage page, int nextStart) {
		return page == null || page.rowCount() < pageSize
				|| (page.totalCount() != null && nextStart >= page.totalCount());
	}

	/** 상점 순위 첫 페이지를 받는다. 실패하면 마지막으로 기록된 순위(DB)를 쓴다. 차단이면 멈춘다. */
	private Ranking loadFirstPage() {
		try {
			StoreRankPage page = topSellersParser.parse(steamClient.fetchTopSellers(0, pageSize), 0);
			return new Ranking(page.ranks(), page, true);
		} catch (SteamBlockedException e) {
			throw e;   // 차단이면 마지막 순위로 이어 가지 않고 멈춘다
		} catch (Exception e) {
			log.warn("[collect] 상점 순위 요청 실패, 마지막 순위로 수집 사유={}: {}", e.getClass().getSimpleName(), e.getMessage());
			List<StoreRank> last = gameRepository.findRanked().stream()
					.map(g -> new StoreRank(g.getStoreRank(), g.getSteamAppId()))
					.toList();
			if (last.isEmpty()) {
				log.error("[collect] 마지막 순위도 없음. 순위 밖 게임의 정보·가격만 수집한다");
			}
			return new Ranking(last, null, false);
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
			// 한국 상점 미판매·삭제된 앱: 실패가 아니라 건너뜀. 순위를 기록하지 않는다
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
		int free;
		int noReviews;
		int skipped;
		int failed;
	}

	/** 순위를 기록할 게임(gameId)과 유료 자리를 차지하는지(paid). NONE 이면 기록하지 않는다 */
	private record Slot(Long gameId, boolean paid) {
		static final Slot NONE = new Slot(null, false);
	}

	/** page 는 상점에서 받은 첫 페이지(마지막 순위로 대신할 때는 null) */
	private record Ranking(List<StoreRank> ranks, StoreRankPage page, boolean fromStore) {
	}

	/**
	 * @param succeeded         순위 게임 정보·가격·리뷰 수집 성공(유료와 순위 안 무료)
	 * @param skipped           비게임·순위 밖 무료·한국 가격 없음으로 판정되거나 한국 상점에 없어 건너뛴 앱(설정의 제외 앱은 세지 않는다)
	 * @param failed            순위 게임 수집 실패
	 * @param priceOnlySucceeded 순위 밖 게임 정보·가격 수집 성공
	 * @param priceOnlyFailed   순위 밖 게임 정보·가격 수집 실패
	 * @param blocked           차단 응답이 계속돼 중간에 멈췄으면 true
	 * @param noReviews         성공한 순위 게임 중 도움이 됨 순 차례에 리뷰를 0건 받은 게임 수(다음 날 다시 시도)
	 */
	public record Result(int succeeded, int skipped, int failed, int priceOnlySucceeded, int priceOnlyFailed,
			boolean blocked, int noReviews) {
	}
}
