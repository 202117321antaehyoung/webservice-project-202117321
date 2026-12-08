// 루틴 상세: 루틴 정보·통계, 일차별 할 일과 일차별 달성률(막대)·고비 일차, 따라 하기 시작, 작성자 메뉴, 후기 목록
import {
  addDays, api, el, formatDate, hideError, loginUrl, param, redirectIfLoggedOut, renderNav, showError, todayKst,
  withPending,
} from './api.js';
import { renderDayPage } from './planner.js';
import {
  dayStatText, emptyState, linkButton, personLine, ratesText, showPageMessage, STATUS_LABELS, verifiedBadge,
} from './ui.js';

const main = document.getElementById('main');
const routineId = Number(param('id'));
const user = await renderNav(document.getElementById('nav'));

if (!Number.isInteger(routineId) || routineId <= 0) {
  showPageMessage(main, '루틴을 찾을 수 없어요', '주소에 루틴 번호가 없습니다.');
} else {
  try {
    render(await api(`/api/routines/${routineId}`));
  } catch (error) {
    // 없는 루틴, 또는 볼 수 없는 비공개·숨김 루틴은 서버가 404로 알려 준다
    showPageMessage(main, '루틴을 볼 수 없어요', error.message);
  }
}

/** 상세 화면 전체를 그린다 (공개 전환 뒤에도 다시 부름) */
function render(routine) {
  document.title = `${routine.title} - 루틴 스왑`;
  main.replaceChildren();

  const back = el('a', 'back-link', '← 루틴 둘러보기');
  back.href = routine.mine ? '/my-routines.html' : '/';
  if (routine.mine) back.textContent = '← 내 루틴';
  main.append(back, renderHead(routine));

  if (routine.status === 'HIDDEN') {
    main.append(el('p', 'notice notice-peach', `관리자가 숨긴 루틴이에요. 사유: ${routine.hiddenReason ?? '없음'}`));
  } else if (routine.status === 'PRIVATE') {
    main.append(el('p', 'notice', '비공개 루틴이라 나만 볼 수 있어요. 공개하면 목록에 나오고 다른 사람이 따라 할 수 있어요.'));
  }

  // 위: 숫자 칸 | 따라 하기(또는 작성자 메뉴), 아래: 일차 띠와 플래너 쪽(화면 폭 전체), 후기
  const grid = el('div', 'detail-grid');
  grid.append(renderStats(routine), renderActions(routine));
  main.append(grid, renderDays(routine), renderReviews(routine));
}

function renderHead(routine) {
  const head = el('header', 'detail-head');
  const restDays = routine.restDays > 0 ? `쉬는 날 ${routine.restDays}일` : null;
  const meta = el('p', 'card-meta');
  meta.append(el('span', 'category-tag', routine.categoryLabel), el('span', null, `${routine.durationDays}일`),
    el('span', null, `하루 ${routine.dailyMinutes}분`));
  if (restDays) meta.append(el('span', null, restDays));
  if (routine.status !== 'PUBLIC') meta.append(el('span', 'status-tag', STATUS_LABELS[routine.status] ?? routine.status));

  const title = el('h1', 'detail-title');
  title.append(el('span', routine.stats.verified ? 'is-verified' : null, routine.title));
  head.append(meta, title);
  if (routine.stats.verified) head.append(verifiedBadge());
  head.append(el('p', 'detail-goal', routine.goal));
  if (routine.description) head.append(el('p', 'detail-desc', routine.description));

  const owner = el('p', 'card-meta');
  owner.append(el('span', null, '만든 사람'), personLine(routine.owner));
  head.append(owner);
  return head;
}

/** 숫자 칸 4개: 하트, 진행 중, 완주율, 달성률 */
function renderStats(routine) {
  const stats = routine.stats;
  const box = el('div', 'stat-grid');
  const shown = stats.completionRate != null;
  const cells = [
    ['하트', `♥ ${routine.heartCount}`, stats.weeklyHeartCount > 0 ? `이번 주 +${stats.weeklyHeartCount}` : '끝까지 해낸 사람만'],
    ['진행 중', `${stats.activeCount}명`, '예정 포함'],
    ['완주율', shown ? `${stats.completionRate}%` : '—', `끝난 도전 ${stats.endedCount}건 중 완주 ${stats.completedCount}건`],
    ['달성률', shown ? `${stats.achievementRate}%` : '—', shown ? '해낸 일차 ÷ 할 일이 있던 일차' : '5건부터 %로 보여요'],
  ];
  for (const [label, value, sub] of cells) {
    const cell = el('div', 'stat');
    cell.append(el('p', 'stat-label', label), el('p', 'stat-value', value), el('p', 'stat-sub', sub));
    box.append(cell);
  }
  box.setAttribute('aria-label', `하트 ${routine.heartCount}개, 진행 중 ${stats.activeCount}명, ${ratesText(stats)}`);
  return box;
}

/** 일차 띠(일차별 달성률 막대) + 고른 일차의 플래너 한 쪽 */
function renderDays(routine) {
  const section = el('section', 'section');
  section.setAttribute('aria-labelledby', 'days-title');
  const title = el('h2', 'section-title', '일차별 할 일과 달성률');
  title.id = 'days-title';
  section.append(title);

  const statByDay = new Map(routine.dayStats.map((stat) => [stat.dayNo, stat]));
  const hardest = routine.hardestDay?.dayNo ?? null;

  const guide = el('p', 'page-sub',
    '막대는 그 일차를 맞은 사람 중 해낸 비율이에요. 맞은 사람이 5명 이상인 일차부터 칠해져요.');
  const legend = el('p', 'strip-legend');
  const swatch = (color, text) => {
    const span = el('span');
    const box = el('span', 'legend-swatch');
    box.style.background = color;
    span.append(box, document.createTextNode(text));
    return span;
  };
  legend.append(swatch('var(--hl-yellow)', '해낸 비율'), swatch('var(--hl-peach)', '고비 일차(가장 낮은 일차)'));
  section.append(guide, legend);

  const strip = el('div', 'day-strip');
  strip.setAttribute('role', 'group');
  strip.setAttribute('aria-label', '일차 고르기');
  const view = el('div', 'day-view');
  const firstDay = Number(param('day')) || 1;

  const select = (dayNo) => {
    for (const cell of strip.children) cell.setAttribute('aria-pressed', String(Number(cell.dataset.day) === dayNo));
    const day = routine.days[dayNo - 1];
    const stat = statByDay.get(dayNo);
    const page = renderDayPage({ title: `${dayNo}일차`, rest: day.rest, items: day.items });

    const info = el('div', 'day-info');
    if (day.rest) {
      info.append(el('p', null, '쉬는 날이에요. 할 일이 없고, 달성률 계산에서도 빠져요.'));
    } else {
      const required = Math.floor((day.items.length * 7 + 9) / 10); // 70% 올림을 정수로 (서버와 같은 식)
      // 필요한 개수가 전체와 같으면 "N개 중 N개 이상" 대신 "모두"라고 쓴다
      const rule = required === day.items.length
        ? `할 일 ${required}개를 모두 체크하면 그날 완료예요.`
        : `할 일 ${day.items.length}개 중 ${required}개 이상 체크하면 그날 완료예요.`;
      info.append(el('p', null, rule));
      info.append(el('p', null, `이 일차를 해낸 사람: ${dayStatText(stat)}`));
      if (dayNo === hardest) info.append(el('p', 'hardest-note', '고비 일차! 해낸 비율이 가장 낮은 날'));
    }
    view.replaceChildren(page, info);
  };

  for (const day of routine.days) {
    const stat = statByDay.get(day.dayNo);
    const cell = el('button', 'day-cell');
    cell.type = 'button';
    cell.dataset.day = String(day.dayNo);
    const bar = el('span', 'day-bar');
    if (day.rest) {
      cell.classList.add('is-rest');
      cell.setAttribute('aria-label', `${day.dayNo}일차, 쉬는 날`);
      bar.append(el('span', 'rest-mark', '쉼'));
      bar.style.display = 'grid';
      bar.style.placeItems = 'center';
    } else {
      if (stat?.rate != null) {
        const fill = el('span', 'day-bar-fill');
        fill.style.height = `${stat.rate}%`;
        bar.append(fill);
      } else {
        cell.classList.add('is-few');
      }
      if (day.dayNo === hardest) cell.classList.add('is-hardest');
      cell.setAttribute('aria-label', `${day.dayNo}일차, ${dayStatText(stat)}${day.dayNo === hardest ? ', 고비 일차' : ''}`);
    }
    cell.append(bar, el('span', null, String(day.dayNo)));
    cell.addEventListener('click', () => select(day.dayNo));
    strip.append(cell);
  }
  section.append(strip, view);
  select(Math.min(Math.max(firstDay, 1), routine.days.length));
  return section;
}

/** 오른쪽 칸: 따라 하기 시작 / 작성자 메뉴 / 로그인 안내 */
function renderActions(routine) {
  const panel = el('aside', 'action-panel');
  const errorBox = el('div', 'form-error inline');
  errorBox.setAttribute('role', 'alert');
  errorBox.tabIndex = -1;
  errorBox.hidden = true;

  if (routine.mine) {
    panel.append(el('h2', null, '내 루틴'));
    panel.append(el('p', 'page-sub', '내 루틴은 따라 할 수 없어요. 도전 기록이 생기면 분야와 기간은 바꿀 수 없어요.'));
    panel.append(errorBox);
    const buttons = el('div', 'button-row');
    if (routine.status !== 'HIDDEN') {
      buttons.append(linkButton(`/routine-edit.html?id=${routine.id}`, '수정하기', 'btn btn-small'));
    }
    if (routine.status === 'PUBLIC' || routine.status === 'PRIVATE') {
      const next = routine.status === 'PUBLIC' ? 'PRIVATE' : 'PUBLIC';
      const toggle = el('button', 'btn btn-small btn-secondary', next === 'PUBLIC' ? '공개하기' : '비공개로 바꾸기');
      toggle.type = 'button';
      toggle.addEventListener('click', async () => {
        hideError(errorBox);
        try {
          const updated = await withPending(toggle, '바꾸는 중…', () => api(`/api/routines/${routine.id}/visibility`, {
            method: 'PATCH', body: { visibility: next },
          }));
          render(updated);
        } catch (error) {
          if (!redirectIfLoggedOut(error)) showError(errorBox, error.message);
        }
      });
      buttons.append(toggle);
    }
    const remove = el('button', 'btn btn-small btn-quiet', '삭제');
    remove.type = 'button';
    remove.addEventListener('click', async () => {
      if (!confirm('이 루틴을 삭제할까요?\n도전 기록이 있으면 기록은 남고 목록·상세에서만 사라져요. 지금 따라 하는 사람은 끝까지 할 수 있어요.')) return;
      hideError(errorBox);
      try {
        await withPending(remove, '삭제하는 중…', () => api(`/api/routines/${routine.id}`, { method: 'DELETE' }));
        location.href = '/my-routines.html';
      } catch (error) {
        if (!redirectIfLoggedOut(error)) showError(errorBox, error.message);
      }
    });
    buttons.append(remove);
    panel.append(buttons);
    return panel;
  }

  panel.append(el('h2', null, '따라 하기'));
  if (!user) {
    panel.append(el('p', 'page-sub', '로그인하면 이 루틴을 따라 할 수 있어요.'));
    panel.append(linkButton(loginUrl(), '로그인하고 따라 하기', 'btn btn-block'));
    return panel;
  }

  // 시작일: 오늘 ~ 7일 후 (한국 시간). 범위 밖 날짜를 직접 입력해도 서버가 거절하고 이유를 알려 준다
  const today = todayKst();
  const form = el('form', 'form');
  form.noValidate = true;
  const field = el('div', 'field');
  const label = el('label', null, '시작일');
  label.htmlFor = 'start-date';
  const input = el('input');
  input.type = 'date';
  input.id = 'start-date';
  input.min = today;
  input.max = addDays(today, 7);
  input.value = today;
  const hint = el('p', 'hint', `오늘부터 7일 안에서 골라요. 끝나는 날: ${formatDate(addDays(today, routine.durationDays - 1))}`);
  input.addEventListener('change', () => {
    if (input.value) hint.textContent = `오늘부터 7일 안에서 골라요. 끝나는 날: ${formatDate(addDays(input.value, routine.durationDays - 1))}`;
  });
  field.append(label, input, hint);
  const submit = el('button', 'btn btn-block', '따라 하기 시작');
  submit.type = 'submit';
  form.append(field, submit);
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    hideError(errorBox);
    try {
      const result = await withPending(submit, '시작하는 중…', () => api('/api/trials', {
        method: 'POST', body: { routineId: routine.id, startDate: input.value || null },
      }));
      location.href = `/trial.html?id=${result.trial.id}`;
    } catch (error) {
      if (!redirectIfLoggedOut(error)) showError(errorBox, error.message);
    }
  });
  panel.append(errorBox, form,
    el('p', 'hint', '동시에 도전은 10개까지, 같은 루틴은 한 번에 하나만 할 수 있어요. 하루 할 일의 70%를 체크하면 그날 완료예요.'));
  return panel;
}

/** 후기 목록 (20개씩 더 보기) */
function renderReviews(routine) {
  const section = el('section', 'section');
  section.setAttribute('aria-labelledby', 'reviews-title');
  const title = el('h2', 'section-title', '후기');
  title.id = 'reviews-title';
  const list = el('ul', 'review-list');
  const more = el('button', 'btn btn-secondary', '후기 더 보기');
  more.type = 'button';
  more.hidden = true;
  const moreRow = el('div', 'more-row');
  moreRow.append(more);
  const errorBox = el('div', 'form-error inline');
  errorBox.hidden = true;
  section.append(title, el('p', 'page-sub', '후기는 끝까지 간 도전에만 남길 수 있어요. 하트는 루틴 전체를 달성률 70% 이상으로 완주한 사람만 줄 수 있어요.'),
    errorBox, list, moreRow);

  let page = -1;
  const load = async () => {
    more.disabled = true;
    try {
      const result = await api(`/api/routines/${routine.id}/reviews?page=${page + 1}`);
      page = result.page;
      if (page === 0 && result.items.length === 0) {
        list.replaceWith(emptyState('아직 후기가 없어요. 끝까지 해낸 사람이 첫 후기를 남겨요.'));
      }
      for (const review of result.items) list.append(renderReview(review));
      more.hidden = !result.hasNext;
    } catch (error) {
      showError(errorBox, error.message);
    } finally {
      more.disabled = false;
    }
  };
  more.addEventListener('click', load);
  load();
  return section;
}

function renderReview(review) {
  const item = el('li', 'review');
  const meta = el('p', 'review-meta');
  meta.append(personLine(review.reviewer));
  if (review.hearted) meta.append(el('span', 'heart-mark', '♥ 하트'));
  if (review.taste) meta.append(el('span', 'taste-tag', `맛보기 ${review.tasteDays}일`));
  meta.append(el('span', 'muted', `달성률 ${review.achievementRate}%`), el('span', 'muted', formatDate(review.createdAt)));
  item.append(meta);
  if (review.comment) item.append(el('p', 'review-comment', review.comment));
  return item;
}
