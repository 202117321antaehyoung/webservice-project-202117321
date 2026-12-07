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
    const logout = el('button', 'btn btn-quiet', '로그아웃');
    logout.type = 'button';
    logout.addEventListener('click', () => {
      auth.clear();
      location.href = '/';
    });
    nav.append(el('span', 'nav-user', `${user.nickname}님`), logout);
  } else {
    const login = el('a', 'nav-link', '로그인');
    login.href = '/login.html';
    const signup = el('a', 'btn btn-small', '회원가입');
    signup.href = '/signup.html';
    nav.append(login, signup);
  }
  return user;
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
