package io.github.githubpse.reviewanalyzer.collect.dto;

/** 가격은 Steam 원본 단위(KRW x 100) 그대로. */
public record PriceInfo(String currency, long initialPrice, long finalPrice, int discountPercent) {
}
