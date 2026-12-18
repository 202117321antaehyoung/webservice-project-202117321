// 도전 화면: 오늘 일차 체크·완료, 일차 상태 띠(완료·놓침·오늘·예정·쉬는 날), 오늘 일차 전체 달성률, 그만두기, 후기·하트
// 체크·완료·후기는 모두 서버가 다시 검사한다 (오늘 일차만, 70% 이상, 끝까지 간 도전만 …). 화면은 서버 안내를 그대로 보여 준다.
import {
  api, el, formatDate, hideError, param, redirectIfLoggedOut, requireUser, showError, withPending,
} from './api.js';
import { renderDayPage } from './planner.js';
import { dayStatText, linkButton, modeText, showPageMessage } from './ui.js';

const main = document.getElementById('main');
const trialId = Number(param('id'));
await requireUser(document.getElementById('nav'));

let selectedDay = Number(param('day')) || null;
const errorBox = el('div', 'form-error inline');
errorBox.setAttribute('role', 'alert');
errorBox.tabIndex = -1;
errorBox.hidden = true;

await load();

/** 도전 상세를 다시 불러와 화면 전체를 그린다 (체크 말고 상태가 바뀌는 동작 뒤에 부름) */
async function load() {
  let detail;
  try {
    detail = await api(`/api/trials/${trialId}`);
  } catch (error) {
    if (!redirectIfLoggedOut(error)) showPageMessage(main, '도전을 볼 수 없어요', error.message);
    return;
  }
  render(detail);
}

/** 실패 이유(서버 message)를 보여 준다. box를 주면 그 버튼·폼 바로 옆 칸에, 아니면 맨 위 칸에 */
function fail(error, box = errorBox) {
  if (!redirectIfLoggedOut(error)) showError(box, error.message);
}

/** 버튼·폼 옆에 두는 안내 칸 (처음에는 숨김) */
function localErrorBox() {
  const box = el('div', 'form-error inline');
  box.setAttribute('role', 'alert');
  box.tabIndex = -1;
  box.hidden = true;
  return box;
}

function render({ trial, days, todayStat, review }) {
  document.title = `${trial.routineTitle} 도전 - 스위칭`;
  main.replaceChildren();
  hideError(errorBox);

  const back = el('a', 'back-link', '← 내 도전');
  back.href = '/my-trials.html';

  const head = el('header', 'detail-head');
  const meta = el('p', 'card-meta');
  meta.append(el('span', 'category-tag', trial.categoryLabel), el('span', 'status-tag', trial.statusLabel),
    el('span', null, modeText(trial)),
    el('span', null, `${formatDate(trial.startDate)} ~ ${formatDate(trial.endDate)}`));
  const title = el('h1', 'detail-title');
  const link = el('a', null, trial.routineTitle);
  link.href = `/routine.html?id=${trial.routineId}`;
  link.style.textDecoration = 'none';
  title.append(link);
  head.append(meta, title,
    el('p', null, `달성률 ${trial.achievementRate}% · ${trial.doneDays}/${trial.workDays}일 완료`));
  main.append(back, head, banner(trial, todayStat), errorBox);
  if (trial.mode === 'SWAP') main.append(swapNote(trial));

  const inProgress = trial.status === 'ACTIVE' && !trial.upcoming;
  if (!selectedDay || selectedDay > days.length) selectedDay = inProgress ? trial.todayDayNo : 1;
  main.append(renderDays(trial, days));
  main.append(renderReview(trial, review));
  if (trial.status === 'ACTIVE') main.append(renderQuit(trial));
}

/** 맨 위 한 줄: "오늘 12일차 · 나 ✓ · 전체 82% (50명 중 41명)" */
function banner(trial, todayStat) {
  const box = el('p', 'today-banner');
  const sep = () => el('span', 'sep', '·');
  if (trial.status === 'ACTIVE' && trial.upcoming) {
    box.append(el('strong', null, `${formatDate(trial.startDate)}에 시작해요`), sep(),
      el('span', null, '시작일부터 체크할 수 있어요'));
  } else if (trial.status === 'ACTIVE') {
    box.append(el('strong', null, `오늘 ${trial.todayDayNo}일차`), sep());
    if (trial.todayRest) {
      box.append(el('span', null, '쉬는 날이에요'));
    } else {
      // 내 루틴 하기는 공개 숫자에서 빠지므로(12-5) "전체"가 아니라 "스위칭한 사람들"의 숫자다
      box.append(el('span', null, trial.todayDone ? '나 ✓ 완료' : '나 아직'), sep(),
        el('span', null, `${trial.ownRoutine ? '스위칭한 사람들' : '전체'} ${dayStatText(todayStat)}`));
    }
  } else if (trial.status === 'COMPLETED') {
    box.append(el('strong', null, trial.scope === 'FULL' ? '완주했어요!' : '체험을 끝냈어요!'), sep(),
      el('span', null, `달성률 ${trial.achievementRate}%`));
  } else {
    box.append(el('strong', null, trial.statusLabel), sep(), el('span', null, `${formatDate(trial.endedAt)}에 끝났어요`));
  }
  return box;
}

/** 교환으로 생긴 도전 안내: 체험은 후기만(하트·완주율 제외), 끝나면 전체 도전으로 이어 가기 */
function swapNote(trial) {
  const box = el('div', 'notice notice-mint swap-note');
  const text = el('p');
  text.append(document.createTextNode(trial.scope === 'TASTE'
    ? `친구와 교환한 ${trial.durationDays}일 체험이에요. 끝나면 후기를 남겨 주세요. `
    : '친구와 교환한 도전이에요. 스위칭과 똑같이 인정돼요. '));
  const link = el('a', null, '교환 보기');
  link.href = '/swaps.html';
  text.append(link);
  box.append(text);
  if (trial.scope === 'TASTE' && trial.status === 'COMPLETED') {
    box.append(linkButton(`/routine.html?id=${trial.routineId}`, '이 루틴 전체로 스위칭', 'btn btn-small'));
  }
  return box;
}

/** 일차 상태 띠 + 고른 일차 쪽(오늘이면 체크 가능) */
function renderDays(trial, days) {
  const section = el('section', 'section');
  section.append(el('h2', 'section-title', '일차'));
  const legend = el('p', 'strip-legend');
  legend.append(el('span', null, '연두 = 완료'), el('span', null, '회색 = 놓침'), el('span', null, '굵은 테두리 = 오늘'),
    el('span', null, '점선 = 쉬는 날'));
  const strip = el('div', 'day-strip');
  strip.setAttribute('role', 'group');
  strip.setAttribute('aria-label', '일차 고르기');
  const view = el('div', 'day-view');

  const show = (dayNo) => {
    selectedDay = dayNo;
    for (const cell of strip.children) cell.setAttribute('aria-pressed', String(Number(cell.dataset.day) === dayNo));
    view.replaceChildren(...dayView(trial, days[dayNo - 1]));
  };

  for (const day of days) {
    const cell = el('button', 'day-cell');
    cell.type = 'button';
    cell.dataset.day = String(day.dayNo);
    cell.dataset.state = day.state;
    const short = { DONE: '✓', MISSED: '놓침', TODAY: '오늘', REST: '쉼', STOPPED: '–' }[day.state] ?? '';
    cell.append(el('span', 'state-box', short), el('span', null, String(day.dayNo)));
    cell.setAttribute('aria-label', `${day.dayNo}일차, ${day.stateLabel}`);
    cell.addEventListener('click', () => show(day.dayNo));
    strip.append(cell);
  }
  section.append(legend, strip, view);
  show(selectedDay);
  // 긴 도전이면 오늘 칸이 보이게 띠를 옮긴다
  requestAnimationFrame(() => strip.querySelector(`[data-day="${selectedDay}"]`)?.scrollIntoView({ block: 'nearest', inline: 'center' }));
  return section;
}

/** 일차 하나의 플래너 쪽과 옆 안내 */
function dayView(trial, day) {
  const info = el('div', 'day-info');
  const pageTitle = `${day.dayNo}일차 · ${formatDate(day.date)}`;

  if (day.state === 'REST') {
    info.append(el('p', null, '쉬는 날이에요.'));
    return [renderDayPage({ title: pageTitle, rest: true, items: [] }), info];
  }

  const isToday = day.state === 'TODAY' && trial.status === 'ACTIVE';
  if (!isToday) {
    const notes = {
      DONE: '완료한 일차예요.',
      MISSED: '놓친 일차예요. 지난 일차는 바꿀 수 없어요.',
      UPCOMING: `${formatDate(day.date)}에 할 일이에요.`,
      STOPPED: '그만둔 뒤의 일차예요.',
    };
    info.append(el('p', null, notes[day.state] ?? day.stateLabel),
      el('p', 'hint', `체크 ${day.checkedCount}/${day.totalCount}개`));
    return [renderDayPage({ title: pageTitle, items: day.items }), info];
  }

  // 오늘 일차: 체크할 때마다 서버에 저장하고, 서버가 돌려준 개수로 안내와 완료 버튼을 바꾼다
  const progress = el('p', 'planner-note');
  const dayError = localErrorBox();
  const completeButton = el('button', 'btn', '오늘 완료');
  completeButton.type = 'button';
  const updateProgress = (checked, total, required) => {
    const remaining = required - checked;
    progress.textContent = remaining > 0
      ? `${checked}/${total} 체크 · ${remaining}개 더 하면 완료`
      : `${checked}/${total} 체크 · 이제 완료할 수 있어요`;
    completeButton.disabled = remaining > 0;
  };

  const page = renderDayPage({ title: pageTitle, items: day.items }, {
    onToggle: async (item, checked, input) => {
      hideError(dayError);
      input.disabled = true;
      try {
        const result = await api(`/api/trials/${trial.id}/items/${item.id}`, { method: 'PATCH', body: { checked } });
        item.checked = result.checked;
        updateProgress(result.checkedCount, result.totalCount, result.requiredCount);
      } catch (error) {
        // 서버가 거절하면(예: 자정이 지나 오늘 일차가 바뀜) 체크를 되돌리고 이유를 보여 준다
        input.checked = !checked;
        input.closest('.checklist-item')?.classList.toggle('is-checked', input.checked);
        fail(error, dayError);
      } finally {
        input.disabled = false;
      }
    },
  });
  updateProgress(day.checkedCount, day.totalCount, day.requiredCount);

  completeButton.addEventListener('click', async () => {
    hideError(dayError);
    try {
      await withPending(completeButton, '완료하는 중…', () => api(`/api/trials/${trial.id}/days/${day.dayNo}/complete`, {
        method: 'POST',
      }));
      await load();
    } catch (error) {
      fail(error, dayError);
    }
  });

  info.append(dayError, progress, completeButton,
    el('p', 'hint', `${day.requiredCount}개 이상 체크하면 완료할 수 있어요. 오늘이 지나면 놓친 날이 돼요.`));
  return [page, info];
}

/** 후기·하트: 끝까지 간 도전이면 쓰기, 이미 썼으면 내 후기 */
function renderReview(trial, review) {
  const section = el('section', 'section');
  if (trial.ownRoutine) {
    // 내 루틴 하기 (12-5): 내 루틴에는 후기·하트를 남기지 않는다 (서버도 403). 대신 해 보고 루틴을 다듬도록 안내
    section.append(el('h2', 'section-title', '루틴 다듬기'),
      el('p', 'page-sub', '해 보니 고칠 곳이 있었나요? '
        + '고쳐도 지금 도전은 그대로예요.'),
      linkButton(`/routine-edit.html?id=${trial.routineId}`, '루틴 고치기', 'btn btn-small btn-secondary'));
    return section;
  }
  section.append(el('h2', 'section-title', '후기'));

  if (review.written) {
    const mine = el('div', 'review');
    mine.style.border = '1px solid var(--rule)';
    const meta = el('p', 'review-meta');
    meta.append(el('strong', null, '내 후기'));
    if (review.written.hearted) meta.append(el('span', 'heart-mark', '♥ 하트를 줬어요'));
    meta.append(el('span', 'muted', formatDate(review.written.createdAt)));
    mine.append(meta);
    if (review.written.comment) mine.append(el('p', 'review-comment', review.written.comment));
    section.append(mine, linkButton(`/routine.html?id=${trial.routineId}#reviews-title`, '다른 후기 보기', 'btn btn-small btn-quiet'));
    return section;
  }

  if (!review.canWrite) {
    const why = trial.status === 'ACTIVE'
      ? `${formatDate(trial.endDate)}까지 가면 후기를 남길 수 있어요.`
      : '끝까지 간 도전에만 후기를 남길 수 있어요.';
    section.append(el('p', 'page-sub', why));
    return section;
  }

  const form = el('form', 'form action-panel');
  form.noValidate = true;
  form.append(el('p', null, '끝까지 해냈어요! 한 줄 평을 남겨 주세요.'));

  const heartLabel = el('label', 'check-field');
  const heart = el('input');
  heart.type = 'checkbox';
  heart.name = 'hearted';
  heart.disabled = !review.canHeart;
  heartLabel.append(heart, document.createTextNode('♥ 하트 주기'));
  form.append(heartLabel);
  if (!review.canHeart && review.heartGuide) form.append(el('p', 'notice notice-peach', review.heartGuide));

  const field = el('div', 'field');
  const label = el('label', null, '한 줄 평 (선택)');
  label.htmlFor = 'comment';
  const comment = el('textarea');
  comment.id = 'comment';
  comment.maxLength = 200;
  comment.rows = 3;
  const count = el('p', 'char-count', '0/200');
  comment.addEventListener('input', () => { count.textContent = `${comment.value.length}/200`; });
  field.append(label, comment, count);
  const submit = el('button', 'btn', '후기 남기기');
  submit.type = 'submit';
  const reviewError = localErrorBox();
  form.append(field, reviewError, submit);

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    hideError(reviewError);
    try {
      await withPending(submit, '남기는 중…', () => api(`/api/trials/${trial.id}/review`, {
        method: 'POST', body: { hearted: heart.checked, comment: comment.value },
      }));
      await load();
    } catch (error) {
      fail(error, reviewError);
    }
  });
  section.append(form);
  return section;
}

/** 그만두기: 시작 전이면 취소, 시작 후면 중도 포기 */
function renderQuit(trial) {
  const section = el('section', 'section');
  const quitError = localErrorBox();
  const button = el('button', 'btn btn-small btn-quiet', trial.upcoming ? '도전 취소' : '그만두기');
  button.type = 'button';
  button.addEventListener('click', async () => {
    const message = trial.upcoming
      ? '시작 전이라 기록 없이 취소돼요. 취소할까요?'
      : '그만두면 중도 포기로 기록되고, 남은 일차는 못 한 날이 돼요. 그만둘까요?';
    if (!confirm(message)) return;
    hideError(quitError);
    try {
      await withPending(button, '처리하는 중…', () => api(`/api/trials/${trial.id}/quit`, { method: 'POST' }));
      await load();
    } catch (error) {
      fail(error, quitError);
    }
  });
  section.append(quitError, button);
  return section;
}
