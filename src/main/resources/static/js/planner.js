// 플래너 한 쪽 그리기: 왼쪽은 시간 칸(10분이 한 칸, 한 줄이 1시간), 오른쪽은 그날의 체크리스트
// 12/8 개편: 몇 시에 할지는 정하지 않는다. 시간 칸은 할 일마다 걸리는 시간만큼 차례로 색칠해서
// "이날 시간을 얼마나 쓰는지"를 한눈에 보여 준다.
// 첫 화면·로그인 화면의 예시 그림, 루틴 상세의 일차별 쪽, 도전 화면의 오늘 체크리스트가 모두 이 모양을 쓴다.

import { el, formatMinutes } from './api.js';

const CELLS_PER_HOUR = 6; // 10분 한 칸 × 6 = 한 줄 1시간
const COLORS = ['yellow', 'mint', 'lavender', 'peach'];

/** 시간 칸: 할 일마다 걸리는 시간(10분 단위로 올림)만큼 그 할 일의 색으로 칠한다 */
function renderTimeGrid(items) {
  const grid = el('div', 'time-grid');
  grid.setAttribute('aria-hidden', 'true'); // 시간은 체크리스트에 글자로 있으므로 그림은 화면 읽기에서 뺀다
  let cells = 0;
  for (const item of items) {
    for (let i = 0; i < Math.ceil(item.minutes / 10); i += 1) {
      const cell = el('span', 'time-cell');
      cell.dataset.color = item.color;
      cell.style.setProperty('--row', String(Math.floor(cells / CELLS_PER_HOUR))); // 위에서부터 차례로 칠해지는 효과의 순서
      grid.append(cell);
      cells += 1;
    }
  }
  while (cells % CELLS_PER_HOUR !== 0) { // 마지막 줄은 빈칸으로 채워 1시간 줄 모양을 맞춘다
    grid.append(el('span', 'time-cell'));
    cells += 1;
  }
  return grid;
}

/**
 * 하루 한 쪽. 할 일마다 색을 차례로 정한다 (체크리스트의 시간 꼬리표와 시간 칸이 같은 색)
 * 걸리는 시간이 있는 할 일이 없으면(12/8 전에 만든 할 일) 체크리스트만 보여 준다.
 */
function buildPage(day, { note, onToggle, disabled = false, className }) {
  const page = el('div', className);
  page.append(el('p', 'planner-title', day.title));

  if (day.rest) {
    page.classList.add('is-rest');
    page.append(el('p', 'planner-rest', '쉬는 날'));
    if (note) page.append(el('p', 'planner-note', note));
    return page;
  }

  const items = day.items.map((item, index) => ({ ...item, color: COLORS[index % COLORS.length] }));
  const timed = items.filter((item) => item.minutes > 0);
  const body = el('div', timed.length > 0 ? 'planner-body' : 'planner-body is-list-only');
  if (timed.length > 0) {
    const total = timed.reduce((sum, item) => sum + item.minutes, 0);
    const side = el('div', 'time-side');
    side.append(renderTimeGrid(timed), el('p', 'time-total', formatMinutes(total)));
    body.append(side);
  }

  const list = el('ul', 'checklist');
  for (const item of items) {
    const row = el('li', item.checked ? 'checklist-item is-checked' : 'checklist-item');
    row.dataset.color = item.color;
    const minutes = el('span', 'checklist-minutes', item.minutes > 0 ? `${item.minutes}분` : '');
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
      label.append(input, minutes, text);
      row.append(label);
    } else {
      row.append(el('span', 'checkbox'), minutes, text);
    }
    list.append(row);
  }
  body.append(list);
  page.append(body);

  if (note) page.append(el('p', 'planner-note', note));
  return page;
}

/**
 * 첫 화면·로그인 화면의 예시 플래너
 * @param {{title: string, items: {content: string, minutes: number, checked?: boolean}[]}} sample
 * @param {{note?: string}} options
 */
export function renderPlannerPage(sample, { note } = {}) {
  return buildPage({ title: sample.title, items: sample.items }, { note, className: 'planner-page' });
}

/**
 * 실제 루틴의 하루(일차) 한 쪽
 * @param {{title: string, rest?: boolean, items: {id?: number, content: string, minutes?: number|null, checked?: boolean}[]}} day
 * @param {{note?: string, onToggle?: (item, checked: boolean, input: HTMLInputElement) => void, disabled?: boolean}} options
 *        onToggle이 있으면 체크 칸을 눌러 바꿀 수 있다 (도전 화면의 오늘 일차)
 */
export function renderDayPage(day, { note, onToggle, disabled = false } = {}) {
  return buildPage(day, { note, onToggle, disabled, className: 'planner-page planner-day' });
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
    ? `${checked}/${total} 체크 · ${remaining}개 더 하면 오늘 완료`
    : `${checked}/${total} 체크 · 오늘 완료!`;
}

/** 첫 화면·로그인 화면 예시용 루틴 (실제 사용자 데이터 아님. "민지"는 예시 인물) */
export const SAMPLE_ROUTINES = {
  // 첫 화면 스위치를 끈 쪽: 평소의 내 하루 (12-7)
  myDay: {
    title: '내 하루 · 평소',
    items: [
      { content: '알람 끄고 다시 자기', minutes: 60 },
      { content: '쇼츠 보기', minutes: 90 },
      { content: '할 일 미루기', minutes: 40 },
    ],
  },
  toeic: {
    title: '민지의 토익 2주 플랜 · 3일차',
    items: [
      { content: '단어 50개 외우기', minutes: 30, checked: true },
      { content: 'LC 파트2 25문항', minutes: 50, checked: true },
      { content: '점심 먹고 단어 복습', minutes: 20, checked: true },
      { content: 'RC 파트5 30문항', minutes: 60, checked: false },
      { content: '오답 노트 정리', minutes: 30, checked: false },
    ],
  },
  workout: {
    title: '맨몸 운동 30일 · 12일차',
    items: [
      { content: '스쿼트 3세트', minutes: 20 },
      { content: '푸시업 3세트', minutes: 20 },
      { content: '걷기 40분', minutes: 40 },
      { content: '스트레칭', minutes: 20 },
    ],
  },
};
