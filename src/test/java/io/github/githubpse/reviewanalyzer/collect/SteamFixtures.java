package io.github.githubpse.reviewanalyzer.collect;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;

/** src/test/resources/steam/ 의 샘플 응답을 읽는다. */
public final class SteamFixtures {

	private SteamFixtures() {
	}

	public static String read(String fileName) {
		try {
			return new ClassPathResource("steam/" + fileName).getContentAsString(StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
