// 로그인 화면
import { api, auth, hideError, renderNav, safeNext, showError, withPending } from './api.js';
import { progressNote, renderPlannerPage, SAMPLE_ROUTINES } from './planner.js';

const next = safeNext(new URLSearchParams(location.search).get('next'));
const form = document.getElementById('login-form');
const errorBox = document.getElementById('form-error');

document.getElementById('planner-illustration')
  .append(renderPlannerPage(SAMPLE_ROUTINES.minji, { note: progressNote(SAMPLE_ROUTINES.minji.items) }));
document.getElementById('signup-link').href = `/signup.html${location.search}`;

// 이미 로그인돼 있으면 바로 이동
const user = await renderNav(document.getElementById('nav'));
if (user) location.replace(next);

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  hideError(errorBox);
  const data = new FormData(form);
  const button = form.querySelector('button[type="submit"]');

  try {
    const result = await withPending(button, '로그인하는 중…', () => api('/api/auth/login', {
      method: 'POST',
      body: { email: String(data.get('email')).trim(), password: String(data.get('password')) },
    }));
    auth.save(result.accessToken);
    location.replace(next);
  } catch (error) {
    showError(errorBox, error.message);
  }
});
