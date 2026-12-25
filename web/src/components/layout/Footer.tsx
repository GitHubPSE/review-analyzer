/**
 * 데이터 출처와 비제휴 문구. 모든 화면 하단에 둔다.
 * Steam 로고는 쓰지 않는다.
 */
export function Footer() {
  return (
    <footer className="border-t bg-background">
      <div className="mx-auto max-w-6xl space-y-1 px-4 pt-6 pb-20 text-xs lg:pb-6 text-muted-foreground">
        <p>게임 정보와 리뷰 데이터 출처: Steam. 리뷰는 Steam 사용자가 작성한 한국어 리뷰이며, 원문과 전체 리뷰는 Steam에서 볼 수 있습니다.</p>
        <p>이 사이트는 Valve Corporation과 제휴하지 않은 비상업 프로젝트입니다. Steam은 Valve Corporation의 상표입니다.</p>
      </div>
    </footer>
  )
}
