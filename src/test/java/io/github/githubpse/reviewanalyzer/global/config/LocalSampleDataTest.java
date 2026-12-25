package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectConfidence;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectSummaryResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpec;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpecs;
import io.github.githubpse.reviewanalyzer.analysis.service.AspectSummaryQueryService;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameDetailResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameFeature;
import io.github.githubpse.reviewanalyzer.catalog.service.GameQueryService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 로컬 샘플 데이터 SQL 이 지금 스키마에서 오류 없이 들어가고, 화면 개발에 필요한 경우를 담고 있는지 확인한다.
 * 이 테스트만 샘플 위치를 더하므로 별도 컨텍스트(별도 DB 컨테이너)에서 돈다.
 */
@SpringBootTest(properties = {
		"steam.collect.enabled=false",
		"spring.flyway.locations=classpath:db/migration,classpath:db/local-sample"
})
@Import(TestcontainersConfiguration.class)
class LocalSampleDataTest {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	AspectSummaryQueryService aspectSummaryQueryService;

	@Autowired
	GameQueryService gameQueryService;

	/** 기본 프롬프트 버전을 올리고 샘플을 안 더하면 아래 테스트가 실패한다 */
	@Value("${analysis.prompt-version}")
	String promptVersion;

	@Test
	void 게임_5개가_빈칸_없는_순위로_들어간다() {
		assertThat(jdbc.queryForList("SELECT store_rank FROM game ORDER BY store_rank", Integer.class))
				.containsExactly(1, 2, 3, 4, 5);
	}

	@Test
	void 화면_개발에_필요한_경우를_담고_있다() {
		// 무한 스크롤 2페이지(한 페이지 20건)
		assertThat(koreanReviews(1245620)).isGreaterThan(20);
		// 한국어 리뷰가 없는 게임
		assertThat(koreanReviews(413150)).isZero();
		// 300자를 넘는 긴 리뷰, 스포일러
		assertThat(count("SELECT COUNT(*) FROM review WHERE length(content) > 300")).isPositive();
		assertThat(count("SELECT COUNT(*) FROM review WHERE content LIKE '%[spoiler]%'")).isPositive();
		// 무료 게임은 가격 이력이 없다
		assertThat(count("""
				SELECT COUNT(*) FROM game_price_history p JOIN game g ON g.id = p.game_id WHERE g.is_free
				""")).isZero();
		// 수집 중(정보 없음) 게임
		assertThat(count("SELECT COUNT(*) FROM game WHERE name IS NULL AND last_synced_at IS NULL")).isEqualTo(1);
		// 샘플 리뷰는 모두 박스 안이라 박스 기준 화면·집계에서도 보인다
		assertThat(count("SELECT COUNT(*) FROM review WHERE NOT in_box")).isZero();
		// 장르가 3개인 게임(목록은 2개만 보인다)과 장르가 없는 게임(수집 중)
		assertThat(count("SELECT COUNT(*) FROM game_genre gg JOIN game g ON g.id = gg.game_id WHERE g.steam_app_id = 413150"))
				.isEqualTo(3);
		assertThat(count("SELECT COUNT(*) FROM game_genre gg JOIN game g ON g.id = gg.game_id WHERE g.name IS NULL")).isZero();
		// 메타크리틱 세 구간(75 이상·50~74·49 이하)과 점수 없음
		assertThat(jdbc.queryForList("SELECT metacritic_score FROM game WHERE name IS NOT NULL ORDER BY store_rank", Integer.class))
				.containsExactly(94, 68, null, 45);
		// 할인 중인 최근 가격
		assertThat(count("SELECT COUNT(*) FROM game_price_history WHERE discount_percent > 0 AND collected_date = CURRENT_DATE"))
				.isPositive();
	}

	@Test
	void BG3_상세와_집계에서_새_필드를_볼_수_있다() {
		long bg3 = jdbc.queryForObject("SELECT id FROM game WHERE steam_app_id = 1086940", Long.class);
		AspectSummaryResponse summary = aspectSummaryQueryService.getSummary(bg3);
		GameDetailResponse detail = gameQueryService.getGame(bg3);

		// 후보가 3개씩이라 2개로 줄어드는 경우, 참고용(사운드 40건), 한·영 건수
		assertThat(summary.strengths()).containsExactly("gameplay", "story");
		assertThat(summary.weaknesses()).containsExactly("service", "value");
		assertThat(((RatingAspectStat) summary.aspects().get("sound")).confidence()).isEqualTo(AspectConfidence.REFERENCE);
		assertThat(summary.analyzedKoreanCount()).isEqualTo(10);
		assertThat(summary.analyzedEnglishCount()).isEqualTo(505);
		assertThat(detail.developers()).containsExactly("Larian Studios");
		assertThat(detail.features())
				.containsExactly(GameFeature.SINGLE_PLAYER, GameFeature.CO_OP, GameFeature.CONTROLLER);
	}

	@Test
	void 스크린샷이_5장_3장_없음_수집_전인_게임을_모두_볼_수_있다() {
		assertThat(jdbc.queryForList("""
				SELECT jsonb_array_length(screenshots) FROM game WHERE name IS NOT NULL ORDER BY store_rank
				""", Integer.class)).containsExactly(5, null, 3, 0);
		long elden = jdbc.queryForObject("SELECT id FROM game WHERE steam_app_id = 1245620", Long.class);
		assertThat(gameQueryService.getGame(elden).screenshots()).hasSize(5)
				.allSatisfy(s -> {
					assertThat(s.thumbnailUrl()).startsWith("https://shared.akamai.steamstatic.com/").contains(".600x338.");
					assertThat(s.fullUrl()).startsWith("https://shared.akamai.steamstatic.com/").contains(".1920x1080.");
				});
	}

	private long koreanReviews(long appId) {
		return jdbc.queryForObject("""
				SELECT COUNT(*) FROM review r JOIN game g ON g.id = r.game_id
				WHERE g.steam_app_id = ? AND r.language = 'koreana'
				""", Long.class, appId);
	}

	private long count(String sql) {
		return jdbc.queryForObject(sql, Long.class);
	}

	@Test
	void 항목_분석_샘플이_현재_프롬프트_버전으로_들어간다() {
		// 분석 있음(ELDEN RING, BG3, Stardew) / 분석 없음(CS2)
		assertThat(count("""
				SELECT COUNT(DISTINCT r.game_id) FROM review_analysis a JOIN review r ON r.id = a.review_id
				WHERE a.prompt_version = '%s'""".formatted(promptVersion))).isEqualTo(3);
		assertThat(count("""
				SELECT COUNT(*) FROM review_analysis a JOIN review r ON r.id = a.review_id JOIN game g ON g.id = r.game_id
				WHERE g.steam_app_id = 730""")).isZero();
		assertThat(count("SELECT COUNT(*) FROM review_aspect WHERE aspect = 'gameplay'")).isEqualTo(537 * 2);
	}

	@Test
	void 샘플의_버전별_항목은_그_버전_규격과_같다() {
		assertThat(sampleAspects("aspect-v4")).containsExactlyInAnyOrderElementsOf(keys(AnalysisSpecs.ASPECT_V4));
		assertThat(sampleAspects("aspect-v5")).containsExactlyInAnyOrderElementsOf(keys(AnalysisSpecs.ASPECT_V5));
	}

	@Test
	void BG3_샘플에서_등급_7단계와_리뷰_부족을_모두_볼_수_있다() {
		List<AspectLabel> labels = List.of("gameplay", "story", "graphics", "sound", "performance", "value", "service")
				.stream().map(this::bg3Label).toList();

		assertThat(labels).containsExactly(AspectLabel.values());
		assertThat(bg3Label("fun")).isNull();
	}

	private AspectLabel bg3Label(String aspect) {
		String sql = """
				SELECT COUNT(*) FROM review_aspect s JOIN review_analysis a ON a.id = s.analysis_id
				JOIN review r ON r.id = a.review_id JOIN game g ON g.id = r.game_id
				WHERE g.steam_app_id = 1086940 AND a.prompt_version = 'aspect-v5' AND s.aspect = ? AND s.value = ?
				""";
		int positive = jdbc.queryForObject(sql, Integer.class, aspect, "positive");
		int negative = jdbc.queryForObject(sql, Integer.class, aspect, "negative");
		return RatingAspectStat.of(Map.of("positive", positive, "negative", negative), 0, 515).label();
	}

	private List<String> sampleAspects(String version) {
		return jdbc.queryForList("""
				SELECT DISTINCT s.aspect FROM review_aspect s JOIN review_analysis a ON a.id = s.analysis_id
				WHERE a.prompt_version = ?
				""", String.class, version);
	}

	private static List<String> keys(AnalysisSpec spec) {
		return spec.aspects().stream().map(Aspect::key).toList();
	}
}
