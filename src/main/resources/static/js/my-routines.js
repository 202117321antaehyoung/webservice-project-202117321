// 내 루틴: 내가 만든 루틴 전체(공개·비공개·숨김), 새 루틴 만들기
import { api, el, redirectIfLoggedOut, requireUser } from './api.js';
import { emptyState, linkButton, routineCard, showPageMessage } from './ui.js';

const main = document.getElementById('main');
const user = await requireUser(document.getElementById('nav'));

let routines;
try {
  routines = await api('/api/me/routines');
} catch (error) {
  if (!redirectIfLoggedOut(error)) showPageMessage(main, '내 루틴을 불러오지 못했어요', error.message);
  await new Promise(() => {});
}

main.replaceChildren();
const head = el('div', 'page-head');
const text = el('div');
const profile = el('a', null, '다른 사람에게 보이는 내 루틴 화면');
profile.href = `/user.html?id=${user.id}`;
const sub = el('p', 'page-sub');
sub.append(document.createTextNode('저장하면 바로 공개돼요. 비공개로 바꾸면 목록에서 빠지고 나만 볼 수 있어요. 공개 루틴은 "맛봐 줄 사람 찾기"로 친구와 교환해 첫 후기를 받아 보세요. '), profile);
text.append(el('h1', 'page-title', '내 루틴'), sub);
head.append(text, linkButton('/routine-edit.html', '새 루틴 만들기', 'btn btn-small'));
main.append(head);

if (routines.length === 0) {
  main.append(emptyState('아직 만든 루틴이 없어요. 목표 하나를 정해 며칠 동안 할 일을 적어 보세요.',
    linkButton('/routine-edit.html', '루틴 만들기')));
} else {
  const grid = el('div', 'card-grid');
  for (const routine of routines) {
    const card = routineCard(routine, { showOwner: false, showStatus: true });
    // 교환은 여기서 시작한다 (design.md 13장 "교환 위치"). 공개 중인 루틴만 교환에 쓸 수 있음
    if (routine.status === 'PUBLIC') {
      card.append(linkButton(`/swap-new.html?routineId=${routine.id}`, '맛봐 줄 사람 찾기', 'btn btn-small btn-secondary card-action'));
    }
    grid.append(card);
  }
  main.append(grid);
}
