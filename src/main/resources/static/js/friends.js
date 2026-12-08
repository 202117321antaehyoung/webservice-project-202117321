// 친구: 닉네임으로 친구 요청, 받은 요청 수락·거절, 보낸 요청 취소, 친구 목록(교환 신청·친구 끊기)
// 누가 무엇을 할 수 있는지(받은 사람만 수락 등)는 서버가 검사한다. 화면은 서버 안내(message)를 그대로 보여 준다.
import {
  api, el, formatDate, hideError, redirectIfLoggedOut, requireUser, showError, withPending,
} from './api.js';
import { emptyState, linkButton, personLine, showPageMessage } from './ui.js';

const main = document.getElementById('main');
await requireUser(document.getElementById('nav'));

const errorBox = el('div', 'form-error inline');
errorBox.setAttribute('role', 'alert');
errorBox.tabIndex = -1;
errorBox.hidden = true;

await load();

/** 요청·친구 목록을 다시 불러와 화면 전체를 그린다 (수락·거절·취소·삭제 뒤에 부름) */
async function load(notice) {
  let requests;
  let friends;
  try {
    [requests, friends] = await Promise.all([api('/api/friends/requests'), api('/api/friends')]);
  } catch (error) {
    if (!redirectIfLoggedOut(error)) showPageMessage(main, '친구 목록을 불러오지 못했어요', error.message);
    return;
  }
  render(requests, friends.items, notice);
}

function render(requests, friends, notice) {
  main.replaceChildren();
  hideError(errorBox);
  const head = el('div', 'page-head');
  const text = el('div');
  text.append(el('h1', 'page-title', '친구'),
    el('p', 'page-sub', '친구끼리는 서로의 루틴을 며칠 맛봐 주는 교환을 할 수 있어요.'));
  head.append(text, linkButton('/swaps.html', '내 교환 보기', 'btn btn-small btn-secondary'));
  main.append(head);
  if (notice) main.append(el('p', 'notice notice-mint page-notice', notice));
  main.append(errorBox, requestForm());

  if (requests.received.length > 0) {
    main.append(listSection(`받은 요청 ${requests.received.length}`, requests.received.map(receivedRow)));
  }
  if (requests.sent.length > 0) {
    main.append(listSection(`보낸 요청 ${requests.sent.length}`, requests.sent.map(sentRow)));
  }
  main.append(friends.length > 0
    ? listSection(`친구 ${friends.length}`, friends.map(friendRow))
    : listSection('친구', [], emptyState('아직 친구가 없어요. 닉네임으로 친구 요청을 보내 보세요.')));
}

/** 닉네임으로 친구 요청 */
function requestForm() {
  const form = el('form', 'form friend-form');
  form.noValidate = true;
  const field = el('div', 'field');
  const label = el('label', null, '친구 요청 보내기');
  label.htmlFor = 'friend-nickname';
  const input = el('input');
  input.id = 'friend-nickname';
  input.name = 'nickname';
  input.autocomplete = 'off';
  input.maxLength = 12;
  input.placeholder = '닉네임 (대소문자 구분 없음)';
  field.append(label, input);
  const submit = el('button', 'btn', '요청 보내기');
  submit.type = 'submit';
  form.append(field, submit);
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    hideError(errorBox);
    main.querySelector('.page-notice')?.remove(); // 지난 동작의 성공 안내는 지운다
    try {
      const sent = await withPending(submit, '보내는 중…', () => api('/api/friends/requests', {
        method: 'POST', body: { nickname: input.value.trim() },
      }));
      await load(`${sent.user.nickname}님에게 친구 요청을 보냈어요. 상대가 수락하면 친구 목록에 보여요.`);
    } catch (error) {
      fail(error);
    }
  });
  return form;
}

function listSection(title, rows, empty) {
  const section = el('section', 'section');
  section.append(el('h2', 'section-title', title));
  if (empty) {
    section.append(empty);
  } else {
    const list = el('div', 'trial-list');
    list.append(...rows);
    section.append(list);
  }
  return section;
}

/** 한 줄: 왼쪽에 사람·설명, 오른쪽에 버튼들 */
function row(relation, description, buttons) {
  const item = el('article', 'trial-row');
  const left = el('div');
  const name = el('h3');
  name.append(personLine(relation.user));
  left.append(name, el('p', 'trial-today', description));
  const actions = el('div', 'button-row');
  actions.append(...buttons);
  item.append(left, actions);
  return item;
}

function receivedRow(relation) {
  return row(relation, `${formatDate(relation.requestedAt)}에 요청을 보냈어요`, [
    actionButton('수락', 'btn btn-small', `/api/friends/requests/${relation.id}/accept`, 'POST',
      `${relation.user.nickname}님과 친구가 됐어요.`),
    actionButton('거절', 'btn btn-small btn-secondary', `/api/friends/requests/${relation.id}/reject`, 'POST',
      `${relation.user.nickname}님의 요청을 거절했어요.`),
  ]);
}

function sentRow(relation) {
  return row(relation, `${formatDate(relation.requestedAt)}에 보냄 · 상대가 수락하기를 기다리는 중`, [
    actionButton('요청 취소', 'btn btn-small btn-secondary', `/api/friends/requests/${relation.id}/cancel`, 'POST',
      '친구 요청을 취소했어요.'),
  ]);
}

function friendRow(relation) {
  return row(relation, `${formatDate(relation.respondedAt)}부터 친구`, [
    linkButton(`/swap-new.html?friendId=${relation.user.id}`, '교환 신청', 'btn btn-small'),
    actionButton('친구 끊기', 'btn btn-small btn-quiet', `/api/friends/${relation.id}`, 'DELETE',
      `${relation.user.nickname}님과 친구를 끊었어요.`,
      `${relation.user.nickname}님과 친구를 끊을까요?\n이미 수락된 교환은 그대로 진행되고, 새 교환은 신청할 수 없어요.`),
  ]);
}

/** 누르면 요청을 보내고 목록을 다시 그리는 버튼. confirmText가 있으면 먼저 확인 */
function actionButton(text, className, path, method, doneText, confirmText) {
  const button = el('button', className, text);
  button.type = 'button';
  button.addEventListener('click', async () => {
    if (confirmText && !confirm(confirmText)) return;
    hideError(errorBox);
    main.querySelector('.page-notice')?.remove(); // 지난 동작의 성공 안내는 지운다
    try {
      await withPending(button, '처리 중…', () => api(path, { method }));
      await load(doneText);
    } catch (error) {
      if (redirectIfLoggedOut(error)) return;
      if (error.status === 409 || error.status === 404) await load(); // 이미 처리된 요청이면 최신 목록으로 다시 그린 뒤
      showError(errorBox, error.message); // 이유를 보여 준다
    }
  });
  return button;
}

/** 실패 이유(서버 message)를 맨 위 칸에 보여 준다 */
function fail(error) {
  if (!redirectIfLoggedOut(error)) showError(errorBox, error.message);
}
