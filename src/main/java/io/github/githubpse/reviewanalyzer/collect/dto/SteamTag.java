package io.github.githubpse.reviewanalyzer.collect.dto;

/**
 * appdetails 의 장르(genres)·카테고리(categories) 한 개. id 는 Steam 이 주는 번호, name 은 받은 그대로(l=koreana 면 한국어).
 */
public record SteamTag(int id, String name) {
}
