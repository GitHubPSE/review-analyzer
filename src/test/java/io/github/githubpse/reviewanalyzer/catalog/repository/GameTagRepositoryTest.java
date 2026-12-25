package io.github.githubpse.reviewanalyzer.catalog.repository;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 장르·카테고리 연결을 응답과 맞추는지(새로 넣기, 없어진 것 빼기, 이름 바꾸기, 비우기)와
 * 그대로인 연결·이름은 지웠다 넣지 않는지 검증한다.
 */
@RepositoryTest
@Import(GameTagRepository.class)
class GameTagRepositoryTest {

	@Autowired
	GameTagRepository gameTagRepository;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	JdbcClient jdbcClient;

	long gameId;

	@BeforeEach
	void setUp() {
		gameId = gameRepository.saveAndFlush(Game.register(998_001L)).getId();
	}

	@Test
	void 처음_저장하면_이름표와_연결이_생긴다() {
		gameTagRepository.replaceGenres(gameId, tags(1, "액션", 3, "RPG"));
		gameTagRepository.replaceCategories(gameId, tags(2, "싱글 플레이어"));

		assertThat(genreNames(gameId)).containsExactly("액션", "RPG");
		assertThat(categoryNames(gameId)).containsExactly("싱글 플레이어");
	}

	@Test
	void 다시_저장하면_없어진_연결은_빼고_새_연결은_넣고_그대로인_연결은_건드리지_않는다() {
		gameTagRepository.replaceGenres(gameId, tags(1, "액션", 3, "RPG"));
		String keptBefore = linkCtid(gameId, 1);
		String tagBefore = genreCtid(1);

		gameTagRepository.replaceGenres(gameId, tags(1, "액션", 25, "어드벤처"));

		assertThat(genreNames(gameId)).containsExactly("액션", "어드벤처");
		// 그대로인 연결·이름 행은 지웠다 넣지 않아 물리 위치(ctid)가 같다
		assertThat(linkCtid(gameId, 1)).isEqualTo(keptBefore);
		assertThat(genreCtid(1)).isEqualTo(tagBefore);
		// 아무 게임도 쓰지 않게 된 이름표는 남긴다
		assertThat(jdbcClient.sql("SELECT name FROM genre WHERE id = 3").query(String.class).single()).isEqualTo("RPG");
	}

	@Test
	void 이름이_바뀌어_오면_이름표를_새_이름으로_바꾼다() {
		long other = gameRepository.saveAndFlush(Game.register(998_002L)).getId();
		gameTagRepository.replaceGenres(other, tags(3, "RPG"));

		gameTagRepository.replaceGenres(gameId, tags(3, "롤플레잉"));

		assertThat(genreNames(gameId)).containsExactly("롤플레잉");
		assertThat(genreNames(other)).containsExactly("롤플레잉");   // 이름은 한 곳에만 있다
	}

	@Test
	void 비어_있으면_그_게임의_연결만_모두_뺀다() {
		long other = gameRepository.saveAndFlush(Game.register(998_003L)).getId();
		gameTagRepository.replaceCategories(other, tags(2, "싱글 플레이어"));
		gameTagRepository.replaceCategories(gameId, tags(2, "싱글 플레이어", 1, "멀티플레이어"));

		gameTagRepository.replaceCategories(gameId, Map.of());

		assertThat(categoryNames(gameId)).isEmpty();
		assertThat(categoryNames(other)).containsExactly("싱글 플레이어");
	}

	private static Map<Integer, String> tags(Object... idAndNames) {
		Map<Integer, String> result = new LinkedHashMap<>();
		for (int i = 0; i < idAndNames.length; i += 2) {
			result.put((Integer) idAndNames[i], (String) idAndNames[i + 1]);
		}
		return result;
	}

	private List<String> genreNames(long gameId) {
		return jdbcClient.sql("SELECT g.name FROM game_genre gg JOIN genre g ON g.id = gg.genre_id"
				+ " WHERE gg.game_id = ? ORDER BY g.id").param(gameId).query(String.class).list();
	}

	private List<String> categoryNames(long gameId) {
		return jdbcClient.sql("SELECT c.name FROM game_category gc JOIN category c ON c.id = gc.category_id"
				+ " WHERE gc.game_id = ? ORDER BY c.id").param(gameId).query(String.class).list();
	}

	private String linkCtid(long gameId, int genreId) {
		return jdbcClient.sql("SELECT ctid::text FROM game_genre WHERE game_id = ? AND genre_id = ?")
				.params(gameId, genreId).query(String.class).single();
	}

	private String genreCtid(int genreId) {
		return jdbcClient.sql("SELECT ctid::text FROM genre WHERE id = ?").param(genreId).query(String.class).single();
	}

	@Test
	void 여러_게임의_장르를_한_번에_Steam_장르_번호_순으로_읽는다() {
		long other = gameRepository.saveAndFlush(Game.register(998_002L)).getId();
		long none = gameRepository.saveAndFlush(Game.register(998_003L)).getId();
		gameTagRepository.replaceGenres(gameId, tags(3, "RPG", 1, "액션"));
		gameTagRepository.replaceGenres(other, tags(2, "전략"));

		Map<Long, List<String>> names = gameTagRepository.findGenreNames(List.of(gameId, other, none));

		assertThat(names.get(gameId)).containsExactly("액션", "RPG");
		assertThat(names.get(other)).containsExactly("전략");
		assertThat(names).doesNotContainKey(none);
		assertThat(gameTagRepository.findGenreNames(List.of())).isEmpty();
	}
}
