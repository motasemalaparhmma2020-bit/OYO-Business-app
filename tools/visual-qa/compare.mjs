import { readFileSync, writeFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
import pixelmatch from 'pixelmatch';
import { PNG } from 'pngjs';

export function compare(reference, actual, { threshold = 0.1, maxPercent = 0, includeAA = true } = {}) {
  if (reference.width !== actual.width || reference.height !== actual.height)
    throw Error('Image dimensions differ; no automatic resize in strict mode');
  if (!Number.isFinite(threshold) || threshold < 0 || threshold > 1 ||
      !Number.isFinite(maxPercent) || maxPercent < 0 || maxPercent > 100)
    throw Error('Invalid comparison thresholds');
  const { width, height } = reference;
  const diff = new PNG({ width, height });
  const mismatched = pixelmatch(reference.data, actual.data, diff.data, width, height, { threshold, includeAA });
  const total = width * height;
  const percent = mismatched / total * 100;
  return { diff, result: { width, height, total, mismatched, percent, threshold, maxPercent, includeAA, passed: percent <= maxPercent } };
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    const [reference, actual, output, max = '0', threshold = '0.1'] = process.argv.slice(2);
    if (!reference || !actual || !output) throw Error('Usage: node compare.mjs reference.png actual.png diff.png [maxPercent] [threshold]');
    const { diff, result } = compare(PNG.sync.read(readFileSync(reference)), PNG.sync.read(readFileSync(actual)),
      { maxPercent: Number(max), threshold: Number(threshold) });
    writeFileSync(output, PNG.sync.write(diff));
    console.log(JSON.stringify(result, null, 2));
    process.exitCode = result.passed ? 0 : 1;
  } catch (error) { console.error(error.message); process.exitCode = 2; }
}
