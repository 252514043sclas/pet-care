import fs from 'fs';
import path from 'path';
import ExcelJS from 'exceljs';
import {
  buildMobileCases,
  buildWebCases,
  buildSecurityCases,
  buildPerformanceCases,
} from './suite-builders.mjs';

const COLUMNS = [
  { header: 'Test Case ID', key: 'id', width: 14 },
  { header: 'Platform', key: 'platform', width: 30 },
  { header: 'Module', key: 'module', width: 28 },
  { header: 'Testing Type', key: 'testingType', width: 24 },
  { header: 'Test Scenario', key: 'scenario', width: 48 },
  { header: 'Preconditions', key: 'preconditions', width: 32 },
  { header: 'Test Steps', key: 'steps', width: 42 },
  { header: 'Test Data', key: 'testData', width: 28 },
  { header: 'Expected Result', key: 'expectedResult', width: 42 },
  { header: 'Actual Result', key: 'actualResult', width: 28 },
  { header: 'Execution Status', key: 'executionStatus', width: 18 },
  { header: 'Priority', key: 'priority', width: 12 },
  { header: 'Severity', key: 'severity', width: 12 },
  { header: 'Automation Status', key: 'automationStatus', width: 20 },
  { header: 'Evidence Reference', key: 'evidenceRef', width: 26 },
  { header: 'Remarks', key: 'remarks', width: 24 },
];

function validateAllCases(sheets) {
  const allIds = new Set();
  const allScenarios = new Set();

  for (const { name, rows, prefix } of sheets) {
    if (rows.length !== 300) {
      throw new Error(`Sheet "${name}" expected 300 rows, got ${rows.length}`);
    }
    rows.forEach((row, idx) => {
      const expectedId = `${prefix}-${String(idx + 1).padStart(3, '0')}`;
      if (row.id !== expectedId) {
        throw new Error(`ID mismatch in "${name}": expected ${expectedId}, got ${row.id}`);
      }
      if (allIds.has(row.id)) {
        throw new Error(`Duplicate ID detected: ${row.id}`);
      }
      const normScenario = `${row.platform}|${row.scenario.trim().toLowerCase()}`;
      if (allScenarios.has(normScenario)) {
        throw new Error(`Duplicate scenario in "${name}" (${row.id}): ${row.scenario}`);
      }
      if (row.executionStatus !== 'Not Executed') {
        throw new Error(`Initial executionStatus must be 'Not Executed' on ${row.id}`);
      }
      allIds.add(row.id);
      allScenarios.add(normScenario);
    });
  }

  if (allIds.size !== 1200) {
    throw new Error(`Expected 1200 unique test case IDs, found ${allIds.size}`);
  }
}

function populateCaseWorksheet(workbook, sheetName, rows) {
  const ws = workbook.addWorksheet(sheetName, {
    views: [{ state: 'frozen', ySplit: 1 }],
  });
  ws.columns = COLUMNS;
  ws.autoFilter = 'A1:P301';

  const headerRow = ws.getRow(1);
  headerRow.height = 28;
  headerRow.eachCell((cell) => {
    cell.font = { bold: true, color: { argb: 'FFFFFFFF' }, size: 11 };
    cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF065F46' } };
    cell.alignment = { vertical: 'middle', horizontal: 'center', wrapText: true };
    cell.border = {
      top: { style: 'thin', color: { argb: 'FFCBD5E1' } },
      bottom: { style: 'medium', color: { argb: 'FF047857' } },
      left: { style: 'thin', color: { argb: 'FFCBD5E1' } },
      right: { style: 'thin', color: { argb: 'FFCBD5E1' } },
    };
  });

  rows.forEach((rowData, i) => {
    const r = ws.addRow(rowData);
    r.height = 38;
    const isAlt = i % 2 === 1;
    r.eachCell({ includeEmpty: true }, (cell, colNumber) => {
      cell.font = { size: 10, color: { argb: 'FF0F172A' }, bold: colNumber === 1 };
      cell.fill = {
        type: 'pattern',
        pattern: 'solid',
        fgColor: { argb: isAlt ? 'FFF8FAFC' : 'FFFFFFFF' },
      };
      cell.alignment = {
        vertical: 'top',
        horizontal: [1, 11, 12, 13, 14].includes(colNumber) ? 'center' : 'left',
        wrapText: true,
      };
      cell.border = {
        top: { style: 'thin', color: { argb: 'FFE2E8F0' } },
        bottom: { style: 'thin', color: { argb: 'FFE2E8F0' } },
        left: { style: 'thin', color: { argb: 'FFE2E8F0' } },
        right: { style: 'thin', color: { argb: 'FFE2E8F0' } },
      };
    });
  });

  // Add Excel Data Validation Dropdowns on K, L, M, N (rows 2..301)
  for (let rowNum = 2; rowNum <= 301; rowNum++) {
    ws.getCell(`K${rowNum}`).dataValidation = {
      type: 'list',
      allowBlank: false,
      formulae: ['"Not Executed,Passed,Failed,Blocked"'],
    };
    ws.getCell(`L${rowNum}`).dataValidation = {
      type: 'list',
      allowBlank: false,
      formulae: ['"Critical,High,Medium,Low"'],
    };
    ws.getCell(`M${rowNum}`).dataValidation = {
      type: 'list',
      allowBlank: false,
      formulae: ['"Critical,High,Medium,Low"'],
    };
    ws.getCell(`N${rowNum}`).dataValidation = {
      type: 'list',
      allowBlank: false,
      formulae: ['"Automated,Manual,Partially Automated"'],
    };
  }

  // Conditional Formatting on Execution Status column K2:K301
  ws.addConditionalFormatting({
    ref: 'K2:K301',
    rules: [
      {
        type: 'cellIs',
        operator: 'equal',
        formulae: ['"Passed"'],
        style: {
          fill: { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFDCFCE7' } },
          font: { color: { argb: 'FF166534' }, bold: true },
        },
      },
      {
        type: 'cellIs',
        operator: 'equal',
        formulae: ['"Failed"'],
        style: {
          fill: { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFFEE2E2' } },
          font: { color: { argb: 'FF991B1B' }, bold: true },
        },
      },
      {
        type: 'cellIs',
        operator: 'equal',
        formulae: ['"Blocked"'],
        style: {
          fill: { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFFEF3C7' } },
          font: { color: { argb: 'FF92400E' }, bold: true },
        },
      },
      {
        type: 'cellIs',
        operator: 'equal',
        formulae: ['"Not Executed"'],
        style: {
          fill: { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFF1F5F9' } },
          font: { color: { argb: 'FF475569' } },
        },
      },
    ],
  });
}

function populateSummaryDashboard(workbook, sheetNames) {
  const ws = workbook.addWorksheet('Summary Dashboard', {
    views: [{ state: 'frozen', ySplit: 4 }],
  });

  ws.columns = [
    { width: 32 },
    { width: 16 },
    { width: 14 },
    { width: 14 },
    { width: 16 },
    { width: 14 },
    { width: 12 },
    { width: 12 },
    { width: 12 },
    { width: 16 },
    { width: 18 },
    { width: 18 },
  ];

  ws.mergeCells('A1:L1');
  const title = ws.getCell('A1');
  title.value = 'PetCare Complete Software Testing Suite — Summary Dashboard (1,200 Cases)';
  title.font = { bold: true, size: 15, color: { argb: 'FFFFFFFF' } };
  title.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF065F46' } };
  title.alignment = { vertical: 'middle', horizontal: 'left', indent: 1 };
  ws.getRow(1).height = 34;

  ws.mergeCells('A2:L2');
  const sub = ws.getCell('A2');
  sub.value = 'Formula-driven live execution tracker across Android (MOB), React Web (WEB), OWASP Security (SEC), and Performance (PERF). Update Execution Status in each sheet to recalculate automatically.';
  sub.font = { italic: true, size: 10, color: { argb: 'FF334155' } };
  sub.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFECFDF5' } };
  ws.getRow(2).height = 22;

  const headers = [
    'Testing Category',
    'Total Cases',
    'Automated',
    'Manual',
    'Partially Auto',
    'Executed',
    'Passed',
    'Failed',
    'Blocked',
    'Not Executed',
    'Pass % (Executed)',
    'Execution Progress %',
  ];
  const hdrRow = ws.getRow(4);
  hdrRow.values = headers;
  hdrRow.height = 28;
  hdrRow.eachCell((cell) => {
    cell.font = { bold: true, color: { argb: 'FFFFFFFF' }, size: 10 };
    cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF047857' } };
    cell.alignment = { vertical: 'middle', horizontal: 'center', wrapText: true };
    cell.border = { top: { style: 'thin' }, bottom: { style: 'thin' }, left: { style: 'thin' }, right: { style: 'thin' } };
  });

  sheetNames.forEach((sName, idx) => {
    const rNum = 5 + idx;
    const ref = `'${sName}'`;
    const row = ws.getRow(rNum);
    row.height = 24;
    row.getCell(1).value = sName;
    row.getCell(2).value = { formula: `COUNTA(${ref}!A2:A301)` };
    row.getCell(3).value = { formula: `COUNTIF(${ref}!N2:N301,"Automated")` };
    row.getCell(4).value = { formula: `COUNTIF(${ref}!N2:N301,"Manual")` };
    row.getCell(5).value = { formula: `COUNTIF(${ref}!N2:N301,"Partially Automated")` };
    row.getCell(6).value = { formula: `B${rNum}-J${rNum}` };
    row.getCell(7).value = { formula: `COUNTIF(${ref}!K2:K301,"Passed")` };
    row.getCell(8).value = { formula: `COUNTIF(${ref}!K2:K301,"Failed")` };
    row.getCell(9).value = { formula: `COUNTIF(${ref}!K2:K301,"Blocked")` };
    row.getCell(10).value = { formula: `COUNTIF(${ref}!K2:K301,"Not Executed")` };
    row.getCell(11).value = { formula: `IFERROR(G${rNum}/F${rNum},0)` };
    row.getCell(12).value = { formula: `IFERROR(F${rNum}/B${rNum},0)` };
    row.getCell(11).numFmt = '0.0%';
    row.getCell(12).numFmt = '0.0%';

    row.eachCell((cell, c) => {
      cell.font = { size: 10, bold: c === 1 };
      cell.alignment = { vertical: 'middle', horizontal: c === 1 ? 'left' : 'center' };
      cell.border = { top: { style: 'thin', color: { argb: 'FFCBD5E1' } }, bottom: { style: 'thin', color: { argb: 'FFCBD5E1' } }, left: { style: 'thin', color: { argb: 'FFCBD5E1' } }, right: { style: 'thin', color: { argb: 'FFCBD5E1' } } };
    });
  });

  // Grand Total row (Row 9)
  const totalRow = ws.getRow(9);
  totalRow.height = 26;
  totalRow.getCell(1).value = 'GRAND TOTAL';
  ['B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J'].forEach((col, i) => {
    totalRow.getCell(2 + i).value = { formula: `SUM(${col}5:${col}8)` };
  });
  totalRow.getCell(11).value = { formula: 'IFERROR(G9/F9,0)' };
  totalRow.getCell(12).value = { formula: 'IFERROR(F9/B9,0)' };
  totalRow.getCell(11).numFmt = '0.0%';
  totalRow.getCell(12).numFmt = '0.0%';
  totalRow.eachCell((cell, c) => {
    cell.font = { bold: true, size: 11, color: { argb: 'FF065F46' } };
    cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFD1FAE5' } };
    cell.alignment = { vertical: 'middle', horizontal: c === 1 ? 'left' : 'center' };
    cell.border = { top: { style: 'medium' }, bottom: { style: 'medium' }, left: { style: 'thin' }, right: { style: 'thin' } };
  });

  // Conditional formatting dataBar on Execution Progress %
  ws.addConditionalFormatting({
    ref: 'L5:L9',
    rules: [
      {
        type: 'dataBar',
        minLength: 0,
        maxLength: 100,
        cfvo: [{ type: 'num', value: 0 }, { type: 'num', value: 1 }],
        color: { argb: 'FF10B981' },
      },
    ],
  });

  // Priority & Severity Breakdown Table (Rows 12..17)
  const secTitle = ws.getCell('A12');
  secTitle.value = 'Priority & Severity Distribution Across All 1,200 Cases';
  secTitle.font = { bold: true, size: 12, color: { argb: 'FF065F46' } };

  const pHdr = ws.getRow(13);
  pHdr.values = ['Level', 'Priority Count (L)', 'Severity Count (M)'];
  pHdr.eachCell((c) => {
    c.font = { bold: true, color: { argb: 'FFFFFFFF' }, size: 10 };
    c.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF047857' } };
    c.alignment = { horizontal: 'center', vertical: 'middle' };
  });

  ['Critical', 'High', 'Medium', 'Low'].forEach((lvl, i) => {
    const r = ws.getRow(14 + i);
    const pSum = sheetNames.map((s) => `COUNTIF('${s}'!L2:L301,"${lvl}")`).join('+');
    const sSum = sheetNames.map((s) => `COUNTIF('${s}'!M2:M301,"${lvl}")`).join('+');
    r.getCell(1).value = lvl;
    r.getCell(2).value = { formula: pSum };
    r.getCell(3).value = { formula: sSum };
    r.eachCell((cell) => {
      cell.alignment = { horizontal: 'center', vertical: 'middle' };
      cell.border = { top: { style: 'thin', color: { argb: 'FFCBD5E1' } }, bottom: { style: 'thin', color: { argb: 'FFCBD5E1' } }, left: { style: 'thin', color: { argb: 'FFCBD5E1' } }, right: { style: 'thin', color: { argb: 'FFCBD5E1' } } };
    });
  });
}

async function main() {
  const sheets = [
    { name: 'Mobile Application Testing', prefix: 'MOB', rows: buildMobileCases() },
    { name: 'Website Testing', prefix: 'WEB', rows: buildWebCases() },
    { name: 'Security Testing', prefix: 'SEC', rows: buildSecurityCases() },
    { name: 'Load and Performance Testing', prefix: 'PERF', rows: buildPerformanceCases() },
  ];

  validateAllCases(sheets);

  const workbook = new ExcelJS.Workbook();
  workbook.creator = 'PetCare QA Architecture';
  workbook.created = new Date();

  for (const sheet of sheets) {
    populateCaseWorksheet(workbook, sheet.name, sheet.rows);
  }
  populateSummaryDashboard(
    workbook,
    sheets.map((s) => s.name)
  );

  const outPath = path.resolve(process.cwd(), 'test-cases/Complete_Software_Testing_Suite.xlsx');
  fs.mkdirSync(path.dirname(outPath), { recursive: true });
  await workbook.xlsx.writeFile(outPath);

  console.log(`Generated & validated Excel workbook cleanly: ${outPath}`);
  for (const s of sheets) {
    const autoCount = s.rows.filter((r) => r.automationStatus === 'Automated').length;
    const partialCount = s.rows.filter((r) => r.automationStatus === 'Partially Automated').length;
    const manualCount = s.rows.filter((r) => r.automationStatus === 'Manual').length;
    console.log(` - ${s.name}: ${s.rows.length} cases (Automated=${autoCount}, Partially=${partialCount}, Manual=${manualCount})`);
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
