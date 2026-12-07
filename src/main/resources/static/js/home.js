// 첫 화면: 예시 플래너 그림을 그리고, 로그인 상태에 따라 안내를 바꾼다
import { el, renderNav } from './api.js';
import { progressNote, renderPlannerPage, SAMPLE_ROUTINES } from './planner.js';

const illustration = document.getElementById('swap-illustration');
const back = renderPlannerPage(SAMPLE_ROUTINES.doyun, { showChecklist: false });
back.classList.add('is-back');
const front = renderPlannerPage(SAMPLE_ROUTINES.minji, { note: progressNote(SAMPLE_ROUTINES.minji.items) });
front.classList.add('is-front');
illustration.append(back, front);

const user = await renderNav(document.getElementById('nav'));
if (user) {
  document.getElementById('hero-actions').replaceChildren(
    el('p', 'hero-welcome', `${user.nickname}님, 반가워요. 루틴 올리기와 따라 살기는 곧 열려요.`),
  );
}
