// 루틴 작성·수정 화면 (12/8 개편, design.md 12-4)
// ① 이름(= 목표) → ② 분야 → ③ 기간(일수로 / 요일로, 사이클) → ④ 하루하루 할 일 → ⑤ 꿀팁(선택), 아래에 늘 보이는 저장 줄
//
// 사이클: 며칠(1~31일)을 한 묶음으로 적으면 기간 동안 그 묶음이 이어진다 (200일 · 5일 사이클 → 칸 5개만 적으면 됨).
// 어느 사이클이든 고치면 "그 사이클부터" 바뀐 내용으로 이어진다 (다음에 바꾼 사이클 전까지).
//   예) 8주 요일 루틴에서 5주차만 고치면 1~4주차는 그대로, 5~8주차는 바뀐 내용
// 사이클은 화면의 입력 도구다. 서버에는 일차별로 펼쳐서 보내고, 서버가 규칙을 검사해 틀린 곳("57일차 …")을 알려 준다.
// 여러 날 함께 적기 (12/8 2차, 12-5): 날 칸을 끌거나, Shift·Ctrl을 누른 채 누르거나(Shift+오른쪽 클릭도), "여러 날 고르기" 단추를 켜고 누르면
//   여러 날이 골라지고, 아래 칸에서 그 날들 모두에 같은 할 일을 넣고 함께 고친다 (월~수 "영단어 50개", 월·수·금 "스피킹 10분")
// 엔터로는 저장되지 않는다: <form>을 쓰지 않고, "저장하기" 버튼(type=button)을 눌러야만 저장한다.
import {
  api, el, formatMinutes, hideError, param, redirectIfLoggedOut, requireUser, showError, withPending,
} from './api.js';
import { CATEGORIES, periodText, showPageMessage } from './ui.js';

const MAX_DAYS = 365;
const MAX_WEEKS = 52;
const MAX_CYCLE_DAYS = 31;
const MAX_ITEMS = 15;
const MAX_ITEM_MINUTES = 600;
const MINUTES_PER_DAY = 1440;
const WEEKDAYS = ['월', '화', '수', '목', '금', '토', '일']; // 요일 루틴은 1일차가 월요일
const DAY_PRESETS = [3, 7, 14, 30, 66, 100];
const WEEK_PRESETS = [1, 2, 4, 8, 12];
const CYCLE_PRESETS = [1, 2, 3, 5, 7];
/** 분야마다 할 일 칸의 예시 */
const TASK_EXAMPLES = {
  STUDY: '영어 단어 50개',
  WORKOUT: '스쿼트 15회 × 3세트',
  LIFESTYLE: '물 2L 마시기',
  MIND: '감사 일기 3줄',
  DAILY: '아침 스트레칭',
};

const main = document.getElementById('main');
await requireUser(document.getElementById('nav'));

const editId = param('id') ? Number(param('id')) : null;
let routine = null;
if (editId) {
  try {
    routine = await api(`/api/routines/${editId}`);
  } catch (error) {
    if (!redirectIfLoggedOut(error)) showPageMessage(main, '루틴을 찾을 수 없어요', error.message);
    await new Promise(() => {}); // 아래 화면을 그리지 않고 여기서 멈춘다
  }
  if (!routine.mine) {
    showPageMessage(main, '고칠 수 없어요', '내가 만든 루틴만 고칠 수 있습니다.');
    await new Promise(() => {});
  }
}
// 도전 기록이 있는 루틴은 분야·기간·기간 방식을 바꿀 수 없다 → 그 칸을 잠가 둔다 (서버도 저장할 때 다시 검사)
const locked = Boolean(routine?.hasTrials);

// ───────── 날·할 일 ─────────
// 날 하나 = {rest, items: [{content, minutes}]}. minutes는 입력 칸 글자 그대로(숫자만). 걸리는 시간은 선택이라 비어 있어도 된다 (12-5)
// 쉬는 날로 바꿔도 적어 둔 할 일은 기억해 둔다 (다시 할 일 있는 날로 바꾸면 돌아오고, 보낼 때만 뺀다)
const emptyDay = () => ({ rest: false, items: [] });
const cloneDay = (day) => ({ rest: day.rest, items: day.items.map((item) => ({ ...item })) });
const cloneDays = (list) => list.map(cloneDay);
const hasContent = (day) => day.rest || day.items.length > 0;
const digitsOnly = (text) => text.replace(/\D/g, '').slice(0, 3);
/** 걸리는 시간 칸이 괜찮은지: 비어 있거나(시간 미정) 1~600분 (화면 안내용. 최종 검사는 서버가 한다) */
const minutesOk = (text) => text === '' || (/^\d+$/.test(text) && Number(text) >= 1 && Number(text) <= MAX_ITEM_MINUTES);
/** 그날 적어 둔 시간의 합 (시간 미정인 할 일은 0분으로 봄 → 서버의 하루 시간 계산과 같음) */
const dayMinutes = (day) => day.items.reduce((sum, item) => sum + (item.minutes !== '' && minutesOk(item.minutes) ? Number(item.minutes) : 0), 0);
const untimedCount = (day) => day.items.filter((item) => item.minutes === '').length;
const hasBadItem = (day) => !day.rest && day.items.some((item) => !minutesOk(item.minutes) || item.content.trim() === '');

/** 두 날의 내용이 같은지 (앞뒤 빈칸은 저장할 때 지워지므로 빼고 비교) */
function sameDay(a, b) {
  if (a.rest || b.rest) return a.rest === b.rest;
  return a.items.length === b.items.length
    && a.items.every((item, i) => item.content.trim() === b.items[i].content.trim() && item.minutes === b.items[i].minutes);
}

/** 받침에 맞는 조사: josa('1주차', '과', '와') → "1주차와", josa('1번째 사이클', '과', '와') → "1번째 사이클과" */
function josa(word, withFinal, withoutFinal) {
  const code = word.charCodeAt(word.length - 1) - 0xac00;
  const hasFinal = code >= 0 && code < 11172 && code % 28 !== 0;
  return word + (hasFinal ? withFinal : withoutFinal);
}
/** 조사만 돌려준다: 따옴표로 감싼 말 뒤에 붙일 때 ("영단어 50개" + particle(…, '을', '를') → "영단어 50개"를) */
const particle = (word, withFinal, withoutFinal) => josa(word, withFinal, withoutFinal).slice(word.length);

// ───────── 기간·사이클 상태 ─────────
const state = {
  scheduleType: routine?.scheduleType ?? 'DAYS', // DAYS 일수로 / WEEK 요일로(월~일)
  durationDays: routine?.durationDays ?? 30,
  cycleDays: routine?.cycleDays ?? 1,            // 새 루틴은 "매일 같게"(1일 사이클)부터
  // 따로 적은 사이클만 담는다: 사이클 번호(0부터) → 그 사이클의 날들(cycleDays개). 0번(1번째 사이클)은 항상 있다
  cycles: new Map(),
};
state.cycles = routine
  ? cyclesFromDays(routine.days.map(toEditDay), state.cycleDays)
  : new Map([[0, [emptyDay()]]]);

const cycleCount = () => Math.ceil(state.durationDays / state.cycleDays);
/** k번째 사이클에 실제로 있는 날 수. 마지막 사이클은 기간에 맞춰 짧을 수 있다 (12일 · 5일 사이클 → 5, 5, 2일) */
const daysInCycle = (k) => Math.min(state.cycleDays, state.durationDays - k * state.cycleDays);
const dayNoOf = (k, pos) => k * state.cycleDays + pos + 1;
const hasCustomAfterFirst = () => [...state.cycles.keys()].some((k) => k > 0);

/** k번째 사이클의 내용은 어디서 오나: k부터 앞으로 가며 처음 만나는 "따로 적은 사이클" (없으면 1번째 사이클) */
function sourceOf(k) {
  for (let i = k; i > 0; i -= 1) {
    if (state.cycles.has(i)) return i;
  }
  return 0;
}
const cycleContent = (k) => state.cycles.get(sourceOf(k));
/** n일차의 내용 = 그 일차가 속한 사이클의 같은 자리 */
const dayAt = (dayNo) => cycleContent(Math.floor((dayNo - 1) / state.cycleDays))[(dayNo - 1) % state.cycleDays];
/** 사이클을 기간만큼 이어 붙여 일차별로 펼친다 (서버에 보내는 모양) */
const expandedDays = () => Array.from({ length: state.durationDays }, (_, i) => dayAt(i + 1));

/**
 * 고치기 직전에 부른다. 앞 사이클을 이어받던 사이클이면 그 내용을 복사해 "따로 적은 사이클"로 만든다
 * → 이 사이클부터 바뀐 내용으로 이어진다 (뒤에 따로 적은 사이클이 있으면 그 전까지)
 */
function editableCycle(k) {
  if (!state.cycles.has(k)) state.cycles.set(k, cloneDays(cycleContent(k)));
  return state.cycles.get(k);
}

/**
 * 고치다 보니 바로 앞 사이클과 내용이 같아진 사이클은 다시 "이어받는 사이클"로 둔다
 * (글자를 적었다 지운 것만으로 따로 적은 사이클이 되어, 1번째 사이클을 고쳐도 뒤로 안 이어지는 일을 막음)
 */
function dropSameCycles() {
  const customs = [...state.cycles.keys()].filter((k) => k > 0).sort((a, b) => a - b);
  for (const k of customs) {
    const before = cycleContent(k - 1);
    const mine = state.cycles.get(k);
    if (mine.slice(0, daysInCycle(k)).every((day, i) => sameDay(day, before[i]))) state.cycles.delete(k);
  }
}

/** 서버의 할 일 → 화면 상태 (12/8 전에 만든 할 일은 걸리는 시간이 없어서 빈칸) */
function toEditDay(day) {
  return {
    rest: day.rest,
    items: day.items.map((item) => ({ content: item.content, minutes: item.minutes == null ? '' : String(item.minutes) })),
  };
}

/**
 * 다시 고칠 때 사이클을 되살린다: 서버에는 일차별로 저장돼 있으므로
 * 사이클마다 바로 앞 내용과 비교해서 같으면 "이어받는 사이클"로 두고, 다르면 "따로 적은 사이클"로 둔다
 */
function cyclesFromDays(days, cycleDays) {
  const cycles = new Map();
  let source = null;
  for (let k = 0; k * cycleDays < days.length; k += 1) {
    const part = days.slice(k * cycleDays, (k + 1) * cycleDays);
    if (source && part.every((day, i) => sameDay(day, source[i]))) continue;
    // 마지막 사이클이 짧으면 기간 밖 자리를 앞 내용으로 채워 둔다 (보낼 때는 기간까지만 보냄)
    const filler = source
      ? cloneDays(source.slice(part.length))
      : Array.from({ length: cycleDays - part.length }, emptyDay);
    source = [...part, ...filler];
    cycles.set(k, source);
  }
  return cycles;
}

// ───────── 이름 붙이기 ─────────
/** 사이클 단위: 요일 루틴은 "주", 1일 사이클은 "날", 그 밖에는 "사이클" */
const unitName = () => {
  if (state.scheduleType === 'WEEK') return '주';
  return state.cycleDays === 1 ? '날' : '사이클';
};
function cycleName(k) {
  if (state.scheduleType === 'WEEK') return `${k + 1}주차`;
  return state.cycleDays === 1 ? `${k + 1}일차` : `${k + 1}번째 사이클`;
}
function cycleRange(k) {
  const first = k * state.cycleDays + 1;
  const last = first + daysInCycle(k) - 1;
  return first === last ? `${first}일차` : `${first}~${last}일차`;
}

// ───────── ③ 기간 바꾸기 (사용자가 취소하면 false) ─────────

/** 기간 바꾸기. 늘리면 마지막 내용이 이어지고, 줄이면 기간 밖이 빠진다 (따로 적은 내용이 빠지면 먼저 묻는다) */
function changeDuration(newDays) {
  if (newDays === state.durationDays) return true;
  if (newDays < state.cycleDays) {
    // 사이클은 기간보다 길 수 없다 → 사이클도 새 기간 길이로 줄인다 (1번째 사이클의 앞부분만 남음)
    const lost = state.cycles.get(0).slice(newDays).some(hasContent) || hasCustomAfterFirst();
    if (lost && !confirm(`기간을 ${newDays}일로 줄이면 ${newDays + 1}일차부터 적어 둔 내용이 지워져요. 줄일까요?`)) return false;
    state.cycles = new Map([[0, state.cycles.get(0).slice(0, newDays)]]);
    state.cycleDays = newDays;
  } else {
    const newCount = Math.ceil(newDays / state.cycleDays);
    const dropped = [...state.cycles.keys()].filter((k) => k >= newCount).sort((a, b) => a - b);
    if (dropped.length > 0
      && !confirm(`기간을 줄이면 ${dropped.map(cycleName).join(', ')}에 따로 적은 내용이 지워져요. 줄일까요?`)) return false;
    dropped.forEach((k) => state.cycles.delete(k));
  }
  state.durationDays = newDays;
  return true;
}

/** 사이클 길이 바꾸기: 지금 계획의 앞 n일을 새 1번째 사이클로 삼아 이어 간다 (따로 적은 사이클은 지워짐) */
function changeCycle(newCycle) {
  if (newCycle === state.cycleDays) return true;
  const lostTail = newCycle < state.cycleDays && state.cycles.get(0).slice(newCycle).some(hasContent);
  if (lostTail || hasCustomAfterFirst()) {
    const lost = [];
    if (lostTail) {
      lost.push(newCycle + 1 === state.cycleDays
        ? `1번째 사이클의 ${state.cycleDays}번째 날`
        : `1번째 사이클의 ${newCycle + 1}~${state.cycleDays}번째 날`);
    }
    if (hasCustomAfterFirst()) lost.push('따로 적은 사이클');
    if (!confirm(`사이클을 ${newCycle}일로 바꿀까요?\n지금 계획의 앞 ${newCycle}일이 새 사이클이 되어 이어져요. `
      + `${lost.join(', ')}에 적은 내용은 지워져요.`)) return false;
  }
  // 새 1번째 사이클은 바꾸기 전 계획에서 읽는다 (아직 dayAt이 옛 사이클 길이를 씀)
  const first = Array.from({ length: newCycle }, (_, i) => cloneDay(dayAt(i + 1)));
  state.cycles = new Map([[0, first]]);
  state.cycleDays = newCycle;
  return true;
}

/** 기간 방식 바꾸기. 요일로: 지금 계획의 앞 7일이 1주차(월~일)가 된다. 일수로: 7일 사이클 그대로라 잃는 것이 없다 */
function changeMode(type) {
  if (type === state.scheduleType) return true;
  if (type === 'DAYS') {
    state.scheduleType = 'DAYS';
    return true;
  }
  const weeks = Math.min(MAX_WEEKS, Math.max(1, Math.round(state.durationDays / 7)));
  if (state.cycleDays !== 7) {
    // 사이클이 7일보다 길면 8번째 날부터, 따로 적은 사이클이 있으면 그 내용이 빠진다 → 먼저 묻는다
    const lostTail = state.cycleDays > 7 && state.cycles.get(0).slice(7).some(hasContent);
    if ((lostTail || hasCustomAfterFirst()) && !confirm('요일로 바꾸면 지금 계획의 앞 7일이 1주차(월~일)가 되어 매주 이어져요. '
      + '8번째 날부터 적은 내용과 따로 적은 사이클은 지워져요. 바꿀까요?')) return false;
    const week = Array.from({ length: 7 }, (_, i) => cloneDay(dayAt(i + 1)));
    state.cycles = new Map([[0, week]]);
    state.cycleDays = 7;
  }
  if (!changeDuration(weeks * 7)) return false; // 요일 루틴의 기간은 주 단위
  state.scheduleType = 'WEEK';
  return true;
}

// ───────── 화면 뼈대 ─────────
// 칸을 다시 그릴 때 높이가 바뀌어도 화면이 튀지 않게 브라우저의 스크롤 고정을 끈다
document.documentElement.style.overflowAnchor = 'none';
main.replaceChildren();
main.classList.add('edit-page');
document.title = `${routine ? '루틴 고치기' : '루틴 만들기'} - 스위칭`;

const head = el('div', 'page-head');
const headText = el('div');
headText.append(
  el('h1', 'page-title', routine ? '루틴 고치기' : '루틴 만들기'),
  el('p', 'page-sub', routine
    ? '고쳐도 이미 시작한 도전에는 영향이 없어요.'
    : '작게 시작하고, 해 보면서 고쳐 가요.'),
);
head.append(headText);
const sheet = el('div', 'edit-sheet');
main.append(head, sheet);

/** 번호 붙은 큰 칸 하나 */
function section(no, titleText, subText, { optional = false } = {}) {
  const box = el('section', 'edit-section');
  const heading = el('h2', 'edit-section-title');
  heading.id = `edit-step-${no}`;
  heading.append(el('span', 'edit-step-no', String(no)), el('span', null, titleText));
  if (optional) heading.append(el('span', 'edit-optional', '선택'));
  box.setAttribute('aria-labelledby', heading.id);
  box.append(heading);
  if (subText) box.append(el('p', 'edit-section-sub', subText));
  sheet.append(box);
  return box;
}

/** 큰 단추처럼 보이는 라디오 묶음 (키보드 화살표로도 고를 수 있음) */
function chipGroup(name, options, selected, className = 'chip-group') {
  const group = el('fieldset', className);
  for (const option of options) {
    const label = el('label', 'chip');
    const radio = el('input');
    radio.type = 'radio';
    radio.name = name;
    radio.value = String(option.value);
    radio.checked = selected != null && String(option.value) === String(selected);
    radio.disabled = Boolean(option.disabled);
    label.append(radio, el('span', 'chip-text', option.label));
    if (option.sub) label.append(el('span', 'chip-sub', option.sub));
    group.append(label);
  }
  return group;
}

/** 숫자만 받는 작은 입력 칸. 엔터나 칸을 벗어날 때 onCommit(숫자) */
function numberInput(value, ariaLabel, onCommit) {
  const box = el('input', 'number-input');
  box.type = 'text';
  box.inputMode = 'numeric';
  box.maxLength = 3;
  box.value = value;
  box.setAttribute('aria-label', ariaLabel);
  // 엔터로 한 번 처리한 값은 칸을 벗어날 때(change) 다시 처리하지 않는다 (확인 창이 두 번 뜨지 않게)
  let committed = box.value;
  const commit = () => {
    if (box.value === committed) return;
    committed = box.value;
    onCommit(box.value === '' ? null : Number(box.value));
  };
  box.addEventListener('input', () => { box.value = digitsOnly(box.value); });
  box.addEventListener('keydown', (event) => {
    if (event.key !== 'Enter' || event.isComposing) return;
    event.preventDefault();
    commit();
  });
  box.addEventListener('change', commit);
  return box;
}

function lockNote() {
  return el('p', 'notice lock-note',
    '도전 기록이 있어 분야·기간은 바꿀 수 없어요. 사이클과 할 일은 고칠 수 있어요.');
}

// ① 이름
const nameSection = section(1, '이름', '한눈에 알 수 있게 적어 주세요.');
const titleInput = el('input', 'name-input');
Object.assign(titleInput, {
  type: 'text', id: 'title', maxLength: 40, autocomplete: 'off',
  value: routine?.title ?? '', placeholder: '예: 하루 30분 토익 단어 외우기',
});
titleInput.setAttribute('aria-labelledby', 'edit-step-1');
const titleCount = el('p', 'char-count');
nameSection.append(titleInput, titleCount);

// ② 분야
const categorySection = section(2, '분야');
const categoryGroup = chipGroup('category',
  CATEGORIES.map(([value, label]) => ({ value, label, disabled: locked })), routine?.category ?? null,
  'chip-group chip-group-big');
categoryGroup.setAttribute('aria-labelledby', 'edit-step-2');
categorySection.append(categoryGroup);
if (locked) categorySection.append(lockNote());
const selectedCategory = () => categoryGroup.querySelector('input:checked')?.value ?? null;

// ③ 기간
const periodSection = section(3, '기간', '놓친 날이 있어도 끝까지 가면 완주예요.');
const periodBox = el('div', 'period-box');
periodSection.append(periodBox);
if (locked) periodSection.append(lockNote());

// ④ 하루하루 할 일
const taskSection = section(4, '할 일',
  '날을 눌러 할 일을 적어요. 시간은 알 때만 적어요.');
const missingNotice = el('p', 'notice notice-peach');
missingNotice.hidden = true;
const cycleNav = el('div', 'cycle-nav');
const jumpNote = el('p', 'jump-note');
jumpNote.hidden = true;
const pickBar = el('div', 'pick-bar'); // 여러 날 고르기 단추 + 빠른 고르기 (12-5)
const cellGrid = el('div', 'plan-cells');
cellGrid.setAttribute('role', 'group');
cellGrid.setAttribute('aria-label', '고칠 날 고르기 (여러 날을 함께 고를 수 있어요)');
const dayPanel = el('div', 'day-panel');
taskSection.append(missingNotice, cycleNav, jumpNote, pickBar, cellGrid, dayPanel);

// ⑤ 꿀팁
const tipSection = section(5, '꿀팁',
  '언제·어떤 순서로 하면 좋은지 적어 주세요.', { optional: true });
const descInput = el('textarea', 'tip-input');
Object.assign(descInput, {
  id: 'description', maxLength: 200, rows: 4, value: routine?.description ?? '',
  placeholder: '예: 단어는 출근길에, 듣기는 자기 전에 하면 편해요. 하루 빠져도 다음 날 이어서 하면 돼요!',
});
descInput.setAttribute('aria-labelledby', 'edit-step-5');
const descCount = el('p', 'char-count');
tipSection.append(descInput, descCount);

// 늘 보이는 저장 줄: 요약 + 저장 버튼 (엔터로는 저장되지 않음)
const saveBar = el('div', 'save-bar');
const errorBox = el('div', 'form-error save-error');
errorBox.setAttribute('role', 'alert');
errorBox.tabIndex = -1;
errorBox.hidden = true;
const saveInner = el('div', 'save-bar-inner');
const summaryText = el('p', 'save-summary');
const saveActions = el('div', 'save-actions');
const cancel = el('a', 'btn btn-quiet', '취소');
cancel.href = routine ? `/routine.html?id=${routine.id}` : '/my-routines.html';
const saveButton = el('button', 'btn save-button', '저장하기');
saveButton.type = 'button';
saveActions.append(cancel, saveButton);
saveInner.append(summaryText, saveActions);
saveBar.append(errorBox, saveInner);
main.append(saveBar);

// ───────── ③ 기간 그리기 ─────────
let currentCycle = 0; // 지금 보는 사이클 (0부터)
let currentPos = 0;   // 그 사이클에서 마지막으로 누른 날 (0부터). 한 날만 고르면 아래 칸이 이날을 보여 준다
let selected = new Set([0]); // 고른 날들 (자리 번호). 늘 하나 이상이고 currentPos를 담는다. 둘 이상이면 아래 칸이 "여러 날 함께 고치기"
let pickMode = false;        // "여러 날 고르기" 단추: 켜면 칸을 누를 때마다 그 날을 더하거나 뺀다 (터치·키보드용)

/** 자주 쓰는 값 단추 + 직접 적는 칸 한 줄. 고르면 onPick(값) → 사용자가 취소하면(false) 원래대로 다시 그린다 */
function optionRow(labelText, name, options, selected, { unit, max, disabled = false, onPick, help }) {
  const row = el('div', 'option-row');
  row.dataset.name = name;
  const label = el('p', 'option-label', labelText);
  label.id = `${name}-label`;
  const isPreset = options.some((option) => option.value === selected);
  const group = chipGroup(name, options, isPreset ? selected : null);
  group.setAttribute('aria-labelledby', label.id);

  const apply = (value, { fromCustom = false } = {}) => {
    if (onPick(value)) afterStructureChange();
    else renderPeriod(); // 취소했으면 고르기 전 모양으로
    // 다시 그린 뒤에도 같은 줄에 키보드 위치를 둔다 (화살표 키로 고르던 중이면 이어서 고를 수 있게)
    const newRow = periodBox.querySelector(`[data-name="${name}"]`);
    const checked = fromCustom ? null : newRow?.querySelector('input[type="radio"]:checked');
    (checked ?? newRow?.querySelector('.number-input'))?.focus();
  };
  group.addEventListener('change', (event) => {
    // 직접 적는 칸의 change도 여기까지 올라오므로 단추(라디오)만 처리한다 (직접 칸은 numberInput이 처리)
    if (event.target.type === 'radio') apply(Number(event.target.value));
  });

  const custom = el('span', isPreset ? 'custom-number' : 'custom-number is-selected');
  const message = el('p', 'option-message');
  message.hidden = true;
  const box = numberInput(isPreset ? '' : String(selected), `${labelText} 직접 적기 (${unit})`, (value) => {
    if (value === null || value === selected) return;
    if (!Number.isInteger(value) || value < 1 || value > max) {
      message.textContent = `1~${max}${unit} 사이로 적어 주세요.`;
      message.hidden = false;
      return;
    }
    apply(value, { fromCustom: true });
  });
  box.placeholder = '직접';
  box.disabled = disabled;
  custom.append(box, el('span', null, unit));
  group.append(custom);

  row.append(label, group, message);
  if (help) row.append(el('p', 'hint', help));
  return row;
}

function renderPeriod() {
  periodBox.replaceChildren();
  const modeGroup = chipGroup('scheduleType', [
    { value: 'DAYS', label: '일수로', sub: '3일, 30일, 100일처럼', disabled: locked },
    { value: 'WEEK', label: '요일로', sub: '월~일 한 주를 매주', disabled: locked },
  ], state.scheduleType, 'chip-group mode-group');
  modeGroup.setAttribute('aria-label', '기간을 정하는 방법');
  modeGroup.addEventListener('change', (event) => {
    if (changeMode(event.target.value)) {
      currentCycle = 0;
      currentPos = 0;
      afterStructureChange();
    } else {
      renderPeriod();
    }
    periodBox.querySelector('input[name="scheduleType"]:checked')?.focus(); // 다시 그린 뒤에도 키보드 위치 유지
  });
  periodBox.append(modeGroup);

  if (state.scheduleType === 'WEEK') {
    periodBox.append(optionRow('기간', 'weeks',
      WEEK_PRESETS.map((weeks) => ({ value: weeks, label: `${weeks}주`, disabled: locked })), state.durationDays / 7,
      { unit: '주', max: MAX_WEEKS, disabled: locked, onPick: (weeks) => changeDuration(weeks * 7) }));
    periodBox.append(el('p', 'hint', '한 주(월~일)를 적으면 매주 이어져요. 월요일에 시작해요.'));
  } else {
    periodBox.append(optionRow('기간', 'durationDays',
      DAY_PRESETS.map((days) => ({ value: days, label: `${days}일`, disabled: locked })), state.durationDays,
      { unit: '일', max: MAX_DAYS, disabled: locked, onPick: changeDuration }));

    const cycleOptions = CYCLE_PRESETS.map((days) => ({
      value: days, label: days === 1 ? '매일 같게' : `${days}일`, disabled: days > state.durationDays,
    }));
    if (state.durationDays <= MAX_CYCLE_DAYS && !CYCLE_PRESETS.includes(state.durationDays)) {
      cycleOptions.push({ value: state.durationDays, label: `기간 전체(${state.durationDays}일)` });
    }
    periodBox.append(optionRow('사이클 (며칠마다 반복할까요?)', 'cycleDays', cycleOptions, state.cycleDays, {
      unit: '일', max: Math.min(MAX_CYCLE_DAYS, state.durationDays), onPick: changeCycle,
      help: '예: 5일 사이클(상체·하체·상체·하체·쉼)을 적으면 기간 내내 반복돼요.',
    }));
  }
  periodBox.append(el('p', 'period-summary', periodSummary()));
}

function periodSummary() {
  const days = state.durationDays;
  if (state.scheduleType === 'WEEK') {
    const weeks = days / 7;
    return weeks === 1 ? '1주(7일) · 월~일을 한 번' : `${weeks}주(${days}일) · 월~일 한 주가 ${weeks}번 이어져요`;
  }
  if (days === 1) return '딱 하루, 가볍게 해 봐요';
  const count = cycleCount();
  if (count === 1) return `${days}일 동안 날마다 따로 적어요`;
  if (state.cycleDays === 1) return `하루를 적으면 ${days}일 동안 이어져요`;
  const last = daysInCycle(count - 1);
  return `${state.cycleDays}일 사이클이 ${count}번 이어져서 ${days}일`
    + (last < state.cycleDays ? ` (마지막 사이클은 ${last}일)` : '');
}

// ───────── ④ 사이클 넘기기·안내 ─────────
/** k번째 사이클로 간다. focusRole: 다시 그린 뒤 키보드 위치를 둘 곳 (누른 단추가 새로 그려져도 이어서 누를 수 있게) */
function goCycle(k, focusRole = null) {
  if (!Number.isInteger(k)) return;
  currentCycle = Math.min(Math.max(k, 0), cycleCount() - 1);
  clampSelection(); // 고른 요일(자리)은 다음 사이클에서도 그대로 (1주차 월·수·금 → 2주차 월·수·금)
  jumpNote.hidden = true;
  renderTasks();
  if (focusRole) {
    (cycleNav.querySelector(`[data-role="${focusRole}"]:not(:disabled)`)
      ?? cycleNav.querySelector('[data-role="jump"]'))?.focus();
  }
}

function navButton(text, label, role, onClick) {
  const button = el('button', 'nav-arrow', text);
  button.type = 'button';
  button.dataset.role = role;
  button.setAttribute('aria-label', label);
  button.addEventListener('click', onClick);
  return button;
}

function renderCycleNav() {
  cycleNav.replaceChildren();
  const count = cycleCount();
  if (count === 1) return; // 사이클이 하나면 넘길 것이 없다
  const k = currentCycle;
  const unit = unitName();

  // ‹ 2번째 사이클 · 6~10일차 ›   [ 2 ] / 40
  const bar = el('div', 'cycle-bar');
  const prev = navButton('‹', `앞 ${unit}`, 'prev', () => goCycle(k - 1, 'prev'));
  prev.disabled = k === 0;
  const next = navButton('›', `다음 ${unit}`, 'next', () => goCycle(k + 1, 'next'));
  next.disabled = k === count - 1;
  bar.append(prev);
  // 1일 사이클은 아래 칸 제목이 곧 그날이라 여기에는 이름을 다시 적지 않는다
  if (state.cycleDays > 1) {
    const title = el('p', 'cycle-title');
    title.append(el('strong', null, cycleName(k)), el('span', 'cycle-range', cycleRange(k)));
    bar.append(title);
  }
  const jumpBox = numberInput(String(k + 1), `몇 번째 ${unit}로 갈지 적기`,
    (n) => (n === null ? renderCycleNav() : goCycle(n - 1, 'jump')));
  jumpBox.dataset.role = 'jump';
  const jump = el('label', 'cycle-jump');
  jump.append(jumpBox, el('span', null, `/ ${count}`));
  bar.append(next, jump);
  cycleNav.append(bar);

  // 이 사이클의 내용이 어디서 오는지
  const status = el('div', 'cycle-status');
  if (k === 0) {
    status.append(el('span', null, hasCustomAfterFirst()
      ? `여기 적은 내용이 바뀌는 ${unit} 전까지 이어져요.`
      : '여기 적은 내용이 기간 끝까지 이어져요.'));
  } else if (!state.cycles.has(k)) {
    status.append(el('span', null,
      `${josa(cycleName(sourceOf(k)), '과', '와')} 같아요. 고치면 이 ${unit}부터 바뀐 내용으로 이어져요.`));
  } else {
    status.classList.add('is-custom');
    status.append(el('span', null, `이 ${unit}부터 바뀐 내용으로 이어져요.`));
    const revert = el('button', 'btn btn-small btn-quiet', '앞과 같게 되돌리기');
    revert.type = 'button';
    revert.addEventListener('click', () => {
      if (!confirm(`${cycleName(k)}에 따로 적은 내용을 지우고 ${josa(cycleName(sourceOf(k - 1)), '과', '와')} 같게 되돌릴까요?`)) return;
      state.cycles.delete(k); // 따로 적은 내용을 지우면 다시 앞 사이클을 이어받는다
      afterEdit();
      renderDayPanel();
    });
    status.append(revert);
  }
  cycleNav.append(status);

  // 바뀌는 사이클 목록 (눌러서 바로 가기)
  const customs = [...state.cycles.keys()].filter((i) => i > 0).sort((a, b) => a - b);
  if (customs.length > 0) {
    const list = el('div', 'custom-list');
    list.append(el('span', 'custom-list-label', `바뀌는 ${unit}`));
    for (const i of customs.slice(0, 20)) {
      const link = el('button', 'custom-link', cycleName(i));
      link.type = 'button';
      link.dataset.role = `custom-${i}`;
      if (i === k) link.setAttribute('aria-current', 'true');
      link.addEventListener('click', () => goCycle(i, `custom-${i}`));
      list.append(link);
    }
    if (customs.length > 20) list.append(el('span', null, `외 ${customs.length - 20}개`));
    cycleNav.append(list);
  }
}

// ───────── ④ 날 칸 ─────────
function renderCells() {
  cellGrid.replaceChildren();
  // 1일 사이클(매일 같게)은 칸이 하나뿐이라 칸 줄을 숨기고 아래 편집 칸만 보인다
  cellGrid.hidden = state.cycleDays === 1;
  cellGrid.classList.toggle('is-week', state.scheduleType === 'WEEK');
  const content = cycleContent(currentCycle);
  const inCycle = daysInCycle(currentCycle);

  for (let pos = 0; pos < state.cycleDays; pos += 1) {
    const dayNo = dayNoOf(currentCycle, pos);
    const name = state.scheduleType === 'WEEK' ? WEEKDAYS[pos] : `${dayNo}일차`;
    const cell = el('button', 'plan-cell');
    cell.type = 'button';
    cell.dataset.pos = String(pos); // 누르기·끌기는 칸마다 달지 않고 cellGrid 한 곳에서 받는다 (아래 "여러 날 함께 고르기")
    cell.append(el('span', 'plan-cell-name', name));

    if (pos >= inCycle) { // 마지막 사이클이 기간보다 짧을 때 남는 자리
      cell.disabled = true;
      cell.classList.add('is-outside');
      cell.append(el('span', 'plan-cell-body', '기간 밖'));
      cellGrid.append(cell);
      continue;
    }
    const day = content[pos];
    let body;
    let sub = '';
    if (day.rest) {
      body = '쉬는 날';
      cell.classList.add('is-rest');
    } else if (day.items.length === 0) {
      body = '비어 있어요';
      cell.classList.add('is-empty');
    } else {
      body = `할 일 ${day.items.length}`;
      sub = dayMinutes(day) > 0 ? formatMinutes(dayMinutes(day)) : ''; // 시간을 하나도 안 적은 날은 개수만
    }
    if (hasBadItem(day)) {
      cell.classList.add('is-bad');
      sub = '채울 칸 있음';
    }
    cell.append(el('span', 'plan-cell-body', body));
    if (sub) cell.append(el('span', 'plan-cell-sub', sub));
    cell.setAttribute('aria-pressed', String(selected.has(pos))); // 고른 날은 초록
    cell.setAttribute('aria-label', `${name}${state.scheduleType === 'WEEK' ? `(${dayNo}일차)` : ''}: ${body}${sub ? `, ${sub}` : ''}`);
    cellGrid.append(cell);
  }
}

// ───────── ④ 여러 날 함께 고르기 (12/8 2차, 12-5) ─────────
// 마우스: 칸을 끌면 끈 범위를 고르고, Shift·Ctrl(⌘)을 누른 채 누르면(오른쪽 클릭도) 하루씩 더하거나 뺀다
// 터치·키보드: "여러 날 고르기" 단추를 켜고 칸을 누르면 하루씩 더하거나 뺀다 (터치로 끌면 화면이 움직여야 하므로 끌기는 마우스만)
// 고르기는 보고 있는 사이클 안에서만 한다 → 고치면 "그 사이클부터 이어진다"는 규칙이 그대로 지켜진다
const selectedList = () => [...selected].sort((a, b) => a - b);
const isMulti = () => selected.size > 1;

function selectOnly(pos) {
  currentPos = pos;
  selected = new Set([pos]);
}

/** 하루를 더하거나 뺀다. 마지막 남은 한 날은 빼지 않는다 (늘 한 날은 골라져 있어야 아래 칸이 보인다) */
function toggleDay(pos) {
  if (!selected.has(pos)) {
    selected.add(pos);
    currentPos = pos;
  } else if (selected.size > 1) {
    selected.delete(pos);
    if (currentPos === pos) currentPos = selectedList().at(-1);
  }
}

/** 사이클을 옮겨서 그 사이클에 없는 자리(기간 밖)가 생기면 뺀다 */
function clampSelection() {
  const inCycle = daysInCycle(currentCycle);
  selected = new Set([...selected].filter((pos) => pos < inCycle));
  if (selected.size === 0) selected.add(Math.min(currentPos, inCycle - 1));
  if (!selected.has(currentPos)) currentPos = selectedList().at(-1);
}

/** 고른 날 이름: 3일 넘게 이어지면 물결로 줄인다. 요일 루틴 "월~수·금"(하루면 "수요일"), 일수 루틴 "1~3·5일차" */
function daysText(k, list) {
  const isWeek = state.scheduleType === 'WEEK';
  if (isWeek && list.length === 1) return `${WEEKDAYS[list[0]]}요일`; // "일"만 쓰면 헷갈려서 하루는 "일요일"로
  const name = (pos) => (isWeek ? WEEKDAYS[pos] : String(dayNoOf(k, pos)));
  const parts = [];
  let i = 0;
  while (i < list.length) {
    let j = i;
    while (j + 1 < list.length && list[j + 1] === list[j] + 1) j += 1;
    if (j - i >= 2) {
      parts.push(`${name(list[i])}~${name(list[j])}`);
      i = j + 1;
    } else {
      parts.push(name(list[i]));
      i += 1;
    }
  }
  return parts.join('·') + (isWeek ? '' : '일차');
}

/** 고른 날이 바뀐 뒤: 칸·빠른 고르기·아래 칸을 다시 그리고, 누른 칸에 키보드 위치를 둔다 */
function afterSelect(focusPos = null) {
  jumpNote.hidden = true;
  renderPickBar();
  renderCells();
  renderDayPanel();
  if (focusPos !== null) cellGrid.querySelector(`[data-pos="${focusPos}"]`)?.focus({ preventScroll: true });
}

/** 이 요소가 고를 수 있는 날 칸이면 그 자리 번호, 아니면 null (기간 밖 칸은 못 고름) */
function cellPos(target) {
  const cell = target instanceof Element ? target.closest('.plan-cell') : null;
  if (!cell || cell.disabled || !cellGrid.contains(cell)) return null;
  return Number(cell.dataset.pos);
}

// 끌어서 고르기: 누른 칸(start)부터 지금 칸(last)까지.
// mode — replace: 그 범위만 고름 / add: 고른 날에 더함 / remove: 고른 날에서 뺌 (Shift·Ctrl이나 "여러 날 고르기"를 켜고 고른 날에서 시작하면)
let drag = null;
let lastPointerType = 'mouse';

function dragResult() {
  const from = Math.min(drag.start, drag.last);
  const to = Math.max(drag.start, drag.last);
  const range = Array.from({ length: to - from + 1 }, (_, i) => from + i);
  if (drag.mode === 'replace') return new Set(range);
  const result = new Set(drag.base);
  for (const pos of range) {
    if (drag.mode === 'add') result.add(pos);
    else result.delete(pos);
  }
  return result.size > 0 ? result : new Set(drag.base); // 다 빼서 비면 그대로 둔다
}

/** 끄는 동안에는 칸을 새로 그리지 않고 고른 표시만 옮긴다 (새로 그리면 누르고 있던 칸이 사라짐) */
function paintSelection(set) {
  for (const cell of cellGrid.querySelectorAll('.plan-cell[data-pos]:not(:disabled)')) {
    cell.setAttribute('aria-pressed', String(set.has(Number(cell.dataset.pos))));
  }
}

function stopDrag() {
  drag = null;
  window.removeEventListener('pointermove', onDragMove);
  window.removeEventListener('pointerup', onDragEnd);
  window.removeEventListener('pointercancel', onDragCancel);
}

function onDragMove(event) {
  // 칸 밖으로 나가면 마지막 칸에서 멈춘다. 누른 칸이 아니라 지금 손가락·마우스 아래 칸을 찾는다
  const pos = cellPos(document.elementFromPoint(event.clientX, event.clientY));
  if (!drag || pos === null || pos === drag.last) return;
  drag.last = pos;
  paintSelection(dragResult());
}

function onDragEnd() {
  if (!drag) return;
  const result = dragResult();
  const focusPos = drag.last;
  stopDrag();
  selected = result;
  if (result.has(focusPos)) currentPos = focusPos;
  else if (!result.has(currentPos)) currentPos = selectedList().at(-1);
  afterSelect(focusPos);
}

function onDragCancel() {
  stopDrag();
  paintSelection(selected); // 끌기가 끊기면(스크롤 등) 끌기 전으로
}

cellGrid.addEventListener('pointerdown', (event) => {
  lastPointerType = event.pointerType;
  const pos = cellPos(event.target);
  if (pos === null) return;
  const withKey = event.shiftKey || event.ctrlKey || event.metaKey;
  if (event.button === 2) { // 오른쪽 버튼: Shift(Ctrl)를 누르고 있으면 하루씩 더하기·빼기 (메뉴는 contextmenu에서 막는다)
    if (withKey) {
      toggleDay(pos);
      afterSelect(pos);
    }
    return;
  }
  if (event.button !== 0 || event.pointerType === 'touch') return; // 터치는 click에서 받는다
  const additive = withKey || pickMode;
  let mode = 'replace';
  if (additive) mode = selected.has(pos) ? 'remove' : 'add';
  drag = { start: pos, last: pos, base: new Set(selected), mode };
  paintSelection(dragResult());
  window.addEventListener('pointermove', onDragMove);
  window.addEventListener('pointerup', onDragEnd);
  window.addEventListener('pointercancel', onDragCancel);
});

cellGrid.addEventListener('click', (event) => {
  const pos = cellPos(event.target);
  if (pos === null) return;
  // 마우스로 누른 것은 pointerup(onDragEnd)에서 이미 처리했다. 여기서는 키보드(엔터·스페이스, detail 0)와 터치만
  if (event.detail !== 0 && lastPointerType !== 'touch') return;
  if (pickMode || event.shiftKey || event.ctrlKey || event.metaKey) toggleDay(pos);
  else selectOnly(pos);
  afterSelect(pos);
});

cellGrid.addEventListener('contextmenu', (event) => {
  // Shift(Ctrl)+오른쪽 클릭은 날 고르기로 쓰므로 브라우저 메뉴를 띄우지 않는다
  if ((event.shiftKey || event.ctrlKey || event.metaKey) && cellPos(event.target) !== null) event.preventDefault();
});

/** 빠른 고르기 단추: 요일 루틴은 평일·주말·월수금·화목·매일, 일수 루틴은 이 사이클 전체 */
function quickPicks() {
  if (state.scheduleType === 'WEEK') {
    return [['평일', [0, 1, 2, 3, 4]], ['주말', [5, 6]], ['월·수·금', [0, 2, 4]], ['화·목', [1, 3]], ['매일', [0, 1, 2, 3, 4, 5, 6]]];
  }
  return [['이 사이클 전체', Array.from({ length: daysInCycle(currentCycle) }, (_, i) => i)]];
}

function renderPickBar() {
  pickBar.replaceChildren();
  pickBar.hidden = state.cycleDays === 1; // "매일 같게"는 칸이 하나뿐이라 고를 것이 없다
  if (pickBar.hidden) return;

  const toggle = el('button', 'pick-toggle', state.scheduleType === 'WEEK' ? '여러 요일 고르기' : '여러 날 고르기');
  toggle.type = 'button';
  toggle.dataset.role = 'pick';
  toggle.setAttribute('aria-pressed', String(pickMode));
  toggle.addEventListener('click', () => {
    pickMode = !pickMode;
    renderPickBar();
    pickBar.querySelector('[data-role="pick"]')?.focus();
  });
  pickBar.append(toggle, el('span', 'pick-sep'));

  const inCycle = daysInCycle(currentCycle);
  const now = selectedList().join();
  quickPicks().forEach(([label, list], index) => {
    const usable = list.filter((pos) => pos < inCycle);
    const button = el('button', 'pick-preset', label);
    button.type = 'button';
    button.dataset.role = `quick-${index}`;
    button.disabled = usable.length === 0;
    button.classList.toggle('is-active', usable.join() === now); // 지금 고른 날과 같으면 표시만 (눌러도 그대로)
    button.addEventListener('click', () => {
      selected = new Set(usable);
      currentPos = usable[0];
      afterSelect();
      pickBar.querySelector(`[data-role="quick-${index}"]`)?.focus();
    });
    pickBar.append(button);
  });

  const hint = el('p', 'pick-hint');
  if (pickMode) {
    hint.textContent = '고를 날을 누르세요. 다시 누르면 빠져요.';
  } else {
    hint.append(
      el('span', 'pick-hint-mouse', '끌어서 여러 날 고르기 · Shift+클릭으로 하루씩 더하기·빼기'),
      el('span', 'pick-hint-touch', '단추를 켜고 날을 누르면 여러 날을 고를 수 있어요.'),
    );
  }
  pickBar.append(hint);
}

// ───────── ④ 고른 날 편집 ─────────
/**
 * 할 일 추가 칸 (할 일 → 걸리는 시간 → 추가)을 아래 칸에 붙인다. 한 날·여러 날 편집이 같이 쓴다.
 * onAdd(할 일, 걸리는 시간 글자)는 넣고 나서 다시 그린다. 넣을 수 없으면 안내 문구를 돌려준다.
 * 목록 위에 고정 → 할 일을 더해도 이 칸은 내려가지 않는다. 돌려주는 값은 할 일 칸 (엔터로 돌아올 곳)
 */
function appendAddRow(buttonText, onAdd, disabledText = null) {
  const addRow = el('div', 'add-row');
  const addContent = el('input', 'add-content');
  Object.assign(addContent, { type: 'text', maxLength: 60, autocomplete: 'off' });
  addContent.placeholder = `할 일 (예: ${TASK_EXAMPLES[selectedCategory()] ?? '영어 단어 50개'})`;
  addContent.setAttribute('aria-label', '추가할 할 일');
  const addMinutesBox = el('label', 'minutes-box');
  const addMinutes = el('input', 'add-minutes');
  Object.assign(addMinutes, { type: 'text', inputMode: 'numeric', maxLength: 3, placeholder: '선택' });
  addMinutes.setAttribute('aria-label', '걸리는 시간(분, 모르면 비워 두기)');
  addMinutesBox.append(addMinutes, el('span', null, '분'));
  const addButton = el('button', 'btn add-button', buttonText);
  addButton.type = 'button';
  addRow.append(addContent, addMinutesBox, addButton);
  const addHint = el('p', 'add-hint');
  addHint.setAttribute('aria-live', 'polite');
  dayPanel.append(addRow, addHint);

  if (disabledText) {
    for (const control of [addContent, addMinutes, addButton]) control.disabled = true;
    addHint.textContent = disabledText;
  }
  const hint = (text, focusTarget) => {
    addHint.textContent = text;
    focusTarget.focus();
  };
  const addItem = () => {
    const content = addContent.value.trim();
    if (!content) return hint('무엇을 할지 먼저 적어 주세요.', addContent);
    // 걸리는 시간은 선택: 비워 두면 "시간 미정". 적었다면 1~600분
    if (!minutesOk(addMinutes.value)) return hint(`걸리는 시간은 1~${MAX_ITEM_MINUTES}분으로 적거나 비워 두세요.`, addMinutes);
    const problem = onAdd(content, addMinutes.value);
    if (problem) return hint(problem, addContent);
    dayPanel.querySelector('.add-content')?.focus(); // 다시 그린 칸에서 이어서 다음 할 일을 바로 적을 수 있게
    return undefined;
  };
  addContent.addEventListener('keydown', (event) => {
    if (event.key !== 'Enter' || event.isComposing) return; // 한글 조합 중의 엔터는 글자 확정이라 넘긴다
    event.preventDefault();
    addMinutes.focus(); // 할 일 칸에서 엔터 → 시간 칸으로
  });
  addMinutes.addEventListener('input', () => { addMinutes.value = digitsOnly(addMinutes.value); });
  addMinutes.addEventListener('keydown', (event) => {
    if (event.key !== 'Enter' || event.isComposing) return;
    event.preventDefault();
    addItem(); // 시간 칸에서 엔터 → 추가
  });
  addButton.addEventListener('click', addItem);
  return addContent;
}

function renderDayPanel() {
  dayPanel.replaceChildren();
  if (isMulti()) {
    renderMultiPanel(); // 여러 날을 골랐으면 "여러 날 함께 고치기" (12-5)
    return;
  }
  const k = currentCycle;
  const pos = currentPos;
  const dayNo = dayNoOf(k, pos);
  const day = cycleContent(k)[pos];          // 보여 줄 때는 이어받은 내용을 그대로 읽고
  const editableDay = () => editableCycle(k)[pos]; // 고칠 때만 이 사이클을 "따로 적은 사이클"로 만든다
  const isWeek = state.scheduleType === 'WEEK';

  // 머리: 날 이름 + 쉬는 날 + 앞 날과 같게
  const panelHead = el('div', 'day-panel-head');
  const titleBox = el('div');
  // "매일 같게"에서 아직 바꾼 날이 없으면 여기 적은 것이 곧 매일 할 일
  const everyday = state.cycleDays === 1 && cycleCount() > 1 && k === 0 && !hasCustomAfterFirst();
  let titleText = `${dayNo}일차`;
  if (isWeek) titleText = `${WEEKDAYS[pos]}요일`;
  else if (everyday) titleText = '매일 할 일';
  titleBox.append(el('h3', 'day-panel-title', titleText));
  let subText = '';
  if (isWeek) subText = `${cycleName(k)} · ${dayNo}일차`;
  else if (state.cycleDays > 1 && cycleCount() > 1) subText = `${cycleName(k)}의 ${pos + 1}번째 날`;
  if (subText) titleBox.append(el('p', 'day-panel-sub', subText));

  const tools = el('div', 'day-panel-tools');
  const restLabel = el('label', 'switch');
  const restBox = el('input');
  restBox.type = 'checkbox';
  restBox.checked = day.rest;
  restBox.disabled = dayNo === 1; // 1일차는 쉬는 날이 될 수 없다 (서버 규칙과 같음)
  if (dayNo === 1) restLabel.title = '첫날은 쉬는 날로 둘 수 없어요';
  restBox.addEventListener('change', () => {
    editableDay().rest = restBox.checked;
    afterEdit();
    renderDayPanel();
  });
  restLabel.append(restBox, el('span', 'switch-text', '쉬는 날'));
  tools.append(restLabel);
  if (dayNo > 1) {
    const copyPrev = el('button', 'btn btn-small btn-quiet', '앞 날과 같게');
    copyPrev.type = 'button';
    copyPrev.setAttribute('aria-label', `${dayNo - 1}일차와 같게 채우기`);
    copyPrev.addEventListener('click', () => {
      const source = dayAt(dayNo - 1);
      if (hasContent(day) && !sameDay(day, source) && !confirm('앞 날과 같게 바꿀까요? 지금 적어 둔 내용은 바뀌어요.')) return;
      editableCycle(k)[pos] = cloneDay(source);
      afterEdit();
      renderDayPanel();
    });
    tools.append(copyPrev);
  }
  panelHead.append(titleBox, tools);
  dayPanel.append(panelHead);

  if (day.rest) {
    dayPanel.append(el('p', 'rest-note', '쉬는 날이에요.'),
      el('p', 'hint rest-hint', '체크 없이 지나가고 달성률에서도 빠져요.'));
    return;
  }

  // 할 일 추가 칸
  const full = day.items.length >= MAX_ITEMS;
  const addContent = appendAddRow('+ 추가', (content, minutes) => {
    editableDay().items.push({ content, minutes });
    afterEdit();
    renderDayPanel();
    return null;
  }, full ? `하루 할 일은 ${MAX_ITEMS}개까지 적을 수 있어요.` : null);

  // 적은 할 일 (그 자리에서 고치기·빼기)
  const total = el('p', 'day-total');
  const refreshTotal = () => {
    const current = cycleContent(k)[pos];
    const minutes = dayMinutes(current);
    const untimed = untimedCount(current);
    total.hidden = minutes === 0; // 시간을 하나도 안 적었으면 합계를 보여 주지 않는다
    total.replaceChildren(el('span', null, '이날 합계 '), el('strong', null, formatMinutes(minutes)));
    if (untimed > 0) total.append(el('span', 'muted', ` · 시간 미정 ${untimed}개`));
    total.classList.toggle('is-over', minutes > MINUTES_PER_DAY);
    if (minutes > MINUTES_PER_DAY) total.append(el('span', 'over-note', ' · 하루(24시간)를 넘어요'));
  };

  if (day.items.length === 0) {
    dayPanel.append(el('p', 'empty-day', '아직 할 일이 없어요.'));
    return; // 할 일이 없으면 합계(0분)는 보여 주지 않는다
  }
  const list = el('ol', 'task-list');
  day.items.forEach((item, index) => {
    const row = el('li', 'task-row');
    const markRow = () => { // 비어 있는 칸만 빨간 펜으로 (저장할 때 서버가 다시 검사)
      const current = cycleContent(k)[pos].items[index];
      row.classList.toggle('bad-content', current.content.trim() === '');
      row.classList.toggle('bad-minutes', !minutesOk(current.minutes)); // 비어 있는 것은 괜찮다 (시간 미정)
    };
    const content = el('input', 'task-content');
    Object.assign(content, { type: 'text', maxLength: 60, value: item.content, autocomplete: 'off' });
    content.setAttribute('aria-label', `${index + 1}번째 할 일`);
    const minutesBox = el('label', 'minutes-box');
    const minutes = el('input', 'task-minutes');
    Object.assign(minutes, { type: 'text', inputMode: 'numeric', maxLength: 3, value: item.minutes, placeholder: '선택' });
    minutes.setAttribute('aria-label', `${index + 1}번째 할 일 걸리는 시간(분, 모르면 비워 두기)`);
    minutesBox.append(minutes, el('span', null, '분'));
    const remove = el('button', 'icon-button', '×');
    remove.type = 'button';
    remove.setAttribute('aria-label', `${index + 1}번째 할 일 빼기`);

    content.addEventListener('input', () => {
      editableDay().items[index].content = content.value;
      markRow();
      afterEdit();
    });
    minutes.addEventListener('input', () => {
      minutes.value = digitsOnly(minutes.value);
      editableDay().items[index].minutes = minutes.value;
      markRow();
      refreshTotal();
      afterEdit();
    });
    content.addEventListener('keydown', (event) => {
      if (event.key !== 'Enter' || event.isComposing) return;
      event.preventDefault();
      minutes.focus();
    });
    minutes.addEventListener('keydown', (event) => {
      if (event.key !== 'Enter' || event.isComposing) return;
      event.preventDefault();
      addContent.focus();
    });
    remove.addEventListener('click', () => {
      editableDay().items.splice(index, 1);
      afterEdit();
      renderDayPanel();
    });
    row.append(el('span', 'task-no', String(index + 1)), content, minutesBox, remove);
    list.append(row);
    markRow();
  });
  dayPanel.append(list);
  refreshTotal();
  dayPanel.append(total);
}

// ───────── ④ 여러 날 함께 고치기 (12/8 2차, 12-5) ─────────
/**
 * 고른 날들의 할 일을 (내용, 걸리는 시간)이 같은 것끼리 묶는다 → 묶음 하나를 고치면 그 날들 모두 바뀐다.
 * 묶음 = {content, minutes, refs: [{pos, index}]} (refs: 어느 날의 몇 번째 할 일인지).
 * 같은 날에 같은 할 일이 두 번 있으면 두 묶음으로 나뉜다 → 한 묶음에는 날마다 하나씩만 있다
 */
function groupItems(k, positions) {
  const content = cycleContent(k);
  const groups = new Map();
  for (const pos of positions) {
    const seen = new Map(); // 이날 같은 할 일이 몇 번째로 나왔는지
    content[pos].items.forEach((item, index) => {
      const same = `${item.content.trim()}\u0000${item.minutes}`;
      const nth = (seen.get(same) ?? 0) + 1;
      seen.set(same, nth);
      const key = `${same}\u0000${nth}`;
      if (!groups.has(key)) groups.set(key, { content: item.content, minutes: item.minutes, refs: [] });
      groups.get(key).refs.push({ pos, index });
    });
  }
  const all = [...groups.values()];
  // 고른 날 모두에 있는 할 일을 위에, 일부 날에만 있는 할 일을 아래에
  return [...all.filter((g) => g.refs.length === positions.length), ...all.filter((g) => g.refs.length < positions.length)];
}

/** 여러 날 편집 칸의 알림 줄 (다시 그린 뒤에 적는다) */
function showMultiNote(text) {
  const note = dayPanel.querySelector('.multi-note');
  if (note) note.textContent = text;
}

function renderMultiPanel() {
  const k = currentCycle;
  const list = selectedList();
  const content = cycleContent(k);
  const workDays = list.filter((pos) => !content[pos].rest);
  const restDays = list.filter((pos) => content[pos].rest);
  const label = daysText(k, list);

  // 머리: 고른 날 + 모두 쉬는 날 + 고른 날 풀기
  const panelHead = el('div', 'day-panel-head');
  const titleBox = el('div');
  const title = el('h3', 'day-panel-title', label);
  if (label.length > 9) title.classList.add('is-long'); // "1·3·5·7·9·11일차"처럼 길면 글자를 줄인다
  titleBox.append(title, el('p', 'day-panel-sub',
    `${list.length}일을 함께 고쳐요${cycleCount() > 1 ? ` · ${cycleName(k)}` : ''}`));

  const tools = el('div', 'day-panel-tools');
  const restLabel = el('label', 'switch');
  const restBox = el('input');
  restBox.type = 'checkbox';
  // 쉬는 날이 섞여 있으면 반만 켜진 모양. 이때 누르면 "모두 할 일 있는 날"로 (1일차가 섞여 있으면 "모두 쉬는 날"로는 못 가서 거기 갇히지 않게)
  restBox.checked = restDays.length > 0;
  restBox.indeterminate = workDays.length > 0 && restDays.length > 0;
  restBox.addEventListener('change', () => {
    const cycle = editableCycle(k);
    let keptFirst = false;
    for (const pos of list) {
      if (restBox.checked && dayNoOf(k, pos) === 1) { // 1일차는 쉬는 날이 될 수 없다 (서버 규칙과 같음)
        keptFirst = true;
        continue;
      }
      cycle[pos].rest = restBox.checked;
    }
    afterEdit();
    renderDayPanel();
    if (keptFirst) showMultiNote('1일차는 첫날이라 쉬는 날로 둘 수 없어서 빼고 바꿨어요.');
  });
  restLabel.append(restBox, el('span', 'switch-text', '모두 쉬는 날'));
  const release = el('button', 'btn btn-small btn-quiet', '고른 날 풀기');
  release.type = 'button';
  release.setAttribute('aria-label', `고른 날을 풀고 ${daysText(k, [currentPos])}만 보기`);
  release.addEventListener('click', () => {
    pickMode = false;
    selectOnly(currentPos); // 마지막으로 누른 날 하나만 남긴다
    afterSelect(currentPos);
  });
  tools.append(restLabel, release);
  panelHead.append(titleBox, tools);
  const note = el('p', 'multi-note');
  note.setAttribute('aria-live', 'polite');
  dayPanel.append(panelHead, note);

  if (workDays.length === 0) {
    dayPanel.append(el('p', 'rest-note', '고른 날이 모두 쉬는 날이에요.'),
      el('p', 'hint rest-hint', '체크 없이 지나가고 달성률에서도 빠져요.'));
    return;
  }

  // 고른 날 모두에 추가: 쉬는 날과 할 일이 15개 찬 날은 빼고 넣고, 뺀 날을 알려 준다
  const addContent = appendAddRow('+ 고른 날에 추가', (text, minutes) => {
    const now = cycleContent(k);
    const targets = workDays.filter((pos) => now[pos].items.length < MAX_ITEMS);
    const fullDays = workDays.filter((pos) => now[pos].items.length >= MAX_ITEMS);
    if (targets.length === 0) return `고른 날 모두 할 일이 ${MAX_ITEMS}개라 더 넣을 수 없어요.`;
    const cycle = editableCycle(k); // 이 사이클부터 바뀐 내용으로 이어진다
    for (const pos of targets) cycle[pos].items.push({ content: text, minutes });
    afterEdit();
    renderDayPanel();
    showMultiNote(`${daysText(k, targets)}에 "${text}"${particle(text, '을', '를')} 넣었어요.`
      + (fullDays.length > 0 ? ` ${josa(daysText(k, fullDays), '은', '는')} 할 일이 ${MAX_ITEMS}개라 뺐어요.` : ''));
    return null;
  });
  if (restDays.length > 0) {
    dayPanel.append(el('p', 'hint multi-rest-hint', `${josa(daysText(k, restDays), '은', '는')} 쉬는 날이라 할 일을 넣지 않아요.`));
  }

  const groups = groupItems(k, workDays);
  if (groups.length === 0) {
    dayPanel.append(el('p', 'empty-day', '아직 할 일이 없어요. 적으면 고른 날 모두에 들어가요.'));
    return;
  }
  dayPanel.append(el('p', 'group-caption', '고치거나 빼면 표시된 날이 모두 함께 바뀌어요.'));
  const listBox = el('ol', 'task-list');
  for (const group of groups) {
    const everyDay = group.refs.length === workDays.length;
    const where = everyDay ? '고른 날 모두' : daysText(k, group.refs.map((ref) => ref.pos));
    const row = el('li', 'task-row group-row');
    /** 묶음의 할 일을 그 날들 모두에서 바꾼다 (처음 고칠 때 이 사이클이 "따로 적은 사이클"이 됨) */
    const update = (field, value) => {
      const cycle = editableCycle(k);
      for (const ref of group.refs) cycle[ref.pos].items[ref.index][field] = value;
    };
    const markRow = () => {
      const first = group.refs[0];
      const current = cycleContent(k)[first.pos].items[first.index];
      row.classList.toggle('bad-content', current.content.trim() === '');
      row.classList.toggle('bad-minutes', !minutesOk(current.minutes));
    };

    const main = el('div', 'group-main');
    const contentInput = el('input', 'task-content');
    Object.assign(contentInput, { type: 'text', maxLength: 60, value: group.content, autocomplete: 'off' });
    contentInput.setAttribute('aria-label', `할 일 (${where})`);
    main.append(contentInput, el('span', everyDay ? 'group-days is-all' : 'group-days', where));
    const minutesBox = el('label', 'minutes-box');
    const minutesInput = el('input', 'task-minutes');
    Object.assign(minutesInput, { type: 'text', inputMode: 'numeric', maxLength: 3, value: group.minutes, placeholder: '선택' });
    minutesInput.setAttribute('aria-label', `걸리는 시간(분, 모르면 비워 두기) (${where})`);
    minutesBox.append(minutesInput, el('span', null, '분'));
    const remove = el('button', 'icon-button', '×');
    remove.type = 'button';
    remove.setAttribute('aria-label', `${group.content.trim() || '빈 할 일'} 빼기 (${where})`);

    contentInput.addEventListener('input', () => {
      update('content', contentInput.value);
      markRow();
      afterEdit();
    });
    minutesInput.addEventListener('input', () => {
      minutesInput.value = digitsOnly(minutesInput.value);
      update('minutes', minutesInput.value);
      markRow();
      afterEdit();
    });
    contentInput.addEventListener('keydown', (event) => {
      if (event.key !== 'Enter' || event.isComposing) return;
      event.preventDefault();
      minutesInput.focus();
    });
    minutesInput.addEventListener('keydown', (event) => {
      if (event.key !== 'Enter' || event.isComposing) return;
      event.preventDefault();
      addContent.focus();
    });
    remove.addEventListener('click', () => {
      const first = group.refs[0];
      const removed = cycleContent(k)[first.pos].items[first.index].content.trim(); // 방금 고친 글자일 수 있어서 지금 값을 읽는다
      const cycle = editableCycle(k);
      // 한 묶음은 날마다 하나뿐이라, 날마다 그 번호 하나를 지워도 다른 번호가 꼬이지 않는다
      for (const ref of group.refs) cycle[ref.pos].items.splice(ref.index, 1);
      afterEdit();
      renderDayPanel();
      showMultiNote(removed
        ? `${where}에서 "${removed}"${particle(removed, '을', '를')} 뺐어요.`
        : `${where}에서 빈 할 일을 뺐어요.`);
    });
    row.append(el('span', 'task-no', '•'), main, minutesBox, remove);
    listBox.append(row);
    markRow();
  }
  dayPanel.append(listBox);
}

// ───────── 저장 줄 요약·안내 ─────────
function renderSummary() {
  const parts = [];
  const category = CATEGORIES.find(([value]) => value === selectedCategory());
  parts.push(category ? category[1] : '분야 고르기 전');
  parts.push(periodText(state)); // "8주" 또는 "30일" (목록 카드와 같은 표시)
  if (state.scheduleType === 'DAYS' && state.cycleDays > 1 && cycleCount() > 1) parts.push(`${state.cycleDays}일 사이클`);
  const days = expandedDays();
  const workDays = days.filter((day) => !day.rest);
  const total = workDays.reduce((sum, day) => sum + dayMinutes(day), 0);
  // 하루 시간 = 할 일 있는 날 합의 평균(올림). 서버도 같은 방법으로 계산해 목록 거르기에 쓴다
  if (total > 0) parts.push(`하루 약 ${formatMinutes(Math.ceil(total / workDays.length))}`);
  const restDays = days.length - workDays.length;
  if (restDays > 0) parts.push(`쉬는 날 ${restDays}일`);
  summaryText.replaceChildren(el('span', null, parts.join(' · ')));
  const emptyDays = workDays.filter((day) => day.items.length === 0).length;
  if (emptyDays > 0) summaryText.append(el('span', 'save-todo', `아직 빈 날 ${emptyDays}일`));
}

function renderMissingNotice() {
  const bad = expandedDays().some(hasBadItem);
  missingNotice.hidden = !bad;
  if (bad) missingNotice.textContent = '고칠 칸이 있어요. "채울 칸 있음" 날을 눌러 고쳐 주세요.';
}

function renderTasks() {
  renderMissingNotice();
  renderCycleNav();
  renderPickBar();
  renderCells();
  renderDayPanel();
}

function renderAll() {
  renderPeriod();
  renderTasks();
  renderSummary();
}

/** 할 일을 고친 뒤: 나가기 경고 켜기 + 칸 요약·사이클 안내·저장 줄을 새로 그린다 (입력 중인 칸은 그대로 둬서 커서가 유지됨) */
function afterEdit() {
  dirty = true;
  hideError(errorBox); // 고치기 시작했으면 지난 저장 실패 안내는 치운다 (저장하면 서버가 다시 검사)
  dropSameCycles();
  renderMissingNotice();
  renderCycleNav();
  renderCells();
  renderSummary();
}

/** 기간·사이클·방식을 바꾼 뒤: 보던 자리를 새 범위에 맞추고 전부 다시 그린다 */
function afterStructureChange() {
  dirty = true;
  hideError(errorBox);
  currentCycle = Math.min(currentCycle, cycleCount() - 1);
  // 사이클 길이·방식이 바뀌면 자리 번호의 뜻이 달라지므로 여러 날 고르기를 풀고 한 날만 남긴다
  selectOnly(Math.min(currentPos, daysInCycle(currentCycle) - 1));
  if (state.cycleDays === 1) pickMode = false;
  jumpNote.hidden = true;
  renderAll();
}

// ───────── 입력 칸 ─────────
let dirty = false; // 저장하지 않은 변경이 있는지 (나갈 때 확인)
const updateCounts = () => {
  titleCount.textContent = `${titleInput.value.length}/40`;
  descCount.textContent = `${descInput.value.length}/200`;
};
titleInput.addEventListener('input', () => { updateCounts(); dirty = true; hideError(errorBox); });
descInput.addEventListener('input', () => { updateCounts(); dirty = true; hideError(errorBox); });
categoryGroup.addEventListener('change', () => {
  dirty = true;
  hideError(errorBox);
  renderSummary();
  const addContent = dayPanel.querySelector('.add-content');
  if (addContent) addContent.placeholder = `할 일 (예: ${TASK_EXAMPLES[selectedCategory()] ?? '영어 단어 50개'})`;
});
window.addEventListener('beforeunload', (event) => {
  if (!dirty) return;
  event.preventDefault(); // 저장하지 않고 나가려 하면 브라우저가 한 번 묻는다
  event.returnValue = ''; // 예전 브라우저용
});

// ───────── 저장 ─────────
/** 서버에 보낼 본문: 사이클을 기간만큼 펼쳐 일차별로 보낸다. 쉬는 날은 할 일 없이 */
function requestBody() {
  return {
    title: titleInput.value.trim(),
    description: descInput.value.trim(),
    category: selectedCategory(),
    scheduleType: state.scheduleType,
    durationDays: state.durationDays,
    cycleDays: state.cycleDays,
    days: expandedDays().map((day) => ({
      rest: day.rest,
      items: day.rest ? [] : day.items.map((item) => ({
        content: item.content.trim(),
        minutes: item.minutes === '' ? null : Number(item.minutes),
      })),
    })),
  };
}

/** 서버가 알려 준 틀린 곳으로 데려간다. "57일차 …"면 그 날의 내용을 가진 사이클을 연다 */
function revealError(message) {
  const dayMatch = /(\d+)일차/.exec(message);
  if (dayMatch && Number(dayMatch[1]) <= state.durationDays) {
    const dayNo = Number(dayMatch[1]);
    const k = Math.floor((dayNo - 1) / state.cycleDays);
    currentCycle = sourceOf(k); // 앞 사이클을 이어받는 날이면 내용을 가진 사이클에서 고쳐야 한다
    selectOnly((dayNo - 1) % state.cycleDays); // 틀린 날 하나만 열어서 몇 번째 할 일인지 바로 보이게
    renderTasks();
    if (currentCycle !== k) {
      jumpNote.textContent = `${dayNo}일차는 ${cycleName(currentCycle)}의 내용을 이어받아요. 여기서 고치면 돼요.`;
      jumpNote.hidden = false;
    }
    taskSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
    const itemMatch = /(\d+)번째 할 일/.exec(message);
    const row = itemMatch ? dayPanel.querySelectorAll('.task-row')[Number(itemMatch[1]) - 1] : null;
    row?.querySelector(message.includes('시간') ? '.task-minutes' : '.task-content')?.focus({ preventScroll: true });
    return;
  }
  let target = null;
  if (message.includes('이름')) target = nameSection;
  else if (message.includes('분야')) target = categorySection;
  else if (message.includes('기간') || message.includes('사이클')) target = periodSection;
  else if (message.includes('설명')) target = tipSection;
  target?.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

saveButton.addEventListener('click', async () => {
  hideError(errorBox);
  try {
    const body = requestBody();
    const saved = await withPending(saveButton, '저장하는 중…', () => (routine
      ? api(`/api/routines/${routine.id}`, { method: 'PUT', body })
      : api('/api/routines', { method: 'POST', body })));
    dirty = false;
    location.href = `/routine.html?id=${saved.id}`;
  } catch (error) {
    if (redirectIfLoggedOut(error)) return;
    showError(errorBox, error.message);
    revealError(error.message);
  }
});

updateCounts();
renderAll();
