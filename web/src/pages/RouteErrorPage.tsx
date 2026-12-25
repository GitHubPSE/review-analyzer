import { Link } from 'react-router'
import { Footer } from '@/components/layout/Footer'
import { Button } from '@/components/ui/button'

/** 렌더링 중 예상하지 못한 오류. 레이아웃 밖에서 보여 주므로 푸터 문구도 직접 넣는다 */
export function RouteErrorPage() {
  return (
    <div className="flex min-h-svh flex-col bg-page">
      <div className="flex flex-1 flex-col items-center justify-center gap-4 p-4 text-center">
        <p className="text-lg font-semibold">화면을 그리는 중 문제가 발생했습니다.</p>
        <Button variant="outline" asChild>
          <Link to="/" reloadDocument>
            처음으로
          </Link>
        </Button>
      </div>
      <Footer />
    </div>
  )
}
