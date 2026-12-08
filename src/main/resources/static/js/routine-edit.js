// 루틴 작성·수정 화면
// 긴 루틴(최대 365일)도 쉽게 채우도록: 일차 띠에서 마우스로 끌어 구간(예: 1~5일차)을 고르고 "끝까지 반복",
// 또는 첫 칸 클릭 → 마지막 칸 Shift+클릭, 또는 구간 번호 직접 입력. 반복·복사는 화면에서만 하고 서버에는 일차별로 보낸다.
// 입력 규칙(글자 수, 일차 수, 쉬는 날 위치 등)은 서버가 검사하고, 틀리면 "2일차: …"처럼 위치를 알려 준다.
import { api, el, hideError, param, redirectIfLoggedOut, requireUser, showError, withPending } from './api.js';
import { CATEGORIES, showPageMessage } from './ui.js';

const MAX_DAYS = 365;
const MAX_ITEMS = 15;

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

// ───────── 화면 상태 ─────────
/** 일차마다 {rest, items: [{startTime, content}]}. 쉬는 날로 바꿔도 적어 둔 할 일은 기억해 둔다(보낼 때만 뺌) */
const emptyItem = () => ({ startTime: '', content: '' });
const emptyDay = () => ({ rest: false, items: [emptyItem()] });
const cloneDay = (day) => ({ rest: day.rest, items: day.items.map((item) => ({ ...item })) });
const filledItems = (day) => day.items.filter((item) => item.content.trim() !== '');
const hasContent = (day) => day.rest || filledItems(day).length > 0;

let days = routine
  ? routine.days.map((day) => ({
    rest: day.rest,
    items: day.rest ? [emptyItem()] : day.items.map((item) => ({ startTime: item.startTime ?? '', content: item.content })),
  }))
  : Array.from({ length: 7 }, emptyDay);
let current = 1;                       // 지금 고치는 일차
let range = { from: 1, to: 1 };        // 고른 구간
let anchor = 1;                        // Shift+클릭·끌기의 시작 일차
let dirty = false;                     // 저장하지 않은 변경이 있는지 (나갈 때 확인)

// ───────── 화면 그리기 ─────────
// 일차를 바꿀 때마다 아래 편집 칸이 다시 그려지며 높이가 바뀐다. 브라우저의 스크롤 고정(scroll anchoring)이
// 아래쪽 요소를 기준으로 화면을 옮기면 누르고 있던 일차 띠가 마우스 밑에서 움직이므로 이 화면에서는 끈다
document.documentElement.style.overflowAnchor = 'none';
main.replaceChildren();
document.title = `${routine ? '루틴 수정' : '루틴 만들기'} - 루틴 스왑`;
const head = el('div', 'page-head');
const headText = el('div');
headText.append(el('h1', 'page-title', routine ? '루틴 수정' : '루틴 만들기'),
  el('p', 'page-sub', routine
    ? '이미 시작한 도전은 시작할 때의 할 일을 그대로 써서, 고쳐도 영향을 받지 않아요.'
    : '목표 하나를 정해 며칠 동안 무엇을 할지 일차별로 적어 주세요. 저장하면 바로 공개되고, 루틴 화면에서 비공개로 바꿀 수 있어요.'));
head.append(headText);
main.append(head);

const errorBox = el('div', 'form-error inline');
errorBox.setAttribute('role', 'alert');
errorBox.tabIndex = -1;
errorBox.hidden = true;

const form = el('form', 'edit-form');
form.noValidate = true; // 형식 검사는 서버가 하고 이유를 알려 준다
main.append(errorBox, form);

/** 입력 칸 하나 (label + input) */
function field(labelText, control, { hint, wide = false } = {}) {
  const box = el('div', wide ? 'field wide' : 'field');
  const label = el('label', null, labelText);
  label.htmlFor = control.id;
  box.append(label, control);
  if (hint) box.append(el('p', 'hint', hint));
  return box;
}

function input(id, type, value, attrs = {}) {
  const node = el(type === 'textarea' ? 'textarea' : 'input');
  node.id = id;
  node.name = id;
  if (type !== 'textarea') node.type = type;
  node.value = value ?? '';
  Object.assign(node, attrs);
  return node;
}

const basics = el('div', 'edit-basics');
const titleInput = input('title', 'text', routine?.title, { maxLength: 40 });
const goalInput = input('goal', 'text', routine?.goal, { maxLength: 60, placeholder: '예: 2주 안에 토익 단어 700개 끝내기' });
const descInput = input('description', 'textarea', routine?.description, { maxLength: 200, rows: 3 });
const categorySelect = el('select');
categorySelect.id = 'category';
categorySelect.append(Object.assign(el('option', null, '골라 주세요'), { value: '' }));
for (const [value, label] of CATEGORIES) categorySelect.append(Object.assign(el('option', null, label), { value }));
categorySelect.value = routine?.category ?? '';
const durationInput = input('durationDays', 'number', String(days.length), { min: 1, max: MAX_DAYS, inputMode: 'numeric' });
const minutesInput = input('dailyMinutes', 'number', routine ? String(routine.dailyMinutes) : '30',
  { min: 5, max: 1440, inputMode: 'numeric' });

basics.append(
  field('제목', titleInput, { hint: '40자 이하', wide: true }),
  field('한 줄 목표', goalInput, { hint: '60자 이하. 목록 카드에 손글씨로 보여요.', wide: true }),
  field('설명 (선택)', descInput, { hint: '200자 이하', wide: true }),
  field('분야', categorySelect),
  field('하루 예상 시간 (분)', minutesInput, { hint: '5분~1440분' }),
  field('기간 (일)', durationInput, {
    hint: '1~365일. 바꾸면 아래 일차 띠가 늘거나 줄어요. 도전 기록이 생긴 루틴은 분야와 기간을 바꿀 수 없어요.',
  }),
);
form.append(basics);

// 일차 편집 영역
const daysBox = el('section', 'edit-days');
daysBox.setAttribute('aria-labelledby', 'days-title');
const daysTitle = el('h2', 'section-title', '일차별 할 일');
daysTitle.id = 'days-title';
daysBox.append(daysTitle, el('p', 'page-sub',
  '일차 칸을 눌러 그날 할 일을 적어요. 칸을 마우스로 끌거나(또는 첫 칸 클릭 → 마지막 칸 Shift+클릭) 구간을 고르면 그 구간을 끝까지 반복해 채울 수 있어요. 칸의 숫자는 할 일 개수예요.'));

const strip = el('div', 'day-strip edit-strip');
strip.setAttribute('role', 'group');
strip.setAttribute('aria-label', '일차 고르기');

const tools = el('div', 'strip-tools');
const rangeLabel = el('span', 'range-label');
const fromInput = input('range-from', 'number', '1', { min: 1, className: 'range-input' });
const toInput = input('range-to', 'number', '1', { min: 1, className: 'range-input' });
fromInput.setAttribute('aria-label', '구간 시작 일차');
toInput.setAttribute('aria-label', '구간 끝 일차');
const repeatButton = el('button', 'btn btn-small', '이 구간을 끝까지 반복');
repeatButton.type = 'button';
const allSameButton = el('button', 'btn btn-small btn-secondary', '지금 일차를 모든 일차에');
allSameButton.type = 'button';
const rangeInputs = el('span', 'range-inputs');
rangeInputs.append(el('span', null, '구간'), fromInput, el('span', null, '~'), toInput, el('span', null, '일차'));
tools.append(rangeLabel, rangeInputs, repeatButton, allSameButton);

const editor = el('div', 'day-editor');
daysBox.append(strip, tools, editor);
form.append(daysBox);

const submitRow = el('div', 'edit-submit');
const submitButton = el('button', 'btn', routine ? '수정 저장' : '저장하기');
submitButton.type = 'submit';
const cancel = el('a', 'btn btn-quiet', '취소');
cancel.href = routine ? `/routine.html?id=${routine.id}` : '/my-routines.html';
submitRow.append(submitButton, cancel);
form.append(submitRow);

// ───────── 일차 띠 ─────────
function renderStrip() {
  strip.replaceChildren();
  days.forEach((day, index) => {
    const dayNo = index + 1;
    const cell = el('button', 'day-cell');
    cell.type = 'button';
    cell.dataset.day = String(dayNo);
    const count = filledItems(day).length;
    const box = el('span', 'state-box', day.rest ? '쉼' : String(count));
    if (day.rest) cell.classList.add('is-rest');
    else if (count === 0) cell.classList.add('is-empty');
    if (dayNo >= range.from && dayNo <= range.to && range.to > range.from) cell.classList.add('is-in-range');
    if (dayNo === current) cell.setAttribute('aria-current', 'true');
    cell.setAttribute('aria-label', `${dayNo}일차, ${day.rest ? '쉬는 날' : `할 일 ${count}개`}`);
    cell.append(box, el('span', null, String(dayNo)));
    strip.append(cell);
  });
  updateTools();
}

function updateTools() {
  const n = days.length;
  fromInput.max = String(n);
  toInput.max = String(n);
  fromInput.value = String(range.from);
  toInput.value = String(range.to);
  rangeLabel.textContent = range.to > range.from ? `${range.from}~${range.to}일차 골랐어요` : `${current}일차를 고치는 중`;
  repeatButton.disabled = range.to >= n;
  repeatButton.textContent = range.to >= n
    ? '이 구간을 끝까지 반복'
    : `${range.from === range.to ? range.from : `${range.from}~${range.to}`}일차를 ${range.to + 1}~${n}일차에 반복`;
}

function setRange(a, b) {
  const n = days.length;
  const from = Math.min(Math.max(Math.min(a, b), 1), n);
  const to = Math.min(Math.max(Math.max(a, b), 1), n);
  range = { from, to };
}

function selectDay(dayNo, { extend = false } = {}) {
  if (extend) {
    setRange(anchor, dayNo);
  } else {
    anchor = dayNo;
    setRange(dayNo, dayNo);
    current = dayNo;
    renderEditor();
  }
  renderStrip();
}

// 마우스로 끌어 구간 고르기. 터치는 띠를 옆으로 넘기는 동작과 겹쳐서, 눌러 고르기 + 구간 번호 입력을 쓴다
let dragging = false;
let lastPointerType = '';
strip.addEventListener('pointerdown', (event) => {
  lastPointerType = event.pointerType;
  if (event.pointerType !== 'mouse' || event.button !== 0) return;
  const cell = event.target.closest('.day-cell');
  if (!cell) return;
  event.preventDefault(); // 끄는 동안 글자가 선택되지 않게
  const dayNo = Number(cell.dataset.day);
  if (event.shiftKey) {
    selectDay(dayNo, { extend: true });
  } else {
    selectDay(dayNo);
    dragging = true;
  }
});
window.addEventListener('pointermove', (event) => {
  if (!dragging) return;
  const cell = document.elementFromPoint(event.clientX, event.clientY)?.closest('.edit-strip .day-cell');
  if (!cell) return;
  const dayNo = Number(cell.dataset.day);
  const before = `${range.from}-${range.to}`;
  setRange(anchor, dayNo);
  if (before !== `${range.from}-${range.to}`) renderStrip();
});
window.addEventListener('pointerup', () => { dragging = false; });

// 키보드(Enter·Space, Shift+Enter)와 터치는 click으로 처리한다. 마우스 클릭은 위 pointerdown이 이미 처리함
strip.addEventListener('click', (event) => {
  const cell = event.target.closest('.day-cell');
  if (!cell) return;
  const fromMouse = event.detail !== 0 && lastPointerType === 'mouse';
  if (fromMouse) return;
  selectDay(Number(cell.dataset.day), { extend: event.shiftKey });
});

for (const box of [fromInput, toInput]) {
  box.addEventListener('change', () => {
    const from = Number(fromInput.value) || 1;
    const to = Number(toInput.value) || from;
    anchor = from;
    setRange(from, to);
    renderStrip();
  });
}

// 구간 반복: 6일차 = 1일차, 7일차 = 2일차 … (고른 구간이 1~5일차일 때)
repeatButton.addEventListener('click', () => {
  const { from, to } = range;
  const length = to - from + 1;
  const n = days.length;
  const overwritten = days.slice(to).some(hasContent);
  if (overwritten && !confirm(`${to + 1}~${n}일차에 적어 둔 내용이 ${from}~${to}일차 반복으로 바뀌어요. 계속할까요?`)) return;
  for (let dayNo = to + 1; dayNo <= n; dayNo += 1) {
    const source = from + ((dayNo - (to + 1)) % length);
    days[dayNo - 1] = cloneDay(days[source - 1]);
  }
  markDirty();
  renderStrip();
  renderEditor();
});

allSameButton.addEventListener('click', () => {
  if (!confirm(`모든 일차를 ${current}일차와 같게 바꿀까요? 다른 일차에 적어 둔 내용은 바뀌어요.`)) return;
  const source = days[current - 1];
  days = days.map(() => cloneDay(source));
  markDirty();
  renderStrip();
  renderEditor();
});

// 기간을 바꾸면 일차 띠를 늘리거나 줄인다 (1~365일일 때만. 그 밖의 값은 저장할 때 서버가 안내)
durationInput.addEventListener('change', () => {
  const n = Number(durationInput.value);
  if (!Number.isInteger(n) || n < 1 || n > MAX_DAYS || n === days.length) return;
  if (n < days.length) {
    const removed = days.slice(n).filter(hasContent).length;
    if (removed > 0 && !confirm(`${n + 1}~${days.length}일차에 적어 둔 내용이 지워져요. 계속할까요?`)) {
      durationInput.value = String(days.length);
      return;
    }
    days = days.slice(0, n);
  } else {
    while (days.length < n) days.push(emptyDay());
  }
  current = Math.min(current, n);
  anchor = Math.min(anchor, n);
  setRange(range.from, range.to);
  markDirty();
  renderStrip();
  renderEditor();
});

// ───────── 고른 일차 편집 ─────────
function renderEditor() {
  const day = days[current - 1];
  editor.replaceChildren();

  const top = el('div', 'day-editor-head');
  top.append(el('h3', null, `${current}일차`));
  const actions = el('div', 'button-row');
  const restToggle = el('label', 'check-field');
  const restBox = el('input');
  restBox.type = 'checkbox';
  restBox.checked = day.rest;
  restBox.addEventListener('change', () => {
    day.rest = restBox.checked;
    markDirty();
    renderStrip();
    renderEditor();
  });
  restToggle.append(restBox, document.createTextNode('쉬는 날'));
  actions.append(restToggle);
  if (current > 1) {
    const copyPrev = el('button', 'btn btn-small btn-quiet', `${current - 1}일차 복사해 오기`);
    copyPrev.type = 'button';
    copyPrev.addEventListener('click', () => {
      if (hasContent(day) && !confirm(`${current}일차에 적어 둔 내용이 ${current - 1}일차와 같게 바뀌어요. 계속할까요?`)) return;
      days[current - 1] = cloneDay(days[current - 2]);
      markDirty();
      renderStrip();
      renderEditor();
    });
    actions.append(copyPrev);
  }
  top.append(actions);
  editor.append(top);

  if (day.rest) {
    editor.append(el('p', 'notice', '쉬는 날은 할 일이 없고 달성률 계산에서도 빠져요. 1일차와 마지막 일차는 쉬는 날로 둘 수 없어요.'));
    return;
  }

  const list = el('ol', 'item-rows');
  day.items.forEach((item, index) => {
    const row = el('li', 'item-row');
    const time = el('input');
    time.type = 'time';
    time.value = item.startTime;
    time.setAttribute('aria-label', `${index + 1}번째 할 일 시각 (선택)`);
    time.addEventListener('input', () => { item.startTime = time.value; markDirty(); });
    const content = el('input');
    content.type = 'text';
    content.maxLength = 60;
    content.value = item.content;
    content.placeholder = index === 0 ? '할 일 (예: 단어 50개 외우기)' : '할 일';
    content.setAttribute('aria-label', `${index + 1}번째 할 일`);
    content.addEventListener('input', () => {
      item.content = content.value;
      markDirty();
      updateCell(current);
    });
    const remove = el('button', 'btn btn-small btn-quiet', '빼기');
    remove.type = 'button';
    remove.setAttribute('aria-label', `${index + 1}번째 할 일 빼기`);
    remove.addEventListener('click', () => {
      day.items.splice(index, 1);
      if (day.items.length === 0) day.items.push(emptyItem());
      markDirty();
      renderStrip();
      renderEditor();
    });
    row.append(el('span', 'item-no', String(index + 1)), time, content, remove);
    list.append(row);
  });
  editor.append(list);

  if (day.items.length < MAX_ITEMS) {
    const add = el('button', 'btn btn-small btn-secondary', '+ 할 일 추가');
    add.type = 'button';
    add.addEventListener('click', () => {
      day.items.push(emptyItem());
      renderEditor();
      editor.querySelector('.item-row:last-child input[type="text"]')?.focus();
    });
    editor.append(add);
  }
  editor.append(el('p', 'hint', `하루 할 일은 ${MAX_ITEMS}개까지, 시각은 적지 않아도 돼요. 할 일의 70%를 체크하면 그날 완료예요.`));
}

/** 할 일을 적는 동안에는 띠 전체를 다시 그리지 않고 그 칸 숫자만 바꾼다 (입력 칸 포커스 유지) */
function updateCell(dayNo) {
  const cell = strip.querySelector(`[data-day="${dayNo}"]`);
  if (!cell) return;
  const count = filledItems(days[dayNo - 1]).length;
  cell.querySelector('.state-box').textContent = String(count);
  cell.classList.toggle('is-empty', count === 0);
  cell.setAttribute('aria-label', `${dayNo}일차, 할 일 ${count}개`);
}

function markDirty() {
  dirty = true;
}

for (const control of [titleInput, goalInput, descInput, categorySelect, minutesInput]) {
  control.addEventListener('input', markDirty);
}
window.addEventListener('beforeunload', (event) => {
  if (dirty) event.preventDefault(); // 저장하지 않고 나가려 하면 브라우저가 한 번 묻는다
});

// ───────── 저장 ─────────
form.addEventListener('submit', async (event) => {
  event.preventDefault();
  hideError(errorBox);
  const numberOrNull = (value) => (value.trim() === '' ? null : Number(value));
  const body = {
    title: titleInput.value.trim(),
    description: descInput.value.trim(),
    goal: goalInput.value.trim(),
    category: categorySelect.value || null,
    durationDays: numberOrNull(durationInput.value),
    dailyMinutes: numberOrNull(minutesInput.value),
    // 서버에는 일차별로 펼쳐서 보낸다. 시각도 내용도 비어 있는 줄은 빼고, 쉬는 날은 할 일 없이
    days: days.map((day) => ({
      rest: day.rest,
      items: day.rest ? [] : day.items
        .filter((item) => item.content.trim() !== '' || item.startTime)
        .map((item) => ({ startTime: item.startTime || null, content: item.content.trim() })),
    })),
  };
  try {
    const saved = await withPending(submitButton, '저장하는 중…', () => (routine
      ? api(`/api/routines/${routine.id}`, { method: 'PUT', body })
      : api('/api/routines', { method: 'POST', body })));
    dirty = false;
    location.href = `/routine.html?id=${saved.id}`;
  } catch (error) {
    if (redirectIfLoggedOut(error)) return;
    showError(errorBox, error.message);
    // "3일차: …" 안내면 그 일차를 바로 열어 준다
    const match = /(\d+)일차/.exec(error.message);
    if (match && Number(match[1]) <= days.length) selectDay(Number(match[1]));
  }
});

renderStrip();
renderEditor();
