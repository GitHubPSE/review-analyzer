/** Metacritic 게임 점수 구간. 75 이상 호평, 50~74 보통, 49 이하 혹평(Metacritic 게임 기준) */
export type MetacriticTone = 'favorable' | 'mixed' | 'unfavorable'

export interface MetacriticBand {
  tone: MetacriticTone
  /** 화면 읽기·툴팁에 쓰는 구간 이름 */
  label: string
}

export function metacriticBand(score: number): MetacriticBand {
  if (score >= 75) return { tone: 'favorable', label: '호평' }
  if (score >= 50) return { tone: 'mixed', label: '보통' }
  return { tone: 'unfavorable', label: '혹평' }
}
