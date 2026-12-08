// 플래너 한 쪽 그리기: 왼쪽은 10분 단위 타임테이블(형광펜 칸), 오른쪽은 그날의 체크리스트
// 첫 화면·로그인 화면의 예시 그림, 루틴 상세의 일차별 쪽, 도전 화면의 오늘 체크리스트가 모두 이 모양을 쓴다.

import { el } from './api.js';

const FIRST_HOUR = 6;   // 06시부터
const LAST_HOUR = 23;   // 23시 칸까지
const CELLS_PER_HOUR = 6; // 10분 단위
const COLORS = ['yellow', 'mint', 'lavender', 'peach'];

/** "07:30" → 450 (분) */
function toMinutes(time) {
  const [hour, minute] = time.split(':').map(Number);
  return hour * 60 + minute;
}

/** 타임테이블: 시간 줄마다 10분 칸 6개. blocks({start, end, color}, 분 단위)가 차지하는 칸을 형광펜 색으로 칠한다 */
function renderTimetable(blocks) {
  const table = el('div', 'timetable');
  table.setAttribute('aria-hidden', 'true'); // 시간은 체크리스트에 글자로 있으므로 그림은 화면 읽기에서 뺀다
  for (let hour = FIRST_HOUR; hour <= LAST_HOUR; hour += 1) {
    table.append(el('span', 'timetable-hour', String(hour).padStart(2, '0')));
    for (let cell = 0; cell < CELLS_PER_HOUR; cell += 1) {
      const cellStart = hour * 60 + cell * 10;
      const block = blocks.find((b) => b.start <= cellStart && cellStart < b.end);
      const span = el('span', 'timetable-cell');
      if (block) {
        span.dataset.color = block.color;
        span.style.setProperty('--row', String(hour - FIRST_HOUR)); // 위에서부터 차례로 칠해지는 효과의 순서
      }
      table.append(span);
    }
  }
  return table;
}

/**
 * 첫 화면 예시용 플래너 (시작·끝 시각이 있는 예시 데이터)
 * @param {{title: string, items: {start: string, end: string, text: string, color: string, checked?: boolean}[]}} routine
 * @param {{showChecklist?: boolean, note?: string}} options
 */
export function renderPlannerPage(routine, { showChecklist = true, note } = {}) {
  const page = el('div', 'planner-page');
  page.append(el('p', 'planner-title', routine.title));

  const body = el('div', 'planner-body');
  body.append(renderTimetable(routine.items.map((it) => ({
    start: toMinutes(it.start), end: toMinutes(it.end), color: it.color,
  }))));

  if (showChecklist) {
    const list = el('ul', 'checklist');
    for (const item of routine.items) {
      const row = el('li', item.checked ? 'checklist-item is-checked' : 'checklist-item');
      row.dataset.color = item.color;
      row.append(el('span', 'checkbox'), el('time', 'checklist-time', item.start), el('span', 'checklist-text', item.text));
      list.append(row);
    }
    body.append(list);
  }
  page.append(body);

  if (note) page.append(el('p', 'planner-note', note));
  return page;
}

/**
 * 실제 루틴의 하루(일차) 한 쪽. 할 일에는 시작 시각만 있으므로(없을 수도 있음),
 * 타임테이블에는 다음 할 일 시각까지(최대 1시간) 칠한다. 시각이 있는 할 일이 없으면 체크리스트만 보여 준다.
 *
 * @param {{title: string, rest?: boolean, items: {id?: number, startTime?: string, content: string, checked?: boolean}[]}} day
 * @param {{note?: string, onToggle?: (item, checked: boolean, input: HTMLInputElement) => void, disabled?: boolean}} options
 *        onToggle이 있으면 체크 칸을 눌러 바꿀 수 있다 (도전 화면의 오늘 일차)
 */
export function renderDayPage(day, { note, onToggle, disabled = false } = {}) {
  const page = el('div', 'planner-page planner-day');
  page.append(el('p', 'planner-title', day.title));

  if (day.rest) {
    page.classList.add('is-rest');
    page.append(el('p', 'planner-rest', '쉬는 날'));
    if (note) page.append(el('p', 'planner-note', note));
    return page;
  }

  // 할 일마다 형광펜 색을 차례로 정한다 (체크리스트 시각 밑줄과 타임테이블 칸이 같은 색)
  const items = day.items.map((item, index) => ({ ...item, color: COLORS[index % COLORS.length] }));
  const timed = items.filter((item) => item.startTime)
    .map((item) => ({ ...item, start: toMinutes(item.startTime) }))
    .sort((a, b) => a.start - b.start);
  const blocks = timed.map((item, index) => {
    const next = timed[index + 1]?.start ?? item.start + 60;
    return { start: item.start, end: Math.max(item.start + 10, Math.min(next, item.start + 60)), color: item.color };
  });

  const body = el('div', timed.length > 0 ? 'planner-body' : 'planner-body is-list-only');
  if (timed.length > 0) body.append(renderTimetable(blocks));

  const list = el('ul', 'checklist');
  for (const item of items) {
    const row = el('li', item.checked ? 'checklist-item is-checked' : 'checklist-item');
    row.dataset.color = item.color;
    const time = el('time', 'checklist-time', item.startTime ?? '');
    const text = el('span', 'checklist-text', item.content);

    if (onToggle) {
      // 눌러서 체크할 수 있는 칸: label로 감싸서 글자를 눌러도 체크된다
      const label = el('label', 'checklist-label');
      const input = el('input', 'checkbox');
      input.type = 'checkbox';
      input.checked = Boolean(item.checked);
      input.disabled = disabled;
      input.addEventListener('change', () => {
        row.classList.toggle('is-checked', input.checked);
        onToggle(item, input.checked, input);
      });
      label.append(input, time, text);
      row.append(label);
    } else {
      const box = el('span', 'checkbox');
      row.append(box, time, text);
    }
    list.append(row);
  }
  body.append(list);
  page.append(body);

  if (note) page.append(el('p', 'planner-note', note));
  return page;
}

/**
 * 완료 기준(체크 70% 이상, 올림)까지 남은 개수를 알려 주는 문장.
 * 0.7을 곱하면 소수 오차가 생길 수 있어서(10 × 0.7 = 7.000000000000001) 정수 계산(× 7 ÷ 10)을 쓴다.
 */
export function progressNote(items) {
  const total = items.length;
  const checked = items.filter((item) => item.checked).length;
  const required = Math.ceil((total * 7) / 10);
  const remaining = required - checked;
  return remaining > 0
    ? `${total}개 중 ${checked}개 체크, ${remaining}개만 더 하면 오늘 완료!`
    : `${total}개 중 ${checked}개 체크, 오늘 일차 완료!`;
}

/** 첫 화면·로그인 화면 예시용 루틴 (실제 사용자 데이터 아님) */
export const SAMPLE_ROUTINES = {
  toeic: {
    title: '토익 2주 플랜 · 3일차',
    items: [
      { start: '06:30', end: '07:00', text: '단어 50개 외우기', color: 'yellow', checked: true },
      { start: '07:30', end: '08:20', text: 'LC 파트2 25문항', color: 'mint', checked: true },
      { start: '12:30', end: '13:00', text: '점심 먹고 단어 복습', color: 'lavender', checked: true },
      { start: '19:00', end: '20:00', text: 'RC 파트5 30문항', color: 'peach', checked: false },
      { start: '21:30', end: '22:00', text: '오답 노트 정리', color: 'yellow', checked: false },
    ],
  },
  workout: {
    title: '맨몸 운동 30일 · 12일차',
    items: [
      { start: '07:00', end: '07:20', text: '스쿼트 3세트', color: 'mint' },
      { start: '07:20', end: '07:40', text: '푸시업 3세트', color: 'peach' },
      { start: '18:30', end: '19:10', text: '걷기 40분', color: 'yellow' },
      { start: '22:00', end: '22:20', text: '스트레칭', color: 'lavender' },
    ],
  },
};
