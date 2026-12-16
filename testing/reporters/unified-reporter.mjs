import fs from 'fs';
import path from 'path';

function escapeXml(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

function escapeCsv(value) {
  const s = String(value ?? '').replace(/\r?\n/g, ' ');
  return `"${s.replace(/"/g, '""')}"`;
}

function escapeHtml(value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

/**
 * Generates standardized JSON, JUnit XML, CSV, and HTML reports for any testing suite.
 */
export function writeUnifiedReports({
  suiteName,
  reportDir,
  filePrefix,
  startedAt,
  finishedAt,
  plannedTotalCases = 300,
  results = [],
  findings = [],
  metrics = {},
  recommendations = [],
  executionModeNote = '',
}) {
  fs.mkdirSync(reportDir, { recursive: true });
  const durationMs = Math.max(0, new Date(finishedAt).getTime() - new Date(startedAt).getTime());

  const executed = results.filter((r) => r.status !== 'Not Executed').length;
  const passed = results.filter((r) => r.status === 'Passed').length;
  const failed = results.filter((r) => r.status === 'Failed').length;
  const blocked = results.filter((r) => r.status === 'Blocked').length;
  const notExecuted = Math.max(0, plannedTotalCases - executed);
  const passPct = executed > 0 ? Number(((passed / executed) * 100).toFixed(2)) : 0;

  const summary = {
    suiteName,
    startedAt,
    finishedAt,
    durationMs,
    plannedTotalCases,
    automatedCasesRun: results.length,
    executed,
    passed,
    failed,
    blocked,
    notExecuted,
    passPercentage: passPct,
    executionModeNote,
    metrics,
    findings,
    recommendations,
    results,
  };

  const jsonPath = path.join(reportDir, `${filePrefix}-report.json`);
  fs.writeFileSync(jsonPath, JSON.stringify(summary, null, 2), 'utf8');

  // JUnit XML
  const testcasesXml = results
    .map((r) => {
      const sec = ((r.durationMs ?? 0) / 1000).toFixed(3);
      const header = `<testcase classname="${escapeXml(r.module || suiteName)}" name="${escapeXml(`${r.id} ${r.name}`)}" time="${sec}">`;
      if (r.status === 'Failed') {
        return `  ${header}\n    <failure message="${escapeXml(r.error || r.actualResult || 'Test failed')}">${escapeXml(r.details || '')}</failure>\n  </testcase>`;
      }
      if (r.status === 'Blocked' || r.status === 'Not Executed') {
        return `  ${header}\n    <skipped message="${escapeXml(r.actualResult || r.status)}" />\n  </testcase>`;
      }
      return `  ${header}</testcase>`;
    })
    .join('\n');

  const junitXml = `<?xml version="1.0" encoding="UTF-8"?>
<testsuites tests="${results.length}" failures="${failed}" skipped="${blocked + (results.length - executed)}" time="${(durationMs / 1000).toFixed(3)}">
  <testsuite name="${escapeXml(suiteName)}" tests="${results.length}" failures="${failed}" skipped="${blocked + (results.length - executed)}" time="${(durationMs / 1000).toFixed(3)}">
${testcasesXml}
  </testsuite>
</testsuites>
`;
  const junitPath = path.join(reportDir, `${filePrefix}-junit.xml`);
  fs.writeFileSync(junitPath, junitXml, 'utf8');

  // CSV
  const csvHeader = ['Test Case ID', 'Execution Mode', 'Module', 'Name', 'Status', 'Duration (ms)', 'Actual Result', 'Error', 'Screenshot', 'API Details'];
  const csvRows = results.map((r) =>
    [
      r.id,
      r.executionMode || 'Automated',
      r.module || '',
      r.name,
      r.status,
      r.durationMs ?? 0,
      r.actualResult || '',
      r.error || '',
      r.screenshot || '',
      r.apiDetails || '',
    ]
      .map(escapeCsv)
      .join(',')
  );
  const csvPath = path.join(reportDir, `${filePrefix}-results.csv`);
  fs.writeFileSync(csvPath, [csvHeader.map(escapeCsv).join(','), ...csvRows].join('\n'), 'utf8');

  // HTML
  const rowsHtml = results
    .map((r) => {
      const badgeColor =
        r.status === 'Passed'
          ? '#15803d'
          : r.status === 'Failed'
          ? '#b91c1c'
          : r.status === 'Blocked'
          ? '#b45309'
          : '#475569';
      return `<tr>
        <td><code>${escapeHtml(r.id)}</code></td>
        <td>${escapeHtml(r.executionMode || 'Automated')}</td>
        <td>${escapeHtml(r.module || '')}</td>
        <td>${escapeHtml(r.name)}</td>
        <td><span style="color:#fff;background:${badgeColor};padding:2px 8px;border-radius:10px;font-size:12px;">${escapeHtml(r.status)}</span></td>
        <td>${escapeHtml(r.durationMs ?? 0)} ms</td>
        <td>${escapeHtml(r.actualResult || '')}${r.error ? `<br><small style="color:#b91c1c">${escapeHtml(r.error)}</small>` : ''}</td>
      </tr>`;
    })
    .join('\n');

  const findingsHtml =
    findings.length > 0
      ? `<h2>Findings (${findings.length})</h2><ul>${findings
          .map(
            (f) =>
              `<li><strong>[${escapeHtml(f.severity)}] ${escapeHtml(f.title)}</strong> — ${escapeHtml(f.evidence)}<br><em>Recommendation:</em> ${escapeHtml(f.recommendation)}</li>`
          )
          .join('')}</ul>`
      : '';

  const html = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <title>${escapeHtml(suiteName)} Report</title>
  <style>
    body { font-family: system-ui, -apple-system, sans-serif; margin: 24px; color: #0f172a; background: #f8fafc; }
    .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(140px, 1fr)); gap: 12px; margin: 16px 0; }
    .card { background: #fff; border: 1px solid #e2e8f0; border-radius: 10px; padding: 12px; }
    .card small { color: #64748b; display: block; }
    .card strong { font-size: 20px; }
    table { width: 100%; border-collapse: collapse; background: #fff; border: 1px solid #e2e8f0; }
    th, td { border-bottom: 1px solid #e2e8f0; padding: 8px 10px; text-align: left; font-size: 13px; }
    th { background: #f1f5f9; }
  </style>
</head>
<body>
  <h1>${escapeHtml(suiteName)}</h1>
  <p>Started: ${escapeHtml(startedAt)} | Finished: ${escapeHtml(finishedAt)} | Duration: ${durationMs} ms</p>
  ${executionModeNote ? `<p><strong>Scope:</strong> ${escapeHtml(executionModeNote)}</p>` : ''}
  <div class="cards">
    <div class="card"><small>Suite Catalog Total</small><strong>${plannedTotalCases}</strong></div>
    <div class="card"><small>Executed Cases</small><strong>${executed}</strong></div>
    <div class="card"><small>Passed</small><strong style="color:#15803d">${passed}</strong></div>
    <div class="card"><small>Failed</small><strong style="color:#b91c1c">${failed}</strong></div>
    <div class="card"><small>Blocked</small><strong style="color:#b45309">${blocked}</strong></div>
    <div class="card"><small>Not Executed</small><strong>${notExecuted}</strong></div>
    <div class="card"><small>Pass % (Executed)</small><strong>${passPct}%</strong></div>
  </div>
  ${Object.keys(metrics).length > 0 ? `<h2>Metrics</h2><pre>${escapeHtml(JSON.stringify(metrics, null, 2))}</pre>` : ''}
  ${findingsHtml}
  <h2>Executed Results (${results.length})</h2>
  <table>
    <thead><tr><th>ID</th><th>Mode</th><th>Module</th><th>Test Name</th><th>Status</th><th>Duration</th><th>Details</th></tr></thead>
    <tbody>${rowsHtml}</tbody>
  </table>
  ${recommendations.length > 0 ? `<h2>Recommendations</h2><ul>${recommendations.map((rec) => `<li>${escapeHtml(rec)}</li>`).join('')}</ul>` : ''}
</body>
</html>`;

  const htmlPath = path.join(reportDir, `${filePrefix}-report.html`);
  fs.writeFileSync(htmlPath, html, 'utf8');

  return { summary, paths: { jsonPath, junitPath, csvPath, htmlPath } };
}
