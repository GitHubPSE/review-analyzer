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
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 하루 수집 1회.
 *
 * <ol>
 *   <li>수집을 시작하기 전에 Steam 상점 한국 "최고 인기" 순위를 max-rank 번째 줄까지 페이지(page-size)씩 모두 받는다.
 *       페이지마다 수집하면 페이지 사이에 순위가 바뀌어 같은 게임이 두 번 나오므로, 순위를 짧은 시간 안에 한 번에 받는다.
 *       유료 여부는 appdetails 를 받아야 알 수 있어 유료 게임이 일찍 차도 끝까지 받는다.
 *       같은 앱이 또 나오면 먼저 나온 줄(더 높은 순위)만 남긴다.</li>
 *   <li>받은 순위를 위에서부터 내려가며 수집한다.
 *       유료 게임은 top-games 개가 찰 때까지, 무료 게임은 게임 번호 free-max-rank 위 안의 것만 정보·가격·리뷰까지 받는다.
 *       비게임 앱, 제외 콘텐츠 분류(성인 게임), 한국 가격이 없는 게임(출시 전 등),
 *       한국 상점에 없는 앱(appdetails success=false), 설정의 제외 앱(excluded-app-ids), free-max-rank 위 밖의 무료 게임은
 *       순위를 기록하지 않고 넘어간다. 수집에 실패한 게임은 순위를 기록하고, 무료로 알려진 게임이 아니면 유료 한 자리로 센다.</li>
 *   <li>수집이 끝나면 이번에 고른 게임에 게임만 센 번호(1부터 빈칸 없이)를 순위로 기록하고, 나머지는 순위를 비운다.
 *       순위 시각은 저장한 때가 아니라 상점 순위를 받기 시작한 시각이다.
 *       번호를 차지하지 않는 줄이 있어도 목록에 빈칸이 생기지 않는다.</li>
 * </ol>
 * 순위에 들지 못한 게임은 아무것도 수집하지 않는다. 다시 순위에 들면 그날부터 다시 수집한다.
 *
 * 순위 페이지가 하나라도 실패하면(응답 형식이 바뀐 경우, 줄이나 앱 번호가 하나도 없는 페이지 포함) 받은 페이지만으로 순위를 정하지 않고,
 * 마지막으로 기록된 순위(DB)로 수집하며 순위는 바꾸지 않는다. 반쯤 받은 순위로 정하면 뒤쪽 게임이 순위에서 빠져 박스가 비기 때문이다.
 * 고른 게임이 평소의 절반도 안 되면(게임 정보 응답이 한꺼번에 이상한 날) 이때도 순위를 바꾸지 않는다.
 * 한 번의 이상한 응답으로 목록이 통째로 비는 것보다 하루 지난 순위를 보여 주는 편이 낫다.
 * 한 게임이 실패해도 로그만 남기고 다음 게임으로 넘어간다.
 * 단, 재시도 뒤에도 차단 응답이 계속되면({@link SteamBlockedException}) 그날 수집을 멈춘다. 남은 게임은 요청하지 않고
 * 순위도 바꾸지 않는다(기존 데이터로 운영). 순위 요청이 차단돼도 마지막 순위로 넘어가지 않고 멈춘다.
 * 인터럽트로 중간에 멈춰도 순위는 바꾸지 않는다.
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
		boolean blocked = false;
		try {
			collectRanked(top);
		} catch (SteamBlockedException e) {
			blocked = true;
			log.warn("[collect] 차단이 계속돼 오늘 수집 중단 (남은 요청 보내지 않음, 기존 데이터로 운영) 사유={}", e.getMessage());
		}

		Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
		SteamClient.BlockStats blockStats = steamClient.blockStats();
		log.info("[collect] 완료 순위 성공={}(무료 {}) 건너뜀(비게임·성인·순위밖무료·가격없음·한국상점없음)={} 실패={}"
						+ " | 리뷰 {} 페이지상한={}개 | 차단응답={}회 대기={}s 중단={} | 소요={}s",
				top.succeeded, top.free, top.skipped, top.failed, top.quality.summary(), top.pageCapped,
				blockStats.responses(), blockStats.waited().toSeconds(), blocked, elapsed.toSeconds());
		if (top.noReviews > 0) {
			log.warn("[collect] 도움순 리뷰 0건 게임={}개 (수집 완료로 기록하지 않고 다음 날 다시 시도)", top.noReviews);
		}
		return new Result(top.succeeded, top.skipped, top.failed, blocked, top.noReviews,
				top.free, blockStats.responses(), elapsed, top.rankingFromStore,
				Optional.ofNullable(top.keptRanking), top.quality);
	}

	/** 상점 순위를 먼저 모두 받은 뒤 위에서부터 수집하고, 상점에서 받은 순위였으면 기록한다 */
	private void collectRanked(Counter top) {
		Ranking ranking = loadRanking();
		top.rankingFromStore = ranking.fromStore();
		if (interrupted()) {
			return;
		}
		log.info("[collect] 시작 수집목표=유료 게임 {}개 + 무료는 {}위 안 ({} {}개, 최대 {}번째 줄)", topGames, freeMaxRank,
				ranking.fromStore() ? "상점 순위" : "마지막 순위", ranking.ranks().size(), maxRank);

		// 수집하면서 비게임으로 바뀐 게임은 순위 조회에서 빠지므로 시작하기 전에 센다
		int previous = gameRepository.findRanked().size();
		List<RankedGame> selected = new ArrayList<>();
		for (StoreRank rank : ranking.ranks()) {
			if (top.paidSlots >= topGames || interrupted()) {
				break;
			}
			// 번호는 수집 결과를 보고 순위를 기록할 게임에만 준다. 받게 될 번호로 무료 허용 여부를 미리 정한다
			Slot slot = collectRank(rank, selected.size() + 1, top);
			if (slot != Slot.NONE) {
				selected.add(new RankedGame(slot.gameId, selected.size() + 1));
			}
		}
		if (Thread.currentThread().isInterrupted()) {
			return;   // 중간에 멈춘 결과로 순위를 덮지 않는다
		}
		if (top.paidSlots < topGames) {
			log.warn("[collect] 상점 순위 {}번째 줄 안에서 유료 게임을 {}개만 찾음 (목표 {}개)", maxRank, top.paidSlots, topGames);
		}
		if (ranking.fromStore()) {
			top.keptRanking = tooFewSelected(selected.size(), previous);
			if (top.keptRanking != null) {
				log.warn("[collect] 고른 게임이 너무 적어 순위를 바꾸지 않음 고른게임={}개 마지막순위={}개 목표={}개",
						selected.size(), top.keptRanking.previous(), topGames);
				return;
			}
			// 순위 시각은 저장한 때가 아니라 Steam 에서 순위를 받기 시작한 때다(그 시점의 순위이므로)
			writer.updateStoreRanks(selected, ranking.rankedAt());
		}
	}

	/**
	 * 고른 게임이 "마지막 순위의 게임 수와 수집 목표 중 작은 값"의 절반보다 적으면 그 내용을, 아니면 null 을 돌려준다.
	 * 수집 목표와도 비교해야 목표를 크게 줄인 날에도 순위가 바뀐다.
	 */
	private KeptRanking tooFewSelected(int selected, int previous) {
		return selected * 2 < Math.min(previous, topGames) ? new KeptRanking(selected, previous) : null;
	}

	/**
	 * 순위 한 줄 수집. 순위를 기록할 게임이면 자리(유료·무료)를 세고 그 id 를 돌려준다.
	 * 성공·실패 줄 앞에는 이 게임까지 센 진행률을 붙인다.
	 *
	 * @param nextRank 이 게임이 순위를 기록하면 받게 될 번호(게임만 센 번호)
	 */
	private Slot collectRank(StoreRank rank, int nextRank, Counter top) {
		if (excludedAppIds.contains(rank.appId())) {
			return Slot.NONE;
		}
		boolean freeAllowed = nextRank <= freeMaxRank;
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
		GameCollectResult result = collectSafely(target, top, knownFree, () -> gameCollectService.collect(target, freeAllowed));
		if (result == null) {
			return new Slot(target.getId());   // 실패: 자리를 차지한다(collectSafely 가 이미 셌다)
		}
		CollectOutcome outcome = result.outcome();
		if (outcome == CollectOutcome.COLLECTED_NO_REVIEWS || outcome == CollectOutcome.COLLECTED_FREE_NO_REVIEWS) {
			top.noReviews++;
		}
		top.quality.add(result.quality());
		if (result.pageCapped()) {
			top.pageCapped++;
		}
		return switch (outcome) {
			case COLLECTED, COLLECTED_NO_REVIEWS -> {
				log.info("[collect] {} 성공 {}", takeSlot(top, true), result.detail());
				yield new Slot(target.getId());
			}
			case COLLECTED_FREE, COLLECTED_FREE_NO_REVIEWS -> {
				top.free++;
				log.info("[collect] {} 성공 {}", takeSlot(top, false), result.detail());
				yield new Slot(target.getId());
			}
			default -> Slot.NONE;
		};
	}

	/** 자리 하나를 세고 진행률을 돌려준다. 예: [유료 37/100 · 무료 12] */
	private String takeSlot(Counter top, boolean paid) {
		if (paid) {
			top.paidSlots++;
		} else {
			top.freeSlots++;
		}
		return "[유료 %d/%d · 무료 %d]".formatted(top.paidSlots, topGames, top.freeSlots);
	}

	/** 상점 순위를 받는다. 한 페이지라도 실패하면 마지막으로 기록된 순위(DB)를 쓴다. 차단이면 멈춘다. */
	private Ranking loadRanking() {
		Instant startedAt = clock.instant();
		List<StoreRank> ranks = fetchStoreRanking();
		if (ranks != null) {
			return new Ranking(ranks, true, startedAt);
		}
		if (Thread.currentThread().isInterrupted()) {
			return new Ranking(List.of(), false, null);   // 멈출 것이므로 마지막 순위를 읽지 않는다
		}
		List<StoreRank> last = gameRepository.findRanked().stream()
				.map(g -> new StoreRank(g.getStoreRank(), g.getSteamAppId()))   // 마지막 순위 번호를 줄 번호 대신 쓴다
				.toList();
		if (last.isEmpty()) {
			log.error("[collect] 마지막 순위도 없음. 오늘은 수집할 게임이 없다");
		}
		return new Ranking(last, false, null);
	}

	/**
	 * 상점 순위를 max-rank 번째 줄까지 모두 받는다. 같은 앱이 또 나오면 먼저 나온 줄만 남긴다.
	 * 줄이 요청한 개수보다 적은 페이지는 끝으로 보지 않고, 요청한 개수만큼 옮겨 다음 페이지를 이어 받는다.
	 * 끝은 응답의 전체 개수로만 안다. 전체 개수가 없으면 max-rank 까지 받고, 그 전에 줄이 없는 페이지가 오면 실패로 본다.
	 * 한 페이지라도 실패하면(줄이 없음, 앱 번호가 하나도 없음 포함) null 을 돌려준다(받은 페이지만으로 순위를 정하지 않는다).
	 * 차단이면 예외를 그대로 던진다.
	 */
	private List<StoreRank> fetchStoreRanking() {
		Map<Long, StoreRank> byAppId = new LinkedHashMap<>();
		int rows = 0;
		int withoutAppId = 0;
		for (int start = 0; start < maxRank; start += pageSize) {
			StoreRankPage page;
			try {
				page = topSellersParser.parse(steamClient.fetchTopSellers(start, pageSize), start);
				if (page.ranks().isEmpty()) {
					throw new SteamResponseException("앱 번호가 있는 줄이 없음 받은줄=" + page.rowCount());
				}
			} catch (SteamBlockedException e) {
				throw e;   // 차단이면 마지막 순위로 이어 가지 않고 멈춘다
			} catch (Exception e) {
				if (Thread.currentThread().isInterrupted()) {
					return null;   // 실패가 아니라 인터럽트다. "인터럽트로 중단" 한 줄은 부르는 쪽이 남긴다
				}
				log.warn("[collect] 상점 순위 {}위부터 받기 실패, 마지막 순위로 수집 (순위는 바꾸지 않음) 사유={}: {}",
						start + 1, e.getClass().getSimpleName(), e.getMessage());
				return null;
			}
			if (page.rowCount() < pageSize) {
				log.info("[collect] 상점 순위 짧은 페이지 시작={}위 받은줄={} 요청={}", start + 1, page.rowCount(), pageSize);
			}
			withoutAppId += page.rowCount() - page.ranks().size();
			for (StoreRank rank : page.ranks()) {
				if (rank.row() <= maxRank) {
					rows++;
					byAppId.putIfAbsent(rank.appId(), rank);
				}
			}
			if (page.totalCount() != null && start + pageSize >= page.totalCount()) {
				break;   // 전체 개수에 닿았다
			}
		}
		log.info("[collect] 순위 받기 완료 줄={} 중복={} 앱번호없음={}", rows, rows - byAppId.size(), withoutAppId);
		return List.copyOf(byAppId.values());
	}

	/** 실패하면 자리를 세고(무료로 알려진 게임이 아니면 유료 자리) 진행률을 붙여 로그를 남긴 뒤 null 을 돌려준다 */
	private GameCollectResult collectSafely(Game game, Counter counter, boolean knownFree, CollectTask task) {
		try {
			GameCollectResult result = task.run();
			CollectOutcome outcome = result.outcome();
			if (outcome == CollectOutcome.SKIPPED_NOT_GAME || outcome == CollectOutcome.SKIPPED_ADULT
					|| outcome == CollectOutcome.SKIPPED_FREE || outcome == CollectOutcome.SKIPPED_NO_PRICE) {
				counter.skipped++;
			} else {
				counter.succeeded++;
			}
			return result;
		} catch (AppNotAvailableException e) {
			// 한국 상점 미판매·삭제된 앱: 실패가 아니라 건너뜀. 순위를 기록하지 않는다
			counter.skipped++;
			log.info("[collect] 한국 상점에 없음, 건너뜀 appId={}", game.getSteamAppId());
			return GameCollectResult.of(CollectOutcome.NOT_AVAILABLE);
		} catch (SteamBlockedException e) {
			counter.failed++;
			throw e;
		} catch (SteamResponseException e) {
			counter.failed++;
			log.warn("[collect] {} 건너뜀 appId={} 사유=응답 형식 이상: {}", takeSlot(counter, !knownFree),
					game.getSteamAppId(), e.getMessage());
		} catch (Exception e) {
			if (Thread.currentThread().isInterrupted()) {
				return null;   // 실패가 아니라 인터럽트다(실패 수에 넣지 않음). "인터럽트로 중단" 한 줄은 반복문이 남긴다
			}
			counter.failed++;
			log.warn("[collect] {} 실패 appId={} 사유={}: {}", takeSlot(counter, !knownFree),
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
		GameCollectResult run();
	}

	private static final class Counter {
		int succeeded;
		int free;
		int noReviews;
		int pageCapped;
		final ReviewQualityStats quality = new ReviewQualityStats();
		int skipped;
		int failed;
		/** 순위 자리를 차지한 게임 수(실패 포함). 유료 자리가 top-games 개 차면 멈춘다 */
		int paidSlots;
		int freeSlots;
		/** 상점 순위로 수집했는지(false 면 마지막 순위로 대신함). 순위를 받기 전에 멈췄으면 true 로 둔다 */
		boolean rankingFromStore = true;
		/** 고른 게임이 너무 적어 순위를 바꾸지 않았으면 그 내용, 아니면 null */
		KeptRanking keptRanking;
	}

	/** 순위를 기록할 게임(gameId). NONE 이면 기록하지 않는다 */
	private record Slot(Long gameId) {
		static final Slot NONE = new Slot(null);
	}

	/**
	 * fromStore 가 false 면 상점 순위를 받지 못해 마지막으로 기록된 순위(DB)로 대신한 것이다(순위를 기록하지 않는다).
	 * rankedAt 은 상점 순위를 받기 시작한 시각이다(fromStore 가 false 면 null).
	 */
	private record Ranking(List<StoreRank> ranks, boolean fromStore, Instant rankedAt) {
	}

	/**
	 * 고른 게임이 너무 적어 순위를 바꾸지 않은 날의 수.
	 *
	 * @param selected 이번에 고른 게임 수
	 * @param previous 그대로 둔 마지막 순위의 게임 수
	 */
	public record KeptRanking(int selected, int previous) {
	}

	/**
	 * @param succeeded         순위 게임 정보·가격·리뷰 수집 성공(유료와 순위 안 무료)
	 * @param skipped           비게임·제외 콘텐츠 분류(성인)·순위 밖 무료·한국 가격 없음으로 판정되거나 한국 상점에 없어 건너뛴 앱
	 *                          (설정의 제외 앱은 세지 않는다)
	 * @param failed            순위 게임 수집 실패
	 * @param blocked           차단 응답이 계속돼 중간에 멈췄으면 true
	 * @param noReviews         성공한 순위 게임 중 도움이 됨 순 차례에 리뷰를 0건 받은 게임 수(다음 날 다시 시도)
	 * @param free              succeeded 중 무료 게임 수
	 * @param blockResponses    차단 응답(429·403 등)을 받은 횟수
	 * @param elapsed           수집 소요 시간
	 * @param rankingFromStore  상점 순위로 수집했으면 true, 받지 못해 마지막 순위(DB)로 대신했으면 false
	 * @param keptRanking       고른 게임이 너무 적어 순위를 바꾸지 않았으면 그 수, 아니면 비어 있다
	 * @param quality           받은 리뷰 수와 품질 기준 이유별 제외 수(완료 로그와 같은 값)
	 */
	public record Result(int succeeded, int skipped, int failed, boolean blocked, int noReviews,
			int free, int blockResponses, Duration elapsed, boolean rankingFromStore,
			Optional<KeptRanking> keptRanking, ReviewQualityStats quality) {
	}
}
