package io.github.githubpse.reviewanalyzer;

import org.springframework.boot.SpringApplication;

public class TestReviewAnalyzerApplication {

	public static void main(String[] args) {
		SpringApplication.from(ReviewAnalyzerApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
