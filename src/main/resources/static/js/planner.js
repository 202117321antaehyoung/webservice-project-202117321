// 플래너 한 쪽 그리기: 왼쪽은 10분 단위 타임테이블(형광펜 칸), 오른쪽은 그날의 체크리스트
// 지금은 첫 화면의 예시 그림에 쓰고, 이후 단계에서 실제 루틴·살아보기 화면에도 같은 모양을 쓴다.

import { el } from './api.js';

const FIRST_HOUR = 6;   // 06시부터
const LAST_HOUR = 23;   // 23시 칸까지
const CELLS_PER_HOUR = 6; // 10분 단위

/** "07:30" → 450 (분) */
function toMinutes(time) {
  const [hour, minute] = time.split(':').map(Number);
  return hour * 60 + minute;
}

/**
 * @param {{title: string, items: {start: string, end: string, text: string, color: string, checked?: boolean}[]}} routine
 * @param {{showChecklist?: boolean, note?: string}} options
 */
export function renderPlannerPage(routine, { showChecklist = true, note } = {}) {
  const page = el('div', 'planner-page');
  page.append(el('p', 'planner-title', routine.title));

  const body = el('div', 'planner-body');

  // 1) 타임테이블: 시간 줄마다 10분 칸 6개. 루틴 항목이 차지하는 칸을 형광펜 색으로 칠한다
  const table = el('div', 'timetable');
  for (let hour = FIRST_HOUR; hour <= LAST_HOUR; hour += 1) {
    table.append(el('span', 'timetable-hour', String(hour).padStart(2, '0')));
    for (let cell = 0; cell < CELLS_PER_HOUR; cell += 1) {
      const cellStart = hour * 60 + cell * 10;
      const item = routine.items.find((it) => toMinutes(it.start) <= cellStart && cellStart < toMinutes(it.end));
      const span = el('span', 'timetable-cell');
      if (item) {
        span.dataset.color = item.color;
        span.style.setProperty('--row', String(hour - FIRST_HOUR)); // 위에서부터 차례로 칠해지는 효과의 순서
      }
      table.append(span);
    }
  }
  body.append(table);

  // 2) 체크리스트: 시간 + 할 일 + 체크 표시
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
 * 완료 기준(체크 70% 이상, 올림)까지 남은 개수를 알려 주는 문장.
 * 0.7을 곱하면 소수 오차가 생길 수 있어서(10 × 0.7 = 7.000000000000001) 정수 계산(× 7 ÷ 10)을 쓴다.
 */
export function progressNote(items) {
  const total = items.length;
  const checked = items.filter((item) => item.checked).length;
  const required = Math.ceil((total * 7) / 10);
  const remaining = required - checked;
  return remaining > 0
    ? `${total}개 중 ${checked}개 체크, ${remaining}개만 더 하면 하루 완료!`
    : `${total}개 중 ${checked}개 체크, 오늘 하루 완료!`;
}

/** 첫 화면 예시용 루틴 (실제 사용자 데이터 아님) */
export const SAMPLE_ROUTINES = {
  minji: {
    title: '민지의 평일',
    items: [
      { start: '06:30', end: '07:00', text: '기상, 물 한 잔', color: 'yellow', checked: true },
      { start: '07:00', end: '07:40', text: '동네 한 바퀴 러닝', color: 'mint', checked: true },
      { start: '08:00', end: '09:00', text: '영어 단어 30개', color: 'lavender', checked: true },
      { start: '09:00', end: '12:00', text: '전공 수업', color: 'peach', checked: true },
      { start: '13:00', end: '14:00', text: '점심 먹고 산책', color: 'yellow', checked: true },
      { start: '15:00', end: '17:00', text: '도서관에서 과제', color: 'mint', checked: false },
      { start: '19:00', end: '20:00', text: '헬스', color: 'peach', checked: false },
      { start: '23:00', end: '23:30', text: '일기 쓰고 휴대폰 끄기', color: 'lavender', checked: false },
    ],
  },
  doyun: {
    title: '도윤의 평일',
    items: [
      { start: '08:00', end: '08:30', text: '기상, 스트레칭', color: 'mint' },
      { start: '10:00', end: '12:00', text: '알바', color: 'yellow' },
      { start: '14:00', end: '16:30', text: '코딩 공부', color: 'lavender' },
      { start: '18:00', end: '19:00', text: '저녁 요리', color: 'peach' },
      { start: '21:00', end: '22:00', text: '독서', color: 'yellow' },
    ],
  },
};
