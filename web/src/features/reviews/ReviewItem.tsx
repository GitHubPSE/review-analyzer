import { ThumbsDown, ThumbsUp } from 'lucide-react'
import { useMemo, useRef, useState } from 'react'
import type { Review } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { reviewAspectMarks } from '@/features/aspects/aspects'
import { NEGATIVE_CHIP_CLASS, POSITIVE_CHIP_CLASS } from '@/features/aspects/aspectTone'
import { TITLE_BAR_HEIGHT } from '@/lib/titleBar'
import { cn } from '@/lib/utils'
import { formatCount, formatInstantDate, formatPlaytime } from '@/lib/format'
import { stripBBCode } from './bbcode'
import { truncateText } from './truncate'

/**
 * 리뷰 1건. 긴 리뷰는 앞 300자만 보여 주고 "더보기"로 원문 전체를 펼친다.
 * 본문 아래에 이 리뷰가 말한 분석 항목을 ▲ 긍정, ▼ 부정 칩으로 붙인다(없으면 그리지 않는다).
 * 작성자 정보는 저장하지 않으므로 출처를 "Steam 사용자"로 표시한다.
 */
export function ReviewItem({ review }: { review: Review }) {
  const [expanded, setExpanded] = useState(false)
  const articleRef = useRef<HTMLElement>(null)
  const text = useMemo(() => stripBBCode(review.content), [review.content])
  const preview = useMemo(() => truncateText(text), [text])
  const marks = reviewAspectMarks(review.aspects)
  const playtime = formatPlaytime(review.playtimeHours)

  function toggle() {
    if (expanded) {
      // 긴 리뷰를 다 읽고 접으면 리뷰 머리가 화면 위나 고정된 이름 띠 뒤로 사라지므로 다시 보이게 한다
      const top = articleRef.current?.getBoundingClientRect().top ?? 0
      if (top < TITLE_BAR_HEIGHT) articleRef.current?.scrollIntoView({ block: 'start' })
    }
    setExpanded(!expanded)
  }

  return (
    <article ref={articleRef} className="scroll-mt-4 space-y-2 py-4">
      <header className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
        <span
          className={cn(
            'inline-flex items-center gap-1 text-sm font-medium',
            review.positive ? 'text-sky-700' : 'text-red-700',
          )}
        >
          {review.positive ? <ThumbsUp className="size-4" aria-hidden /> : <ThumbsDown className="size-4" aria-hidden />}
          {review.positive ? '추천' : '비추천'}
        </span>
        <span>Steam 사용자</span>
        {playtime && <span>{playtime}</span>}
        <time dateTime={review.writtenAt}>{formatInstantDate(review.writtenAt)}</time>
        {review.votesUp > 0 && <span>도움이 됨 {formatCount(review.votesUp)}</span>}
      </header>
      <p className="text-sm leading-relaxed break-words whitespace-pre-line">
        {text ? (
          <>
            {expanded ? text : preview.text}
            {preview.truncated && !expanded && <span className="text-muted-foreground">… </span>}
            {preview.truncated && (
              <button
                type="button"
                onClick={toggle}
                aria-expanded={expanded}
                className="ml-1 font-medium text-foreground underline-offset-4 hover:underline focus-visible:underline focus-visible:outline-none"
              >
                {expanded ? '접기' : '더보기'}
              </button>
            )}
          </>
        ) : (
          <span className="text-muted-foreground">(내용 없음)</span>
        )}
      </p>
      {marks.length > 0 && (
        <ul className="flex flex-wrap gap-1" aria-label="이 리뷰가 말한 항목">
          {marks.map((mark) => (
            <li key={mark.key}>
              <Badge variant="secondary" className={mark.positive ? POSITIVE_CHIP_CLASS : NEGATIVE_CHIP_CLASS}>
                <span aria-hidden>{mark.positive ? '▲' : '▼'}</span>
                {mark.label}
                <span className="sr-only"> {mark.positive ? '긍정' : '부정'}</span>
              </Badge>
            </li>
          ))}
        </ul>
      )}
    </article>
  )
}
