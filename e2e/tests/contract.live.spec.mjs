import { test, expect } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { parse } from 'yaml';
import Ajv2020 from 'ajv/dist/2020.js';
import addFormats from 'ajv-formats';

const contract = parse(readFileSync(new URL('../../docs/openapi.yaml', import.meta.url), 'utf8'));
const ajv = new Ajv2020({ strict: false, allErrors: true });
addFormats(ajv);
const documentId = 'urn:wattscope:openapi';
ajv.addSchema({ $id: documentId, components: contract.components });

async function checkResponse(response, route, status, media) {
  expect(response.status()).toBe(status);
  expect(response.headers()['content-type']).toContain(media);
  const data = await response.json();
  const definition = contract.paths[route].get.responses[String(status)];
  const declared = definition.$ref ? contract.components.responses[definition.$ref.split('/').pop()] : definition;
  const ref = declared.content[media].schema.$ref;
  const validate = ajv.compile({ $ref: documentId + ref });
  expect(validate(data), JSON.stringify(validate.errors)).toBe(true);
  return data;
}

test('real summary and missing-meter responses conform to the published contract', async ({ request }) => {
  const prefix = '/api/v1/meters';
  const range = '?from=2025-06-01T16:00:00Z&to=2025-06-08T16:00:00Z';
  const route = prefix + '/{meterId}/summary';
  const good = await request.get(prefix + '/demo-home/summary' + range);
  const data = await checkResponse(good, route, 200, 'application/json');
  expect(data).toMatchObject({ expectedSlots: 672, elapsedSlots: 672, observedSlots: 672, energyKwh: '108.20400' });
  const missing = await request.get(prefix + '/missing-' + crypto.randomUUID().slice(0, 8) + '/summary' + range);
  await checkResponse(missing, route, 404, 'application/problem+json');
});
