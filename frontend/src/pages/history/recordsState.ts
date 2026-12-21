/** 기록 화면으로 갈 때 함께 넘기는 값. 들어온 곳에 따라 '← 홈'이나 '← 챌린지'를 보인다(사이드 메뉴로 들어오면 넘기지 않는다) */
export type RecordsState = { from?: 'home' | 'challenge' }
