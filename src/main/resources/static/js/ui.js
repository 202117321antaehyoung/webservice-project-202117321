// 여러 화면이 함께 쓰는 루틴·사람·통계 표시 도구
// 숫자는 모두 서버가 계산해서 보낸 값을 그대로 쓴다 (화면에서 다시 계산하지 않음 → 규칙이 서버 한 곳에만 있음)

import { el, titleBadge } from './api.js';

/** 분야 (서버 Category와 같은 값) */
export const CATEGORIES = [
  ['STUDY', '공부'],
  ['WORKOUT', '운동'],
  ['LIFESTYLE', '생활 습관'],
  ['MIND', '마음 관리'],
  ['DAILY', '하루 루틴'],
];

/** 루틴 공개 상태 이름 */
export const STATUS_LABELS = { PUBLIC: '공개', PRIVATE: '비공개', HIDDEN: '숨김(관리자)', DELETED: '삭제됨' };

/**
 * 사람 한 줄: 닉네임(그 사람의 루틴 화면으로 가는 링크) + 칭호 띠 + 검증된 작성자 표시
 * @param {{id: number, nickname: string, title?: string, verified?: boolean}} person
 */
export function personLine(person, { link = true } = {}) {
  const line = el('span', 'person');
  const name = link ? el('a', 'person-name', person.nickname) : el('span', 'person-name', person.nickname);
  if (link) name.href = `/user.html?id=${person.id}`;
  line.append(name);
  const badge = titleBadge(person.title);
  if (badge) line.append(badge);
  if (person.verified) {
    const mark = el('span', 'verified-author', '검증된 작성자');
    mark.title = '이 사람의 루틴들을 합쳐 끝난 도전 20건 이상, 완주율·달성률 모두 70% 이상';
    line.append(mark);
  }
  return line;
}

/**
 * 완주율·달성률 한 줄. 끝난 도전이 5건 미만이면 서버가 %를 보내지 않으므로(null) 건수만 보여 준다.
 * @param {{endedCount: number, completionRate?: number, achievementRate?: number}} stats
 */
export function ratesText(stats) {
  if (stats.completionRate != null) {
    return `완주율 ${stats.completionRate}% · 달성률 ${stats.achievementRate}%`;
  }
  if (stats.endedCount === 0) return '아직 끝난 도전이 없어요';
  return `끝난 도전 ${stats.endedCount}건 (5건부터 %로 보여요)`;
}

/** 일차별 달성률 한 줄: "71% (7명 중 5명)", 5명 미만이면 "4명 중 3명" */
export function dayStatText(stat) {
  if (!stat || stat.reached === 0) return '아직 이 일차를 맞은 사람이 없어요';
  if (stat.rate != null) return `${stat.rate}% (${stat.reached}명 중 ${stat.done}명)`;
  return `${stat.reached}명 중 ${stat.done}명 (5명부터 %로 보여요)`;
}

/** 검증된 루틴 표시 */
export function verifiedBadge() {
  const badge = el('span', 'verified-badge', '검증된 루틴');
  badge.title = '끝난 도전 10건 이상, 완주율·달성률 모두 70% 이상';
  return badge;
}

/**
 * 루틴 카드 (목록·내 루틴·사용자별 루틴)
 * @param routine 서버의 루틴 요약
 * @param {{showOwner?: boolean, showStatus?: boolean}} options
 */
export function routineCard(routine, { showOwner = true, showStatus = false } = {}) {
  const card = el('article', 'routine-card');
  const stats = routine.stats;

  const meta = el('p', 'card-meta');
  meta.append(el('span', 'category-tag', routine.categoryLabel),
    el('span', null, `${routine.durationDays}일`), el('span', null, `하루 ${routine.dailyMinutes}분`));
  if (showStatus && routine.status !== 'PUBLIC') {
    meta.append(el('span', 'status-tag', STATUS_LABELS[routine.status] ?? routine.status));
  }
  card.append(meta);

  // 제목 전체가 상세 화면 링크 (검증된 루틴이면 민트 형광펜)
  const heading = el('h3', 'card-title');
  const link = el('a', stats.verified ? 'is-verified' : null, routine.title);
  link.href = `/routine.html?id=${routine.id}`;
  heading.append(link);
  card.append(heading);
  if (stats.verified) card.append(verifiedBadge());

  card.append(el('p', 'card-goal', routine.goal));

  const numbers = el('p', 'card-numbers');
  numbers.append(el('span', 'heart-count', `♥ ${routine.heartCount}`));
  if (stats.weeklyHeartCount > 0) numbers.append(el('span', null, `이번 주 +${stats.weeklyHeartCount}`));
  numbers.append(el('span', null, `진행 중 ${stats.activeCount}명`));
  card.append(numbers);
  card.append(el('p', 'card-rates', ratesText(stats)));

  if (showOwner && routine.owner) {
    const owner = el('p', 'card-owner');
    owner.append(personLine(routine.owner));
    card.append(owner);
  }
  return card;
}

/** 빈 목록 안내 */
export function emptyState(message, action) {
  const box = el('div', 'empty-state');
  box.append(el('p', null, message));
  if (action) box.append(action);
  return box;
}

/** 링크 버튼 */
export function linkButton(href, text, className = 'btn') {
  const link = el('a', className, text);
  link.href = href;
  return link;
}

/** 화면 전체를 안내 문구로 바꾼다 (없는 루틴, 볼 권한 없음 등) */
export function showPageMessage(container, title, message) {
  container.replaceChildren();
  const box = el('section', 'page-message');
  box.append(el('h1', 'page-title', title), el('p', null, message), linkButton('/', '루틴 둘러보기로', 'btn btn-secondary'));
  container.append(box);
}
