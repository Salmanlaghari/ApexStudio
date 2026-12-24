import { BATCH_01_FILTERS } from './shaders-batch-01';
import { BATCH_02_FILTERS } from './shaders-batch-02';
import { BATCH_03_FILTERS } from './shaders-batch-03';
import { BATCH_04_FILTERS } from './shaders-batch-04';
import { BATCH_05_FILTERS } from './shaders-batch-05';
import { BATCH_06_FILTERS } from './shaders-batch-06';
import { EFFECTS_BATCH_01 } from './effects-batch-01';
import {
  buildCategories,
  honestCounts,
  type LibraryItem,
} from './filter-library-settings';

export const ALL_FILTERS: LibraryItem[] = [
  ...BATCH_01_FILTERS,
  ...BATCH_02_FILTERS,
  ...BATCH_03_FILTERS,
  ...BATCH_04_FILTERS,
  ...BATCH_05_FILTERS,
  ...BATCH_06_FILTERS,
].map((f) => ({ ...f, isAnimated: f.uniforms.includes('u_time') }));

export const ALL_EFFECTS: LibraryItem[] = EFFECTS_BATCH_01.map((e) => ({
  ...e,
  isAnimated: true,
}));

export const ALL_ITEMS: LibraryItem[] = [...ALL_FILTERS, ...ALL_EFFECTS];

export const ALL_CATEGORIES = buildCategories(ALL_ITEMS);

export function findDuplicateIds(items: LibraryItem[] = ALL_ITEMS): string[] {
  const seen = new Set<string>();
  const dupes = new Set<string>();
  for (const item of items) {
    if (seen.has(item.id)) dupes.add(item.id);
    seen.add(item.id);
  }
  return [...dupes];
}

export function libraryReport() {
  return {
    ...honestCounts(ALL_FILTERS, ALL_EFFECTS),
    duplicateIds: findDuplicateIds(ALL_ITEMS),
  };
}

export function getItemById(id: string): LibraryItem | undefined {
  return ALL_ITEMS.find((item) => item.id === id);
}

export {
  BATCH_01_FILTERS,
  BATCH_02_FILTERS,
  BATCH_03_FILTERS,
  BATCH_04_FILTERS,
  BATCH_05_FILTERS,
  BATCH_06_FILTERS,
  EFFECTS_BATCH_01,
};
export * from './filter-library-settings';
