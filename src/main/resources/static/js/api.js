// 모든 화면이 함께 쓰는 API 호출 도구
// 주소는 "/api/..." 상대경로로 부른다. 그래서 화면을 내려 준 바로 그 서버(로컬이든 JCloud든)의 API를 호출한다.
// → 배포 후에도 브라우저가 localhost를 부르는 문제가 생기지 않는다 (안내문 6쪽 02 확인 항목)

const TOKEN_KEY = 'routineSwap.token';

/** 서버가 돌려준 실패 응답 {code, message} */
export class ApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

/** 로그인 토큰 보관 (브라우저 localStorage) */
export const auth = {
  token() {
    try { return localStorage.getItem(TOKEN_KEY); } catch { return null; }
  },
  save(token) {
    try { localStorage.setItem(TOKEN_KEY, token); } catch { /* 저장 불가 환경은 무시 */ }
  },
  clear() {
    try { localStorage.removeItem(TOKEN_KEY); } catch { /* 무시 */ }
  },
};

/**
 * API 호출. 성공하면 응답 JSON을, 실패하면 ApiError(서버의 message 포함)를 던진다.
 * 로그인 토큰이 있으면 Authorization: Bearer 헤더를 자동으로 붙인다.
 */
export async function api(path, { method = 'GET', body } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const token = auth.token();
  if (token) headers.Authorization = `Bearer ${token}`;

  let response;
  try {
    response = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, 'NETWORK', '서버에 연결할 수 없습니다. 인터넷 연결을 확인해 주세요.');
  }

  const data = await response.json().catch(() => null); // 본문이 없는 응답도 있음
  if (!response.ok) {
    if (response.status === 401 && token) auth.clear(); // 만료되거나 잘못된 토큰은 버린다
    throw new ApiError(
      response.status,
      data?.code ?? 'UNKNOWN',
      data?.message ?? `요청을 처리하지 못했습니다. (${response.status})`,
    );
  }
  return data;
}

/** 로그인돼 있으면 내 정보, 아니면 null */
export async function currentUser() {
  if (!auth.token()) return null;
  try {
    return await api('/api/auth/me');
  } catch (error) {
    if (error.status === 401) return null;
    throw error;
  }
}

/** 로그인 후 돌아갈 주소. 다른 사이트로 보내는 주소(//evil.com 등)는 막는다 */
export function safeNext(value) {
  if (typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') && !value.startsWith('/\\')) {
    return value;
  }
  return '/';
}

/** 태그를 만들어 글자를 넣는다. 사용자 입력은 항상 textContent로 넣어서 HTML로 해석되지 않게 한다 */
export function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

/** 칭호 이름 → 꼬리표 색 (design.md 13장: 새싹 민트, 꾸준러 노랑, 루틴 장인 라벤더, 루틴 마스터 피치) */
const TITLE_COLORS = { '새싹': 'mint', '꾸준러': 'yellow', '루틴 장인': 'lavender', '루틴 마스터': 'peach' };

/** 닉네임 옆에 붙는 칭호 띠. 칭호가 없으면 null */
export function titleBadge(title) {
  if (!title) return null;
  const badge = el('span', 'title-badge', title);
  badge.dataset.color = TITLE_COLORS[title] ?? 'yellow';
  return badge;
}

/** 로그인 사용자에게 보여 줄 메뉴 (주소, 이름) */
const USER_LINKS = [
  ['/', '둘러보기'],
  ['/my-trials.html', '내 도전'],
  ['/my-routines.html', '내 루틴'],
  ['/friends.html', '친구'],
  ['/swaps.html', '교환'],
];

/** 상단 메뉴: 로그인 상태에 따라 다르게 그린다. 로그인 사용자(또는 null)를 돌려준다 */
export async function renderNav(nav) {
  let user = null;
  try {
    user = await currentUser();
  } catch {
    user = null;
  }
  nav.replaceChildren();

  if (user) {
    const links = el('div', 'nav-links');
    for (const [href, label] of USER_LINKS) {
      const link = el('a', 'nav-link', label);
      link.href = href;
      if (location.pathname === href || (href === '/' && location.pathname === '/index.html')) {
        link.setAttribute('aria-current', 'page'); // 지금 보고 있는 메뉴 표시
      }
      links.append(link);
    }
    const me = el('a', 'nav-user');
    me.href = `/user.html?id=${user.id}`;
    me.append(el('span', null, `${user.nickname}님`));
    const badge = titleBadge(user.title);
    if (badge) me.append(badge);

    const logout = el('button', 'btn btn-quiet', '로그아웃');
    logout.type = 'button';
    logout.addEventListener('click', () => {
      auth.clear();
      location.href = '/';
    });
    nav.append(links, me, logout);
  } else {
    const login = el('a', 'nav-link', '로그인');
    login.href = loginUrl();
    const signup = el('a', 'btn btn-small', '회원가입');
    signup.href = `/signup.html?next=${encodeURIComponent(returnPath())}`;
    nav.append(login, signup);
  }
  return user;
}

/** 로그인한 뒤 지금 화면으로 돌아오는 로그인 주소 */
export function loginUrl() {
  return `/login.html?next=${encodeURIComponent(returnPath())}`;
}

/** 로그인 뒤 돌아갈 주소. 로그인·회원가입 화면에서는 이미 받은 next를 그대로 넘긴다 (next 안에 next가 겹치지 않게) */
function returnPath() {
  if (location.pathname === '/login.html' || location.pathname === '/signup.html') {
    return safeNext(new URLSearchParams(location.search).get('next'));
  }
  return location.pathname + location.search;
}

/** 로그인이 필요한 화면: 메뉴를 그리고, 로그인 안 했으면 로그인 화면으로 보낸다 */
export async function requireUser(nav) {
  const user = await renderNav(nav);
  if (!user) {
    location.replace(loginUrl());
    return new Promise(() => {}); // 이동하는 동안 아래 코드가 돌지 않게 멈춰 둔다
  }
  return user;
}

/** 쓰는 도중 로그인이 만료됐으면(401) 로그인 화면으로 보낸다. 보냈으면 true */
export function redirectIfLoggedOut(error) {
  if (error?.status === 401) {
    location.replace(loginUrl());
    return true;
  }
  return false;
}

/** 주소의 ?이름=값 읽기 */
export function param(name) {
  return new URLSearchParams(location.search).get(name);
}

/** 오늘 날짜(한국 시간) "2026-12-08". 서버의 "오늘"과 같은 기준 */
export function todayKst() {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());
}

/** "2026-12-08" + n일 → "2026-12-15" (시간대 영향 없이 날짜만 계산) */
export function addDays(isoDate, days) {
  const [y, m, d] = isoDate.split('-').map(Number);
  const date = new Date(Date.UTC(y, m - 1, d + days));
  return date.toISOString().slice(0, 10);
}

/** 그날이나 그 뒤의 첫 월요일 ("2026-12-08"(화) → "2026-12-14"). 요일 루틴은 월요일에만 시작한다 */
export function firstMondayFrom(isoDate) {
  const [y, m, d] = isoDate.split('-').map(Number);
  const weekday = new Date(Date.UTC(y, m - 1, d)).getUTCDay(); // 0=일, 1=월, …, 6=토
  return addDays(isoDate, (8 - weekday) % 7);
}

/** 분 → 읽기 쉬운 글자: 45 → "45분", 90 → "1시간 30분", 120 → "2시간" */
export function formatMinutes(total) {
  if (total < 60) return `${total}분`;
  const hours = Math.floor(total / 60);
  const rest = total % 60;
  return rest === 0 ? `${hours}시간` : `${hours}시간 ${rest}분`;
}

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토'];

/** "2026-12-08" 또는 "2026-12-08T09:00:00" → "12월 8일(화)" */
export function formatDate(value) {
  if (!value) return '';
  const [y, m, d] = value.slice(0, 10).split('-').map(Number);
  const weekday = WEEKDAYS[new Date(Date.UTC(y, m - 1, d)).getUTCDay()];
  return `${m}월 ${d}일(${weekday})`;
}

/** 폼 제출 중에는 버튼을 막아서 같은 요청이 두 번 가지 않게 한다 (서버도 중복을 막지만 화면에서도 한 번 더) */
export async function withPending(button, pendingText, task) {
  const original = button.textContent;
  button.disabled = true;
  button.textContent = pendingText;
  try {
    return await task();
  } finally {
    button.disabled = false;
    button.textContent = original;
  }
}

/** 폼 위쪽 안내 칸에 실패 이유를 보여 준다 (서버 message를 그대로) */
export function showError(box, message) {
  box.textContent = message;
  box.hidden = false;
  box.focus();
}

export function hideError(box) {
  box.textContent = '';
  box.hidden = true;
}
