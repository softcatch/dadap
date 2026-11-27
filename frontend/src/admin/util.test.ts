import { expect, it } from 'vitest'
import { stripCitations } from './util'

it('인용 번호 [1]·[12]를 빼고 앞뒤 공백을 정리한다', () => {
  expect(stripCitations('7일 이내 가능합니다[1]. 배송비는 6,000원입니다[12]. ')).toBe('7일 이내 가능합니다. 배송비는 6,000원입니다.')
})

it('숫자가 아닌 대괄호(마스킹 토큰)는 남긴다', () => {
  expect(stripCitations('[전화번호]로 연락드릴게요[3]')).toBe('[전화번호]로 연락드릴게요')
})
