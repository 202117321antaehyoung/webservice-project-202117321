// 첫 화면 = 루틴 목록: 정렬(이번 주 인기·누적 인기·새 루틴) + 거르기(분야·기간·하루 시간·검증된 루틴만) + 20개씩 더 보기
import { api, el, hideError, renderNav, showError } from './api.js';
import { progressNote, renderPlannerPage, SAMPLE_ROUTINES } from './planner.js';
import { CATEGORIES, emptyState, linkButton, routineCard } from './ui.js';

const grid = document.getElementById('routine-grid');
const moreButton = document.getElementById('more');
const errorBox = document.getElementById('list-error');
const filters = document.getElementById('filters');
const categorySelect = document.getElementById('f-category');
for (const [value, label] of CATEGORIES) {
  const option = el('option', null, label);
  option.value = value;
  categorySelect.append(option);
}

// 정렬·거르기 상태는 주소(?sort=weekly&category=STUDY…)에 둔다 → 새로고침·뒤로 가기 해도 그대로
const query = new URLSearchParams(location.search);
const state = {
  sort: ['weekly', 'total', 'new'].includes(query.get('sort')) ? query.get('sort') : 'weekly',
  category: query.get('category') ?? '',
  days: query.get('days') ?? '',
  maxMinutes: query.get('maxMinutes') ?? '',
  verified: query.get('verified') === 'true',
  page: 0,
};
filters.category.value = state.category;
filters.days.value = state.days;
filters.maxMinutes.value = state.maxMinutes;
filters.verified.checked = state.verified;

/** 화면 상태 → 서버 주소 (/api/routines?sort=…&minDays=…) */
function apiPath(page) {
  const params = new URLSearchParams({ sort: state.sort, page: String(page) });
  if (state.category) params.set('category', state.category);
  if (state.days) {
    const [min, max] = state.days.split('-');
    if (min) params.set('minDays', min);
    if (max) params.set('maxDays', max);
  }
  if (state.maxMinutes) params.set('maxMinutes', state.maxMinutes);
  if (state.verified) params.set('verified', 'true');
  return `/api/routines?${params}`;
}

function syncAddress() {
  const params = new URLSearchParams({ sort: state.sort });
  if (state.category) params.set('category', state.category);
  if (state.days) params.set('days', state.days);
  if (state.maxMinutes) params.set('maxMinutes', state.maxMinutes);
  if (state.verified) params.set('verified', 'true');
  history.replaceState(null, '', `/?${params}`);
}

function markTabs() {
  for (const tab of document.querySelectorAll('.tab')) {
    tab.setAttribute('aria-pressed', String(tab.dataset.sort === state.sort));
  }
}

let loading = 0; // 빠르게 탭을 바꾸면 늦게 온 옛 응답이 새 목록을 덮지 않게 요청 번호를 센다

/** 목록을 처음부터(page 0) 또는 다음 쪽을 이어서 불러온다 */
async function load({ append = false } = {}) {
  const requestNo = ++loading;
  const page = append ? state.page + 1 : 0;
  hideError(errorBox);
  moreButton.disabled = true;
  try {
    const result = await api(apiPath(page));
    if (requestNo !== loading) return;
    state.page = result.page;
    if (!append) grid.replaceChildren();
    for (const routine of result.items) grid.append(routineCard(routine));
    if (!append && result.items.length === 0) {
      grid.append(emptyState(
        state.verified || state.category || state.days || state.maxMinutes
          ? '조건에 맞는 루틴이 없어요.'
          : '아직 공개된 루틴이 없어요.',
        linkButton('/routine-edit.html', '루틴 만들기', 'btn btn-secondary'),
      ));
    }
    moreButton.hidden = !result.hasNext;
  } catch (error) {
    if (requestNo === loading) showError(errorBox, error.message);
  } finally {
    moreButton.disabled = false;
  }
}

for (const tab of document.querySelectorAll('.tab')) {
  tab.addEventListener('click', () => {
    state.sort = tab.dataset.sort;
    markTabs();
    syncAddress();
    load();
  });
}

filters.addEventListener('change', () => {
  state.category = filters.category.value;
  state.days = filters.days.value;
  state.maxMinutes = filters.maxMinutes.value;
  state.verified = filters.verified.checked;
  syncAddress();
  load();
});
filters.addEventListener('submit', (event) => event.preventDefault());
moreButton.addEventListener('click', () => load({ append: true }));

markTabs();
load();

// 위쪽: 로그인 안 했으면 서비스 소개, 했으면 내 도전 바로 가기
const user = await renderNav(document.getElementById('nav'));
if (user) {
  const welcome = document.getElementById('welcome');
  const text = el('p');
  text.append(el('strong', null, `${user.nickname}님`), document.createTextNode(', 오늘 할 일을 확인해 보세요.'));
  const actions = el('div', 'welcome-actions');
  actions.append(linkButton('/my-trials.html', '오늘 할 일', 'btn btn-small btn-switch'),
    linkButton('/routine-edit.html', '루틴 만들기', 'btn btn-small btn-ghost'));
  welcome.append(text, actions);
  welcome.hidden = false;
  try {
    const mine = await api('/api/me/trials');
    const todo = mine.items.filter((t) => t.todayDayNo != null && !t.todayDone && !t.todayRest).length;
    text.replaceChildren(el('strong', null, `${user.nickname}님`), document.createTextNode(
      todo > 0 ? `, 오늘 남은 도전 ${todo}개 · 동시 도전 ${mine.activeCount}/${mine.maxActive}`
        : `, 오늘 남은 할 일이 없어요 · 동시 도전 ${mine.activeCount}/${mine.maxActive}`,
    ));
  } catch {
    // 바로 가기 문구만 못 바꾼 것이므로 그대로 둔다
  }
} else {
  renderSwitchDemo(document.getElementById('intro-planner'));
  document.getElementById('intro').hidden = false;
  document.getElementById('how').hidden = false;
}

/**
 * 첫 화면 스위치 체험 (12-7): 스위치를 누르면 "내 하루" ↔ "민지의 하루"(잘 해낸 사람의 하루)가 바뀐다.
 * 처음에는 꺼진 쪽(내 하루, 회색)을 보여 주고 1.2초 뒤 한 번 저절로 켜서 무엇을 하는 서비스인지 보여 준다.
 * "동작 줄이기" 설정이면 저절로 켜지 않고 처음부터 켜진 채로 보여 준다.
 */
function renderSwitchDemo(box) {
  const button = el('button', 'big-switch');
  button.type = 'button';
  button.setAttribute('role', 'switch');
  button.setAttribute('aria-label', '예시: 내 하루를 민지의 하루로 바꾸기');
  const track = el('span', 'big-switch-track');
  track.append(el('span', 'big-switch-knob'));
  button.append(el('span', 'big-switch-label is-mine', '내 하루'), track, el('span', 'big-switch-label is-theirs', '민지의 하루'));

  const page = el('div', 'switch-demo-page');
  page.setAttribute('aria-hidden', 'true'); // 예시 그림이라 화면 읽기에서는 뺀다

  const show = (on) => {
    button.setAttribute('aria-checked', String(on));
    page.classList.toggle('is-off', !on); // 꺼진 쪽은 회색, 켜면 색이 들어온다
    const sample = on ? SAMPLE_ROUTINES.toeic : SAMPLE_ROUTINES.myDay;
    page.replaceChildren(renderPlannerPage(sample, { note: on ? progressNote(sample.items) : '이대로면 오늘도 그냥 지나가요' }));
  };

  let touched = false; // 사람이 먼저 눌렀으면 저절로 켜지 않는다
  button.addEventListener('click', () => {
    touched = true;
    show(button.getAttribute('aria-checked') !== 'true');
  });
  box.append(button, page, el('p', 'switch-demo-hint', '스위치를 눌러 보세요'));

  const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)').matches;
  show(reduceMotion);
  if (!reduceMotion) setTimeout(() => { if (!touched) show(true); }, 1200);
}
