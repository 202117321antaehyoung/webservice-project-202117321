// 친구와 교환하기 = 친구 교환 신청: 내 공개 루틴 + 친구 + 친구의 같은 분야 루틴 + 교환 기간(1·3·7일) + 시작일
// 화면은 고르기 쉽게 거르기만 한다(같은 분야만 보여 주기, 짧은 기간 막기). 모든 규칙은 서버가 다시 검사하고,
// 어긋나면 서버 안내(message)를 그대로 보여 준다.
import {
  addDays, api, el, firstMondayFrom, formatDate, hideError, param, redirectIfLoggedOut, requireUser, showError, todayKst,
  withPending,
} from './api.js';
import { dailyText, emptyState, linkButton, periodText, showPageMessage } from './ui.js';

const DURATIONS = [1, 3, 7]; // 교환 기간 (서버 SwapRules.DURATIONS와 같은 값)

const main = document.getElementById('main');
await requireUser(document.getElementById('nav'));

let myRoutines;
let friends;
try {
  const [routines, friendList] = await Promise.all([api('/api/me/routines'), api('/api/friends')]);
  myRoutines = routines.filter((routine) => routine.status === 'PUBLIC'); // 공개 중인 루틴만 교환에 쓸 수 있음
  friends = friendList.items.map((relation) => relation.user);
} catch (error) {
  if (!redirectIfLoggedOut(error)) showPageMessage(main, '교환 신청 화면을 열지 못했어요', error.message);
  await new Promise(() => {});
}

main.replaceChildren();
const back = el('a', 'back-link', '← 내 교환');
back.href = '/swaps.html';
const head = el('div', 'page-head');
const headText = el('div');
headText.append(el('h1', 'page-title', '교환 신청'),
  el('p', 'page-sub', '같은 분야의 루틴끼리 며칠씩 바꿔 해 봐요.'));
head.append(headText);
main.append(back, head);

if (myRoutines.length === 0) {
  main.append(emptyState('공개 중인 내 루틴이 있어야 교환을 신청할 수 있어요.', linkButton('/my-routines.html', '내 루틴으로')));
} else if (friends.length === 0) {
  main.append(emptyState('친구에게만 신청할 수 있어요.', linkButton('/friends.html', '친구 추가')));
} else {
  main.append(swapForm());
}

function swapForm() {
  const errorBox = el('div', 'form-error inline');
  errorBox.setAttribute('role', 'alert');
  errorBox.tabIndex = -1;
  errorBox.hidden = true;

  const form = el('form', 'form swap-form');
  form.noValidate = true;

  // 1) 내 루틴
  const mySelect = select('swap-my-routine', myRoutines.map((r) => [r.id, `${r.title} (${r.categoryLabel} · ${periodText(r)})`]));
  const wanted = Number(param('routineId'));
  if (myRoutines.some((r) => r.id === wanted)) mySelect.value = String(wanted);
  const myField = field('swap-my-routine', '친구가 해 볼 내 루틴', mySelect, '공개 중인 내 루틴만 보여요.');

  // 2) 친구
  const friendSelect = select('swap-friend', friends.map((f) => [f.id, f.title ? `${f.nickname} (${f.title})` : f.nickname]));
  const wantedFriend = Number(param('friendId'));
  if (friends.some((f) => f.id === wantedFriend)) friendSelect.value = String(wantedFriend);
  const friendField = field('swap-friend', '교환할 친구', friendSelect);

  // 3) 친구의 루틴 (같은 분야의 공개 루틴만)
  const partnerBox = el('fieldset', 'choice-group');
  const partnerLegend = el('legend', null, '내가 해 볼 친구의 루틴');
  const partnerList = el('div', 'choice-list');
  const partnerHint = el('p', 'hint');
  partnerBox.append(partnerLegend, partnerList, partnerHint);

  // 4) 교환 기간
  const durationBox = el('fieldset', 'choice-group');
  const durationList = el('div', 'choice-list choice-row');
  const durationHint = el('p', 'hint', '짧은 루틴의 기간까지 고를 수 있어요.');
  durationBox.append(el('legend', null, '교환 기간'), durationList, durationHint);
  for (const days of DURATIONS) {
    durationList.append(choice('swap-duration', String(days), `${days}일`, days === 3));
  }

  // 5) 시작일: 내일 ~ 7일 후 (수락할 시간을 주기 위해 오늘은 안 됨. 서버 규칙)
  //    요일 루틴이 끼면 그 안의 월요일만 (1일차가 월요일이어야 해서) → applyDateRule()
  const today = todayKst();
  const tomorrow = addDays(today, 1);
  const dateInput = el('input');
  dateInput.type = 'date';
  dateInput.id = 'swap-start';
  dateInput.min = tomorrow;
  dateInput.max = addDays(today, 7);
  dateInput.value = tomorrow;
  const dateField = field('swap-start', '시작일', dateInput, '내일부터 7일 안에서 골라요.');
  const dateHint = dateField.querySelector('.hint');

  const preview = el('div', 'notice notice-mint swap-preview');
  preview.setAttribute('aria-live', 'polite');

  const submit = el('button', 'btn', '신청하기');
  submit.type = 'submit';
  form.append(myField, friendField, partnerBox, durationBox, dateField, preview, errorBox, submit);

  let partnerRoutines = []; // 고른 친구의 같은 분야 공개 루틴
  let loadSeq = 0; // 친구를 빠르게 바꿨을 때 늦게 온 응답이 덮어쓰지 않게

  const myRoutine = () => myRoutines.find((r) => r.id === Number(mySelect.value));
  const friend = () => friends.find((f) => f.id === Number(friendSelect.value));
  const partnerRoutine = () => {
    const checked = partnerList.querySelector('input:checked');
    return checked ? partnerRoutines.find((r) => r.id === Number(checked.value)) : null;
  };
  const duration = () => Number(durationList.querySelector('input:checked')?.value);

  /** 친구의 공개 루틴을 불러와 내 루틴과 같은 분야만 보여 준다 */
  async function loadPartnerRoutines() {
    const seq = ++loadSeq;
    partnerList.replaceChildren(el('p', 'muted', '불러오는 중…'));
    partnerHint.textContent = '';
    let result;
    try {
      result = await api(`/api/users/${friend().id}/routines`);
    } catch (error) {
      if (seq !== loadSeq) return;
      partnerList.replaceChildren();
      if (!redirectIfLoggedOut(error)) showError(errorBox, error.message);
      return;
    }
    if (seq !== loadSeq) return;
    showPartnerRoutines(result.routines);
  }

  let allPartnerRoutines = [];
  function showPartnerRoutines(routines) {
    allPartnerRoutines = routines;
    const mine = myRoutine();
    partnerRoutines = routines.filter((r) => r.category === mine.category);
    partnerList.replaceChildren();
    const hidden = routines.length - partnerRoutines.length;
    if (partnerRoutines.length === 0) {
      partnerList.append(el('p', 'muted', routines.length === 0
        ? `${friend().nickname}님은 아직 공개한 루틴이 없어요.`
        : `${friend().nickname}님에게 ${mine.categoryLabel} 분야의 공개 루틴이 없어요.`));
    }
    partnerRoutines.forEach((r, index) => {
      partnerList.append(choice('swap-partner-routine', String(r.id), `${r.title}`, index === 0,
        [r.categoryLabel, periodText(r), dailyText(r)].filter(Boolean).join(' · ')));
    });
    partnerHint.textContent = hidden > 0 ? `분야가 다른 루틴 ${hidden}개는 숨겼어요.` : '';
    update();
  }

  /** 요일 루틴이 끼면 월요일에만 시작할 수 있다 (서버도 다시 검사). 고른 날이 월요일이 아니면 가장 가까운 월요일로 */
  function applyDateRule(mine, theirs) {
    const weekly = mine.scheduleType === 'WEEK' || theirs?.scheduleType === 'WEEK';
    const min = weekly ? firstMondayFrom(tomorrow) : tomorrow;
    dateInput.min = min;
    dateInput.step = weekly ? '7' : '1'; // 월요일(min)부터 7일 간격 → 달력에서 월요일만 고를 수 있다
    if (weekly && dateInput.value !== min && dateInput.value !== addDays(min, 7)) dateInput.value = min;
    dateHint.textContent = weekly
      ? '요일 루틴이 있어 월요일에 시작해요. 시작일까지 수락이 없으면 만료돼요.'
      : '내일부터 7일 안에서 골라요. 시작일까지 수락이 없으면 만료돼요.';
  }

  /** 고를 수 없는 기간 막기 + 시작일 규칙 + 미리보기 문구 */
  function update() {
    const mine = myRoutine();
    const theirs = partnerRoutine();
    applyDateRule(mine, theirs);
    const limit = Math.min(mine.durationDays, theirs ? theirs.durationDays : Infinity);
    for (const input of durationList.querySelectorAll('input')) {
      input.disabled = Number(input.value) > limit;
    }
    // 고른 기간이 막혔으면 고를 수 있는 가장 긴 기간으로
    if (durationList.querySelector('input:checked')?.disabled) {
      const usable = [...durationList.querySelectorAll('input')].filter((input) => !input.disabled);
      if (usable.length > 0) usable[usable.length - 1].checked = true;
    }
    submit.disabled = !theirs;
    preview.replaceChildren();
    if (!theirs) {
      preview.hidden = true;
      return;
    }
    preview.hidden = false;
    const days = duration();
    const start = dateInput.value;
    // 범위 표시는 미리보기일 뿐이고, 실제 범위는 서버가 정해서 신청 결과에 담아 보낸다
    preview.append(
      el('p', null, `나는 ${friend().nickname}님의 "${theirs.title}" ${scopeText(theirs, days)}`),
      el('p', null, `${friend().nickname}님은 내 "${mine.title}" ${scopeText(mine, days)}`),
    );
    if (start) preview.append(el('p', 'hint', `${formatDate(start)} ~ ${formatDate(addDays(start, days - 1))}`));
  }

  mySelect.addEventListener('change', () => showPartnerRoutines(allPartnerRoutines));
  friendSelect.addEventListener('change', loadPartnerRoutines);
  partnerList.addEventListener('change', update);
  durationList.addEventListener('change', update);
  dateInput.addEventListener('change', update);

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    hideError(errorBox);
    const theirs = partnerRoutine();
    try {
      const swap = await withPending(submit, '신청하는 중…', () => api('/api/swaps', {
        method: 'POST',
        body: {
          partnerId: friend().id,
          myRoutineId: myRoutine().id,
          partnerRoutineId: theirs?.id ?? null,
          durationDays: duration() || null,
          startDate: dateInput.value || null,
        },
      }));
      location.href = `/swaps.html?sent=${swap.id}`;
    } catch (error) {
      if (!redirectIfLoggedOut(error)) showError(errorBox, error.message);
    }
  });

  loadPartnerRoutines();
  return form;
}

/** "앞 3일을 체험해요 (후기만)" 또는 "3일 전체를 해요 (완주·하트 인정)" */
function scopeText(routine, days) {
  return days === routine.durationDays
    ? `${days}일 전체를 해요`
    : `앞 ${days}일을 체험해요`;
}

function select(id, options) {
  const node = el('select');
  node.id = id;
  for (const [value, text] of options) {
    const option = el('option', null, text);
    option.value = String(value);
    node.append(option);
  }
  return node;
}

function field(id, labelText, control, hintText) {
  const box = el('div', 'field');
  const label = el('label', null, labelText);
  label.htmlFor = id;
  box.append(label, control);
  if (hintText) box.append(el('p', 'hint', hintText));
  return box;
}

/** 라디오 버튼 하나 (설명이 있으면 아래 작은 글씨로) */
function choice(name, value, text, checked, sub) {
  const label = el('label', 'choice');
  const input = el('input');
  input.type = 'radio';
  input.name = name;
  input.value = value;
  input.checked = checked;
  const body = el('span', 'choice-body');
  body.append(el('span', 'choice-title', text));
  if (sub) body.append(el('span', 'choice-sub', sub));
  label.append(input, body);
  return label;
}
