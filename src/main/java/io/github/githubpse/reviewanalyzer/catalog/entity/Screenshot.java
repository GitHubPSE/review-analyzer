package io.github.githubpse.reviewanalyzer.catalog.entity;

/**
 * 게임 스크린샷 한 장. 그림 파일은 받지 않고 Steam 이미지 서버의 주소만 둔다.
 * game.screenshots(JSONB)에 이 필드 이름 그대로 저장되므로 이름을 바꾸면 저장된 값을 읽지 못한다.
 *
 * @param thumbnailUrl 작은 그림 주소
 * @param fullUrl      큰 그림 주소
 */
public record Screenshot(String thumbnailUrl, String fullUrl) {
}
