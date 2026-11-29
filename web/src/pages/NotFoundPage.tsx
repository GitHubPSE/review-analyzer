import { Link } from 'react-router'
import { Button } from '@/components/ui/button'

export function NotFoundContent({ message = '페이지를 찾을 수 없습니다.' }: { message?: string }) {
  return (
    <div className="flex flex-col items-center gap-4 py-16 text-center">
      <title>찾을 수 없음 · Review Analyzer</title>
      <p className="text-4xl font-bold text-muted-foreground">404</p>
      <p>{message}</p>
      <Button variant="outline" asChild>
        <Link to="/">게임 목록으로</Link>
      </Button>
    </div>
  )
}

export function NotFoundPage() {
  return <NotFoundContent />
}
