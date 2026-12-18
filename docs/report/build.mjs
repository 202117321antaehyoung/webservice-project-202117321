// 보고서 만들기: report.md + design.md·progress.md·ai-usage.md의 표 + 테스트 결과(build/test-results) → report.html → report.pdf
// 사용 (저장소 폴더에서): .\gradlew.bat test 후  node docs/report/build.mjs
// PDF는 Microsoft Edge의 "PDF로 인쇄"(headless)로 만든다. Markdown 표시는 marked, 그림(상태전이도·ERD)은 mermaid (둘 다 jsDelivr).
import { execFileSync } from 'node:child_process';
import { existsSync, readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

const root = resolve(import.meta.dirname, '..', '..');
const read = (path) => readFileSync(join(root, path), 'utf8').replace(/\r\n/g, '\n');
const design = read('docs/design.md').split('\n');
const progress = read('docs/progress.md').split('\n');

/** heading 줄의 본문. body = 같은 단계 이하의 다음 제목까지(하위 절 포함), intro = 바로 다음 제목까지 */
function section(lines, heading, mode = 'body') {
  const start = lines.findIndex((line) => line === heading || line.startsWith(`${heading} `)); // 제목 뒤의 "(보고서 … 재료)" 같은 꼬리는 빼고 찾아도 됨
  if (start < 0) throw new Error(`제목을 못 찾음: ${heading}`);
  const level = heading.match(/^#+/)[0].length;
  let end = lines.length;
  for (let i = start + 1; i < lines.length; i += 1) {
    const m = lines[i].match(/^(#+) /);
    if (m && (mode === 'intro' || m[1].length <= level)) { end = i; break; }
  }
  return lines.slice(start + 1, end).join('\n').trim();
}

/** progress.md의 "…에서 해결한 문제" 절을 모두 모은다 */
function solvedProblems() {
  const out = [];
  progress.forEach((line, i) => {
    if (/^### .*해결한 문제/.test(line)) {
      const title = line.replace(/^### /, '').replace(/ \(보고서.*\)$/, '');
      out.push(`### ${title}\n\n${section(progress, line)}`);
    }
  });
  return out.join('\n\n');
}

/** JUnit XML → 테스트 묶음별 수 + 전체 이름 목록 */
function testResults() {
  const dir = join(root, 'build/test-results/test');
  const decode = (s) => s.replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&#39;/g, "'").replace(/&amp;/g, '&');
  const suites = [];
  for (const file of readdirSync(dir).filter((f) => f.endsWith('.xml'))) {
    const xml = readFileSync(join(dir, file), 'utf8');
    const head = xml.match(/<testsuite name="([^"]*)" tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)" timestamp="([^"]*)"/);
    if (!head) continue;
    const cases = [...xml.matchAll(/<testcase name="([^"]*)"[^>]*?(\/>|>([\s\S]*?)<\/testcase>)/g)]
      .map((m) => ({ name: decode(m[1]), failed: /<failure|<error/.test(m[3] ?? '') }));
    suites.push({ name: decode(head[1]).replace(/^kr\.ac\.jbnu\.ath\.webserviceproject202117321\./, ''), tests: +head[2], failures: +head[4] + +head[5], when: head[6], cases });
  }
  suites.sort((a, b) => a.name.localeCompare(b.name, 'ko'));
  const total = suites.reduce((s, x) => s + x.tests, 0);
  const failed = suites.reduce((s, x) => s + x.failures, 0);
  const when = suites.map((s) => s.when).sort().at(-1)?.replace('T', ' ');

  // 검증 상황별 개수: 이름 앞부분("정상:", "권한 위반:" …)과 묶음 이름으로 나눈다
  const kinds = [
    ['정상 처리', (c, s) => /^정상/.test(c.name)],
    ['인증·권한 위반', (c) => /^(인증|권한|인증·권한) 위반|^위조|^Authorization/.test(c.name)],
    ['입력·상태 오류', (c) => /^(입력|상태|입력·상태) 오류|^"/.test(c.name)],
    ['중복 요청', (c, s) => /^중복 요청/.test(c.name) || /^중복 요청/.test(s.name)],
    ['처리 도중 오류', (c, s) => /^처리 도중 오류/.test(c.name) || /^처리 도중 오류/.test(s.name)],
  ];
  const counts = kinds.map(([label, test]) => [label, suites.reduce((n, s) => n + s.cases.filter((c) => test(c, s)).length, 0)]);
  const counted = counts.reduce((n, [, c]) => n + c, 0);

  const summary = [
    `**전체 ${total}개 · 실패 ${failed}개** (마지막 실행 ${when}, \`.\\gradlew.bat test\`, 결과 파일 \`build/test-results/test\`에서 자동으로 모음)`,
    '',
    '| 검증 상황 | 테스트 수 |',
    '|---|---|',
    ...counts.map(([label, n]) => `| ${label} | ${n} |`),
    `| 그 밖(공개 API·토큰 형식·계산 규칙 등) | ${total - counted} |`,
    '',
    '| 테스트 묶음 | 테스트 수 | 결과 |',
    '|---|---|---|',
    ...suites.map((s) => `| ${s.name} | ${s.tests} | ${s.failures === 0 ? '모두 통과' : `실패 ${s.failures}`} |`),
  ].join('\n');

  const all = suites.map((s) => [
    `### ${s.name} (${s.tests})`,
    '',
    ...s.cases.map((c) => `- ${c.failed ? '❌' : '✔'} ${c.name.replace(/\|/g, '\\|')}`),
  ].join('\n')).join('\n\n');
  return { summary, all };
}

let md = read('docs/report/report.md');
const tests = testResults();
md = md.replace(/<!-- include design "([^"]+(?:\\"[^"]*)*)" (body|intro) -->/g, (_, heading, mode) => section(design, heading.replace(/\\"/g, '"'), mode));
md = md.replace('<!-- include progress solved -->', solvedProblems());
md = md.replace('<!-- tests summary -->', tests.summary);
md = md.replace('<!-- tests all -->', tests.all);
const aiTable = read('docs/ai-usage.md');
md = md.replace('<!-- include ai-usage table -->', aiTable.slice(aiTable.indexOf('| 날짜 |')).trim());
if (/<!-- (include|tests)/.test(md)) throw new Error('채우지 못한 자리표시가 남음');

const html = `<!doctype html>
<html lang="ko">
<head>
<meta charset="utf-8">
<title>스위칭 - 웹서비스설계 Term Project 보고서 (202117321 안태형)</title>
<link rel="stylesheet" href="https://cdn.jsdelivr.net/gh/orioncactus/pretendard@v1.3.9/dist/web/variable/pretendardvariable-dynamic-subset.min.css">
<style>
  @page { size: A4; margin: 16mm 15mm 16mm 15mm; }
  :root { --ink: #111318; --soft: #5f6672; --rule: #dcdcd4; --accent: #c6f135; }
  html { -webkit-print-color-adjust: exact; print-color-adjust: exact; }
  body { margin: 0; font-family: "Pretendard Variable", Pretendard, "Malgun Gothic", sans-serif; font-size: 10pt; line-height: 1.6; color: var(--ink); word-break: keep-all; overflow-wrap: anywhere; }
  h1 { break-before: page; margin: 0 0 12pt; padding-bottom: 6pt; border-bottom: 3pt solid var(--ink); font-size: 20pt; letter-spacing: -0.02em; }
  h1::before { content: ""; display: inline-block; width: 22pt; height: 12pt; margin-right: 8pt; vertical-align: 2pt; border: 1.5pt solid var(--ink); border-radius: 99pt; background: radial-gradient(circle at 15pt 50%, var(--ink) 0 4pt, var(--accent) 4.5pt); }
  h2 { margin: 18pt 0 8pt; font-size: 14pt; letter-spacing: -0.01em; break-after: avoid; }
  h3 { margin: 14pt 0 6pt; font-size: 11.5pt; break-after: avoid; }
  h4 { margin: 10pt 0 4pt; font-size: 10.5pt; break-after: avoid; }
  p, ul, ol { margin: 0 0 7pt; }
  li { margin: 1pt 0; }
  blockquote { margin: 8pt 0; padding: 6pt 10pt; border-left: 3pt solid var(--accent); background: #f7f8ef; color: #33363d; }
  code { font-family: Consolas, "D2Coding", monospace; font-size: 0.88em; background: #f1f1ec; padding: 0 3pt; border-radius: 3pt; }
  pre { background: #f6f6f1; padding: 8pt; border-radius: 6pt; overflow-wrap: anywhere; white-space: pre-wrap; font-size: 8.5pt; }
  pre code { background: none; padding: 0; }
  table { width: 100%; margin: 6pt 0 10pt; border-collapse: collapse; font-size: 8.6pt; line-height: 1.45; }
  th, td { padding: 4pt 5pt; border: 0.6pt solid var(--rule); vertical-align: top; text-align: left; }
  th { background: #f1f1ea; }
  tr { break-inside: avoid; }
  img { display: block; max-width: 100%; margin: 8pt auto 2pt; border: 0.8pt solid var(--rule); border-radius: 6pt; break-inside: avoid; }
  .caption { margin: 0 0 12pt; font-size: 8.8pt; color: var(--soft); }
  .mermaid { margin: 8pt 0 12pt; text-align: center; break-inside: avoid; }
  .mermaid svg { max-width: 100% !important; height: auto; }
  /* 표지 */
  .cover { min-height: 250mm; display: flex; flex-direction: column; justify-content: center; }
  .cover-course { margin: 0; font-size: 12pt; font-weight: 700; color: var(--soft); }
  .cover-title { break-before: auto; margin: 10pt 0 4pt; padding: 0; border: 0; font-size: 44pt; letter-spacing: -0.03em; }
  .cover-title::before { width: 54pt; height: 30pt; margin-right: 14pt; vertical-align: 0; border-width: 3pt; background: radial-gradient(circle at 38pt 50%, var(--ink) 0 10pt, var(--accent) 10.5pt); }
  .cover-sub { margin: 0 0 26pt; font-size: 16pt; font-weight: 700; }
  .cover-info { font-size: 10pt; }
  .cover-info th { width: 28%; }
  .cover-note { margin-top: 14pt; font-size: 9pt; color: var(--soft); }
  #toc { break-before: page; }
  #toc ul { padding-left: 0; list-style: none; font-size: 12pt; line-height: 2; }
</style>
<script src="https://cdn.jsdelivr.net/npm/marked@12.0.2/marked.min.js"></script>
<script src="https://cdn.jsdelivr.net/npm/mermaid@10.9.1/dist/mermaid.min.js"></script>
</head>
<body>
<main id="doc"></main>
<script type="text/markdown" id="src">${md.replace(/<\/script/gi, '<\\/script')}</script>
<script>
  const doc = document.getElementById('doc');
  doc.innerHTML = marked.parse(document.getElementById('src').textContent, { gfm: true });
  // 목차: 장 제목(h1)
  const cover = doc.querySelector('.cover');
  const toc = document.createElement('section');
  toc.id = 'toc';
  toc.innerHTML = '<h2>목차</h2><ul>' + [...doc.querySelectorAll('h1:not(.cover-title)')].map((h) => '<li>' + h.textContent + '</li>').join('') + '</ul>';
  cover.after(toc);
  // mermaid 코드 → 그림
  for (const code of doc.querySelectorAll('code.language-mermaid')) {
    const box = document.createElement('div');
    box.className = 'mermaid';
    box.textContent = code.textContent;
    code.parentElement.replaceWith(box);
  }
  mermaid.initialize({ startOnLoad: false, theme: 'neutral', fontFamily: 'Pretendard Variable, Malgun Gothic, sans-serif', securityLevel: 'strict' });
  mermaid.run({ querySelector: '.mermaid' }).then(() => { document.body.dataset.ready = '1'; });
</script>
</body>
</html>`;
writeFileSync(join(root, 'docs/report/report.html'), html);
console.log(`report.html 만듦 (테스트 ${tests.summary.match(/전체 (\d+)개/)[1]}개)`);

const edge = ['C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', 'C:/Program Files/Microsoft/Edge/Application/msedge.exe'].find(existsSync);
if (!edge) throw new Error('Microsoft Edge를 찾지 못했어요');
execFileSync(edge, [
  '--headless=new', '--disable-gpu', '--no-pdf-header-footer', '--run-all-compositor-stages-before-draw',
  `--user-data-dir=${join(tmpdir(), 'switching-report-edge')}`, // 이미 열린 Edge 창에 넘기지 않고 새로 띄우기
  '--virtual-time-budget=30000', `--print-to-pdf=${join(root, 'docs/report.pdf')}`,
  pathToFileURL(join(root, 'docs/report/report.html')).href,
], { stdio: 'inherit' });
console.log('docs/report.pdf 만듦');
