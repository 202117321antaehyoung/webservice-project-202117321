// 내 교환: 받은 신청(수락·거절), 보낸 신청(취소), 시작 전·진행 중(시작 전이면 확정 취소), 지난 교환
// 상태(만료·끝남 포함)와 맛보기/전체 범위는 서버가 오늘 기준으로 계산해서 보내 준 값을 그대로 쓴다.
import {
  api, el, formatDate, hideError, param, redirectIfLoggedOut, requireUser, showError, todayKst, addDays, withPending,
} from './api.js';
import { emptyState, linkButton, personLine, showPageMessage } from './ui.js';

const main = document.getElementById('main');
await requireUser(document.getElementById('nav'));

const errorBox = el('div', 'form-error inline');
errorBox.setAttribute('role', 'alert');
errorBox.tabIndex = -1;
errorBox.hidden = true;

const sentId = Number(param('sent')); // 방금 신청한 교환 (신청 화면에서 넘어옴)
await load(sentId ? '교환을 신청했어요. 친구가 시작일 전까지 수락하면 두 사람의 도전이 함께 생겨요.' : null);

async function load(notice) {
  let result;
  try {
    result = await api('/api/me/swaps');
  } catch (error) {
    if (!redirectIfLoggedOut(error)) showPageMessage(main, '교환 목록을 불러오지 못했어요', error.message);
    return;
  }
  render(result.items, notice);
}

function render(swaps, notice) {
  main.replaceChildren();
  hideError(errorBox);
  const head = el('div', 'page-head');
  const text = el('div');
  text.append(el('h1', 'page-title', '내 교환'),
    el('p', 'page-sub', '친구와 서로의 루틴을 1·3·7일 동안 해 봐요. 루틴 기간과 같으면 전체 도전(완주·하트), 짧으면 맛보기(후기만)예요.'));
  head.append(text, linkButton('/swap-new.html', '맛봐 줄 사람 찾기', 'btn btn-small'));
  main.append(head);
  if (notice) main.append(el('p', 'notice notice-mint page-notice', notice));
  main.append(errorBox);

  if (swaps.length === 0) {
    main.append(emptyState('아직 교환이 없어요. 내 루틴을 친구에게 맛봐 달라고 해 보세요.',
      linkButton('/swap-new.html', '맛봐 줄 사람 찾기')));
    return;
  }

  const groups = [
    ['받은 신청', swaps.filter((s) => s.status === 'REQUESTED' && s.direction === 'RECEIVED')],
    ['보낸 신청', swaps.filter((s) => s.status === 'REQUESTED' && s.direction === 'SENT')],
    ['시작 전·진행 중', swaps.filter((s) => s.status === 'ACCEPTED')],
    ['지난 교환', swaps.filter((s) => !['REQUESTED', 'ACCEPTED'].includes(s.status))],
  ];
  for (const [title, items] of groups) {
    if (items.length === 0) continue;
    const section = el('section', 'section');
    section.append(el('h2', 'section-title', `${title} ${items.length}`));
    const list = el('div', 'trial-list');
    for (const swap of items) list.append(swapCard(swap));
    section.append(list);
    main.append(section);
  }
}

/** 교환 한 건 */
function swapCard(swap) {
  const card = el('article', 'swap-card');
  if (swap.id === sentId) card.classList.add('is-new');
  const endDate = addDays(swap.startDate, swap.durationDays - 1);

  const meta = el('p', 'card-meta');
  meta.append(el('span', 'category-tag', swap.categoryLabel), el('span', 'status-tag', swap.statusLabel),
    el('span', null, `${swap.durationDays}일 교환`), el('span', null, `${formatDate(swap.startDate)} ~ ${formatDate(endDate)}`));

  const who = el('p', 'swap-who');
  who.append(el('span', null, swap.direction === 'SENT' ? '받는 친구' : '신청한 친구'), personLine(swap.partner));

  // 두 줄: 내가 하는 쪽(친구의 루틴) / 친구가 하는 쪽(내 루틴)
  const sides = el('div', 'swap-sides');
  sides.append(
    side('내가 해 볼 루틴', swap.partnerRoutine, swap.myScope, swap.durationDays, swap.myTrial, true),
    side(`${swap.partner.nickname}님이 해 볼 내 루틴`, swap.myRoutine, swap.partnerScope, swap.durationDays, swap.partnerTrial, false),
  );

  card.append(meta, who, sides);
  const actions = actionsFor(swap);
  if (actions.length > 0) {
    const row = el('div', 'button-row');
    row.append(...actions);
    card.append(row);
  }
  const note = noteFor(swap);
  if (note) card.append(el('p', 'hint', note));
  return card;
}

/** 한쪽 루틴과 그 도전 상태 */
function side(caption, routine, scope, days, trial, mine) {
  const box = el('div', 'swap-side');
  box.append(el('p', 'swap-caption', caption));
  const title = el('p', 'swap-routine');
  const link = el('a', null, routine.title);
  link.href = `/routine.html?id=${routine.id}`;
  title.append(link);
  box.append(title);
  box.append(el('p', 'swap-scope', scope === 'TASTE'
    ? `맛보기 · ${routine.durationDays}일 중 앞 ${days}일 (후기만)`
    : `전체 ${routine.durationDays}일 (완주·하트 인정)`));
  if (trial) {
    const progress = el('p', 'swap-progress');
    progress.append(el('span', 'status-tag', trial.statusLabel),
      el('span', null, `달성률 ${trial.achievementRate}% · ${trial.doneDays}/${trial.workDays}일`));
    box.append(progress);
    // 내 도전만 열 수 있다 (상대 도전은 번호를 주지 않음: 체크 내용은 본인만 봄)
    if (mine && trial.id) box.append(linkButton(`/trial.html?id=${trial.id}`, '내 도전 열기', 'btn btn-small btn-secondary'));
  }
  return box;
}

/** 지금 할 수 있는 버튼. 누가 무엇을 할 수 있는지는 서버가 다시 검사한다 */
function actionsFor(swap) {
  const nickname = swap.partner.nickname;
  if (swap.status === 'REQUESTED' && swap.direction === 'RECEIVED') {
    return [
      actionButton('수락', 'btn btn-small', swap, 'accept',
        `교환을 수락했어요. ${formatDate(swap.startDate)}부터 내 도전에서 체크할 수 있어요.`,
        `${nickname}님의 교환 신청을 수락할까요?\n${formatDate(swap.startDate)}부터 두 사람의 도전이 함께 시작돼요. (동시 도전 1칸을 써요)`),
      actionButton('거절', 'btn btn-small btn-secondary', swap, 'reject', '교환 신청을 거절했어요.',
        `${nickname}님의 교환 신청을 거절할까요?`),
    ];
  }
  if (swap.status === 'REQUESTED' && swap.direction === 'SENT') {
    return [actionButton('신청 취소', 'btn btn-small btn-secondary', swap, 'cancel', '교환 신청을 취소했어요.',
      '보낸 교환 신청을 취소할까요?')];
  }
  if (swap.status === 'ACCEPTED' && swap.startDate > todayKst()) {
    return [actionButton('교환 취소', 'btn btn-small btn-quiet', swap, 'cancel', '교환을 취소했어요. 두 사람의 도전도 함께 취소됐어요.',
      `시작 전인 교환을 취소할까요?\n${nickname}님과 나의 도전이 함께 취소돼요.`)];
  }
  if (swap.status === 'ENDED' && swap.myScope === 'TASTE' && swap.myTrial?.status === 'COMPLETED') {
    // 맛보기가 마음에 들었으면 전체 도전으로 이어 가기 (design.md 12장: 맛본 뒤 전체 도전)
    return [linkButton(`/routine.html?id=${swap.partnerRoutine.id}`, '이 루틴 전체 따라 하기', 'btn btn-small')];
  }
  return [];
}

function noteFor(swap) {
  if (swap.status === 'REQUESTED' && swap.direction === 'SENT') {
    return `${formatDate(swap.startDate)} 전까지 친구가 수락하지 않으면 만료돼요.`;
  }
  if (swap.status === 'REQUESTED' && swap.direction === 'RECEIVED') {
    return `${formatDate(addDays(swap.startDate, -1))}까지 수락할 수 있어요.`;
  }
  if (swap.status === 'ACCEPTED' && swap.startDate <= todayKst()) {
    return '시작한 교환은 취소할 수 없어요. 그만두려면 내 도전에서 그만두기를 해 주세요.';
  }
  return null;
}

function actionButton(text, className, swap, action, doneText, confirmText) {
  const button = el('button', className, text);
  button.type = 'button';
  button.addEventListener('click', async () => {
    if (confirmText && !confirm(confirmText)) return;
    hideError(errorBox);
    main.querySelector('.page-notice')?.remove(); // 지난 동작의 성공 안내는 지운다
    try {
      await withPending(button, '처리 중…', () => api(`/api/swaps/${swap.id}/${action}`, { method: 'POST' }));
      await load(doneText);
    } catch (error) {
      if (redirectIfLoggedOut(error)) return;
      if (error.status === 409 || error.status === 404) await load(); // 이미 처리됐거나 만료됐으면 최신 상태로 다시 그린 뒤
      showError(errorBox, error.message); // 이유를 보여 준다
    }
  });
  return button;
}
