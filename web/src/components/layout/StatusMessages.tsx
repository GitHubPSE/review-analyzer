import { AlertCircle } from 'lucide-react'
import { ApiError } from '@/api/client'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'

/** 조회 실패 안내. 네트워크 오류와 서버 오류를 구분해 보여 주고 다시 시도할 수 있게 한다 */
export function ErrorMessage({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const message =
    error instanceof ApiError
      ? error.status === 0
        ? '서버에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요.'
        : error.message
      : '알 수 없는 오류가 발생했습니다.'

  return (
    <Alert variant="destructive">
      <AlertCircle />
      <AlertTitle>데이터를 불러오지 못했습니다</AlertTitle>
      <AlertDescription>
        <p>{message}</p>
        {onRetry && (
          <Button variant="outline" size="sm" className="mt-2" onClick={onRetry}>
            다시 시도
          </Button>
        )}
      </AlertDescription>
    </Alert>
  )
}
