// 내 도전 목록: 진행 중 / 시작 전 / 끝난 도전, 동시 도전 n/10
import { api, el, formatDate, redirectIfLoggedOut, requireUser } from './api.js';
import { emptyState, linkButton, showPageMessage } from './ui.js';

const main = document.getElementById('main');
await requireUser(document.getElementById('nav'));

let mine;
try {
  mine = await api('/api/me/trials');
} catch (error) {
  if (!redirectIfLoggedOut(error)) showPageMessage(main, '도전 목록을 불러오지 못했어요', error.message);
  await new Promise(() => {});
}

main.replaceChildren();
const head = el('div', 'page-head');
const text = el('div');
text.append(el('h1', 'page-title', '내 도전'),
  el('p', 'page-sub', `동시 도전 ${mine.activeCount}/${mine.maxActive} · 시작 전 도전도 한 칸으로 세요.`));
head.append(text, linkButton('/', '루틴 둘러보기', 'btn btn-small btn-secondary'));
main.append(head);

if (mine.items.length === 0) {
  main.append(emptyState('아직 도전이 없어요. 루틴을 골라 따라 해 보세요.', linkButton('/', '루틴 둘러보기')));
} else {
  // 서버가 진행 중 → 시작 전 → 끝난 순서로 보내 준다. 같은 묶음끼리 제목을 붙인다
  const groups = [
    ['진행 중', mine.items.filter((t) => t.status === 'ACTIVE' && !t.upcoming)],
    ['시작 전', mine.items.filter((t) => t.status === 'ACTIVE' && t.upcoming)],
    ['끝난 도전', mine.items.filter((t) => t.status !== 'ACTIVE')],
  ];
  for (const [title, items] of groups) {
    if (items.length === 0) continue;
    const section = el('section', 'section');
    section.append(el('h2', 'section-title', `${title} ${items.length}`));
    const list = el('div', 'trial-list');
    for (const trial of items) list.append(trialRow(trial));
    section.append(list);
    main.append(section);
  }
}

/** 도전 한 줄: 루틴 제목, 오늘 일차 상태, 기간, 달성률 */
function trialRow(trial) {
  const row = el('article', 'trial-row');
  const left = el('div');
  const meta = el('p', 'card-meta');
  meta.append(el('span', 'category-tag', trial.categoryLabel),
    el('span', 'status-tag', trial.statusLabel),
    el('span', null, trial.mode === 'SWAP' ? `교환 · ${trial.scope === 'TASTE' ? '맛보기' : '전체'}` : '따라 하기'),
    el('span', null, `${formatDate(trial.startDate)} ~ ${formatDate(trial.endDate)}`));
  const title = el('h3');
  const link = el('a', null, trial.routineTitle);
  link.href = `/trial.html?id=${trial.id}`;
  title.append(link);
  left.append(meta, title, el('p', 'trial-today', todayText(trial)));

  const rate = el('div', 'trial-rate');
  rate.append(el('strong', null, `${trial.achievementRate}%`),
    el('span', null, `달성률 · ${trial.doneDays}/${trial.workDays}일`));
  row.append(left, rate);
  return row;
}

function todayText(trial) {
  if (trial.status !== 'ACTIVE') return `${formatDate(trial.endedAt)}에 끝났어요`;
  if (trial.upcoming) return `${formatDate(trial.startDate)}에 시작해요`;
  if (trial.todayRest) return `오늘 ${trial.todayDayNo}일차 · 쉬는 날`;
  return trial.todayDone
    ? `오늘 ${trial.todayDayNo}일차 · 완료 ✓`
    : `오늘 ${trial.todayDayNo}일차 · 아직 안 했어요`;
}
