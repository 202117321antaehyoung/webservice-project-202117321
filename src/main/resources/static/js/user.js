// 사용자별 루틴: 닉네임·칭호·검증된 작성자, 작성자 기록(그 사람의 루틴을 합친 끝난 도전·완주율·달성률), 공개 루틴 목록
import { api, el, param, renderNav } from './api.js';
import { emptyState, personLine, ratesText, routineCard, showPageMessage } from './ui.js';

const main = document.getElementById('main');
const userId = Number(param('id'));
await renderNav(document.getElementById('nav'));

try {
  render(await api(`/api/users/${userId}/routines`));
} catch (error) {
  showPageMessage(main, '사용자를 찾을 수 없어요', error.message);
}

function render({ user, record, routines }) {
  document.title = `${user.nickname} - 루틴 스왑`;
  main.replaceChildren();

  const head = el('header', 'detail-head');
  const title = el('h1', 'detail-title');
  title.append(personLine(user, { link: false }));
  head.append(title);

  const recordLine = el('p', 'page-sub');
  recordLine.textContent = record.endedCount === 0
    ? '아직 이 사람의 루틴으로 끝난 도전이 없어요.'
    : `이 사람의 루틴들을 합친 기록: 끝난 도전 ${record.endedCount}건, 완주 ${record.completedCount}건 · ${ratesText(record)}`;
  head.append(recordLine);
  if (!record.verified) {
    head.append(el('p', 'hint', '루틴들을 합쳐 끝난 도전 20건 이상, 완주율·달성률 모두 70% 이상이면 검증된 작성자가 돼요.'));
  }
  main.append(head);

  const section = el('section', 'section');
  section.append(el('h2', 'section-title', `공개 루틴 ${routines.length}`));
  if (routines.length === 0) {
    section.append(emptyState('공개한 루틴이 없어요.'));
  } else {
    const grid = el('div', 'card-grid');
    for (const routine of routines) grid.append(routineCard(routine, { showOwner: false }));
    section.append(grid);
  }
  main.append(section);
}
