import fs from 'fs';
import path from 'path';
import ExcelJS from 'exceljs';

const REPORT_MAPPINGS = [
  {
    sheetName: 'Mobile Application Testing',
    reportPath: 'mobile/reports/mobile-report.json',
    evidenceFile: 'testing/mobile/reports/mobile-report.html',
  },
  {
    sheetName: 'Website Testing',
    reportPath: 'website/reports/web-report.json',
    evidenceFile: 'testing/website/reports/web-report.html',
  },
  {
    sheetName: 'Security Testing',
    reportPath: 'security/reports/security-report.json',
    evidenceFile: 'testing/security/reports/security-report.html',
  },
  {
    sheetName: 'Load and Performance Testing',
    reportPath: 'performance/reports/performance-report.json',
    evidenceFile: 'testing/performance/reports/performance-report.html',
  },
];

async function main() {
  const xlsxPath = path.resolve(process.cwd(), 'test-cases/Complete_Software_Testing_Suite.xlsx');
  if (!fs.existsSync(xlsxPath)) {
    throw new Error(`Workbook not found at ${xlsxPath}`);
  }

  const workbook = new ExcelJS.Workbook();
  await workbook.xlsx.readFile(xlsxPath);

  let totalUpdated = 0;

  for (const mapping of REPORT_MAPPINGS) {
    const fullReportPath = path.resolve(process.cwd(), mapping.reportPath);
    if (!fs.existsSync(fullReportPath)) {
      console.log(`Skipping ${mapping.sheetName}: report not found at ${fullReportPath}`);
      continue;
    }

    const report = JSON.parse(fs.readFileSync(fullReportPath, 'utf8'));
    const byId = new Map();
    for (const r of report.results || []) {
      if (r.id) byId.set(r.id, r);
    }

    const ws = workbook.getWorksheet(mapping.sheetName);
    if (!ws) continue;

    let sheetUpdated = 0;
    for (let rowNum = 2; rowNum <= ws.rowCount; rowNum++) {
      const row = ws.getRow(rowNum);
      const id = String(row.getCell(1).value || '').trim();
      const match = byId.get(id);
      if (match) {
        row.getCell(10).value = match.actualResult || '';
        row.getCell(11).value = match.status || 'Not Executed';
        row.getCell(15).value = match.screenshot ? `${mapping.evidenceFile} | ${match.screenshot}` : mapping.evidenceFile;
        sheetUpdated++;
        totalUpdated++;
      }
    }

    console.log(`${mapping.sheetName}: updated ${sheetUpdated} executed/blocked test cases from ${mapping.reportPath}`);
  }

  await workbook.xlsx.writeFile(xlsxPath);
  console.log(`Saved updated workbook (${totalUpdated} rows updated): ${xlsxPath}`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
