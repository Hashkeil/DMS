import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import ts from 'typescript';
async function load(name) {
  const source = readFileSync(new URL(`../src/app/core/${name}.ts`, import.meta.url), 'utf8');
  const js = ts.transpile(source, { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 });
  return import('data:text/javascript;base64,' + Buffer.from(js).toString('base64'));
}
const { summaryStatusText } = await load('summary-status');
test('summary state messages cover success, failure, pending and old documents', () => {
  assert.match(summaryStatusText('READY'), /AI-generated/);
  assert.match(summaryStatusText('FAILED'), /could not/);
  assert.match(summaryStatusText('PENDING'), /refreshes/);
  assert.match(summaryStatusText('SKIPPED'), /No summary/);
  assert.match(summaryStatusText(null), /older document/);
});
