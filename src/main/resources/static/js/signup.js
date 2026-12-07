// 회원가입 화면: 가입에 성공하면 같은 정보로 바로 로그인한다
import { api, ApiError, auth, hideError, renderNav, safeNext, showError, withPending } from './api.js';
import { progressNote, renderPlannerPage, SAMPLE_ROUTINES } from './planner.js';

const next = safeNext(new URLSearchParams(location.search).get('next'));
const form = document.getElementById('signup-form');
const errorBox = document.getElementById('form-error');

document.getElementById('planner-illustration')
  .append(renderPlannerPage(SAMPLE_ROUTINES.minji, { note: progressNote(SAMPLE_ROUTINES.minji.items) }));
document.getElementById('login-link').href = `/login.html${location.search}`;

const user = await renderNav(document.getElementById('nav'));
if (user) location.replace(next);

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  hideError(errorBox);
  const data = new FormData(form);
  const email = String(data.get('email')).trim();
  const nickname = String(data.get('nickname')).trim();
  const password = String(data.get('password'));

  // 비밀번호 확인은 화면에서만 검사한다 (서버에는 확인 칸을 보내지 않음). 나머지 규칙은 서버가 검사하고 이유를 알려 준다
  if (password !== String(data.get('passwordConfirm'))) {
    showError(errorBox, '비밀번호 확인이 일치하지 않습니다.');
    return;
  }

  const button = form.querySelector('button[type="submit"]');
  try {
    await withPending(button, '가입하는 중…', async () => {
      await api('/api/auth/signup', { method: 'POST', body: { email, password, nickname } });
      try {
        const login = await api('/api/auth/login', { method: 'POST', body: { email, password } });
        auth.save(login.accessToken);
      } catch {
        throw new ApiError(0, 'LOGIN_AFTER_SIGNUP', '가입은 완료됐어요. 로그인 화면에서 다시 로그인해 주세요.');
      }
    });
    location.replace(next);
  } catch (error) {
    showError(errorBox, error.message);
  }
});
