import { test, expect } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { readFile } from 'node:fs/promises';

const fixture = fileURLToPath(new URL('../../examples/four-intervals.csv', import.meta.url));
const expectedCsv = [
  'interval_start,avg_power_w',
  '2025-06-01T23:45:00Z,800',
  '2025-06-02T00:00:00Z,1200',
  '2025-06-02T09:45:00Z,400',
  '2025-06-02T10:00:00Z,2000',
].join('\n');

test('open demo, create meter, import, inspect two tariffs and download original readings', async ({ page }) => {
  const meter = 'web-' + crypto.randomUUID().slice(0, 8);
  await page.goto('/');
  await expect(page.getByText('¥64.92', { exact: true }).first()).toBeVisible();
  await page.getByRole('link', { name: 'Meters', exact: true }).first().click();
  await page.getByRole('button', { name: 'New meter', exact: true }).click();
  await page.getByLabel('Meter ID', { exact: true }).fill(meter);
  await page.getByLabel('Meter name', { exact: true }).fill('Acceptance meter ' + meter);
  await page.getByLabel('Location', { exact: true }).fill('Sample building');
  await page.getByRole('button', { name: 'Create meter', exact: true }).click();
  await expect(page).toHaveURL(new RegExp('meter=' + meter));
  await page.getByRole('link', { name: 'Data', exact: true }).first().click();
  await page.getByLabel('CSV file').setInputFiles(fixture);
  const imported = page.waitForResponse(r => r.url().endsWith('/imports/csv') && r.request().method() === 'POST');
  await page.getByRole('button', { name: 'Import CSV', exact: true }).click();
  expect(await (await imported).json()).toMatchObject({ inserted: 4, skipped: 0 });
  const params = new URLSearchParams({ meter, from: '2025-06-02', to: '2025-06-02' });
  await page.goto('/costs?' + params);
  await expect(page.getByText('¥0.66', { exact: true }).first()).toBeVisible();
  const tariff = page.getByRole('combobox', { name: 'Tariff plan', exact: true });
  await tariff.selectOption('example-tou');
  await expect(page.getByText('¥0.90', { exact: true }).first()).toBeVisible();
  await page.reload();
  await expect(tariff).toHaveValue('example-tou');
  await expect(page.getByText('¥0.90', { exact: true }).first()).toBeVisible();
  await page.goto('/history?' + params + '&bucket=DAY');
  const table = page.getByRole('table').first();
  await expect(table).toContainText('1.10000');
  await expect(table).toContainText(/4\s*\/\s*96/);
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Export CSV', exact: true }).click();
  const exported = await download;
  expect(exported.suggestedFilename()).toMatch(/\.csv$/);
  expect((await readFile(await exported.path(), 'utf8')).trimEnd()).toBe(expectedCsv);
});

for (const width of [390, 1280]) {
  test('Overview fits a ' + width + 'px viewport and loads measured demo data', async ({ page }) => {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('/?meter=demo-home&date=2025-06-08');
    await expect(page.getByText('¥64.92', { exact: true }).first()).toBeVisible();
    await expect(page.getByRole('main')).toContainText('15.522');
    await expect(page.locator('canvas, [_echarts_instance_] svg').first()).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width + 1);
    if (width === 1280 && process.env.WATTSCOPE_SCREENSHOT) {
      await page.evaluate(() => document.fonts.ready);
      await page.screenshot({ path: process.env.WATTSCOPE_SCREENSHOT, fullPage: true, animations: 'disabled' });
    }
  });
}
